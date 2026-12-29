package com.rigatoni534.pastaplayer

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.util.UUID

/**
 * A notification saying what's come on: a Windows toast with the cover, or the Mac's or Linux's own.
 * It never makes a sound. Call it off the screen's own thread.
 */
internal object SongNotices {
    fun show(title: String, artist: String, cover: ByteArray?, folder: File) {
        val picture = cover?.let { keep(it, folder) }
        when {
            PcFiles.windows -> Toast.show(title, artist, picture, folder)
            PcFiles.mac -> run("osascript", "-e", "display notification ${quoted(artist)} with title ${quoted(title)}")
            else -> run(*listOfNotNull("notify-send", "-a", "PastaPlayer", picture?.let { "--icon=${it.path}" }, "--", title, artist).toTypedArray())
        }
    }

    /** As AppleScript writes text. */
    private fun quoted(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun run(vararg command: String) {
        ProcessBuilder(*command).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start().waitFor()
    }

    /** The cover as a file, which is how a notification takes a picture. Only the last one is kept. */
    private fun keep(cover: ByteArray, folder: File): File {
        folder.mkdirs()
        folder.listFiles()?.filter { it.name.startsWith("cover-") }?.forEach { it.delete() }
        val kind = if (cover.size > 1 && cover[0] == 0x89.toByte() && cover[1] == 'P'.code.toByte()) "png" else "jpg"
        return File(folder, "cover-${cover.contentHashCode().toUInt()}.$kind").apply { writeBytes(cover) }
    }

    /** Windows' own notifications, asked for the way any program can (through COM). */
    private object Toast {
        private const val Id = "rigatoni534.PastaPlayer"
        private val combase by lazy { NativeLibrary.getInstance("combase") }
        private var registered = false

        private fun check(result: Int, what: String) = check(result >= 0) { "$what: 0x${Integer.toHexString(result)}" }

        private fun call(name: String, vararg args: Any?) = check(combase.getFunction(name).invokeInt(args), name)

        /** The method in place [slot] of a COM object's table. */
        private fun method(of: Pointer, slot: Int, vararg args: Any?) {
            val function = Function.getFunction(of.getPointer(0).getPointer(slot.toLong() * com.sun.jna.Native.POINTER_SIZE), Function.ALT_CONVENTION)
            check(function.invokeInt(arrayOf(of, *args)), "method $slot")
        }

        private fun text(value: String): Pointer {
            val out = PointerByReference()
            call("WindowsCreateString", WString(value), value.length, out)
            return out.value
        }

        /** A GUID as Windows lays it out: the first three parts backwards. */
        private fun guid(value: String): Memory {
            val id = UUID.fromString(value)
            val high = id.mostSignificantBits
            return Memory(16).apply {
                setInt(0, (high ushr 32).toInt())
                setShort(4, (high ushr 16).toShort())
                setShort(6, high.toShort())
                for (i in 0 until 8) setByte(8L + i, (id.leastSignificantBits ushr (56 - i * 8)).toByte())
            }
        }

        private fun factory(name: String, id: String): Pointer {
            val out = PointerByReference()
            call("RoGetActivationFactory", text(name), guid(id), out)
            return out.value
        }

        private fun Pointer.asKind(id: String): Pointer {
            val out = PointerByReference()
            method(this, 0, guid(id), out)
            return out.value
        }

        private fun release(of: Pointer) {
            Function.getFunction(of.getPointer(0).getPointer(2L * com.sun.jna.Native.POINTER_SIZE), Function.ALT_CONVENTION).invokeInt(arrayOf(of))
        }

        /** Windows won't show a program's notifications until it knows its name. */
        private fun register(folder: File) {
            if (registered) return
            val icon = File(folder, "icon.png")
            if (!icon.exists()) runCatching {
                folder.mkdirs()
                val webp = SongNotices::class.java.getResourceAsStream("/drawable/ic_launcher.webp")!!.use { it.readBytes() }
                icon.writeBytes(Image.makeFromEncoded(webp).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            val key = "HKCU\\Software\\Classes\\AppUserModelId\\$Id"
            run("reg", "add", key, "/v", "DisplayName", "/t", "REG_SZ", "/d", "PastaPlayer", "/f")
            if (icon.exists()) run("reg", "add", key, "/v", "IconUri", "/t", "REG_SZ", "/d", icon.path, "/f")
            registered = true
        }

        private fun escape(text: String) = text.filter { it >= ' ' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

        @Synchronized
        fun show(title: String, artist: String, picture: File?, folder: File) {
            register(folder)
            // Already done on this thread is fine too.
            combase.getFunction("RoInitialize").invokeInt(arrayOf(1))
            val image = picture?.let { """<image placement="appLogoOverride" src="${escape(it.toURI().toString().replace("file:/", "file:///"))}"/>""" }.orEmpty()
            val xml = """<toast><visual><binding template="ToastGeneric">$image<text>${escape(title)}</text><text>${escape(artist)}</text></binding></visual><audio silent="true"/></toast>"""
            val instance = PointerByReference()
            call("RoActivateInstance", text("Windows.Data.Xml.Dom.XmlDocument"), instance)
            val loads = instance.value.asKind("6cd0e74e-ee65-4489-9ebf-ca43e87ba637")
            method(loads, 6, text(xml))
            val document = instance.value.asKind("f7f3a506-1e87-42d6-bcfb-b8c809fa5494")
            val makes = factory("Windows.UI.Notifications.ToastNotification", "04124b20-82c6-4229-b109-fd9ed4662b53")
            val toast = PointerByReference()
            method(makes, 6, document, toast)
            // The same tag every time: the new song takes the last one's place instead of piling up.
            val tagged = toast.value.asKind("9dfb9fd1-143a-490e-90bf-b9fba7132de7")
            method(tagged, 6, text("now-playing"))
            val manager = factory("Windows.UI.Notifications.ToastNotificationManager", "50ac103f-d235-4598-bbef-98fe4d1a3ad4")
            val notifier = PointerByReference()
            method(manager, 7, text(Id), notifier)
            method(notifier.value, 6, toast.value)
            listOf(notifier.value, manager, tagged, toast.value, makes, document, loads, instance.value).forEach(::release)
        }
    }
}
