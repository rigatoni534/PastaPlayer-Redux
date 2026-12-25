package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.update.Updater
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PcUpdaterTest {
    private val sha = "a".repeat(64)

    private fun release(tag: String, vararg files: String, draft: Boolean = false, pre: Boolean = false, digest: String = "sha256:$sha") =
        """{"tag_name":"$tag","name":"PastaPlayer","body":"New things\n**APK:** x","draft":$draft,"prerelease":$pre,"html_url":"https://github.com/page","assets":[${
            files.joinToString { """{"name":"$it","digest":"$digest","browser_download_url":"https://github.com/rigatoni534/PastaPlayer-Redux/releases/download/$tag/$it"}""" }
        }]}"""

    private fun newest(vararg releases: String, windows: Boolean = true) = Updater.newest(JSONArray(releases.joinToString(",", "[", "]")), windows)

    @Test fun picksTheNewestWithAnInstaller() {
        val r = newest(release("v0.10.1", "a.apk"), release("v0.9.2", "a.msi"), release("v0.10.0", "a.apk", "b.msi"), release("v0.11.0", "a.msi", draft = true), release("experimental-v4", "a.msi", pre = true))!!
        assertEquals("0.10.0", r.version)
        assertEquals("https://github.com/rigatoni534/PastaPlayer-Redux/releases/download/v0.10.0/b.msi", r.apkUrl)
        assertEquals("New things", r.notes)
    }

    @Test fun nothingForPcYet() = assertNull(newest(release("v0.9.1", "a.apk")))

    @Test fun neverRunsWhatItCannotCheck() = assertNull(newest(release("v1.0.0", "a.msi", digest = ""))!!.apkUrl)

    @Test fun elsewhereThePageOpens() = assertNull(newest(release("v1.0.0", "a.msi"), windows = false)!!.apkUrl)
}
