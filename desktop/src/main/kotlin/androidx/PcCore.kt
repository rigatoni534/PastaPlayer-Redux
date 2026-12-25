package androidx.core.content

import android.content.Context
import java.util.concurrent.Executor
import javax.swing.SwingUtilities

object ContextCompat {
    fun getMainExecutor(@Suppress("UNUSED_PARAMETER") context: Context) = Executor { SwingUtilities.invokeLater(it) }
}
