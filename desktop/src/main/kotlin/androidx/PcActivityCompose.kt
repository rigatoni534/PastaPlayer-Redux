package androidx.activity.compose

import androidx.activity.BackEventCompat
import androidx.activity.PcBack
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.Flow
import javax.swing.SwingUtilities

@Composable
fun PredictiveBackHandler(enabled: Boolean = true, onBack: suspend (Flow<BackEventCompat>) -> Unit) {
    val scope = rememberCoroutineScope()
    val entry = remember { PcBack.Entry(scope, enabled, onBack) }
    SideEffect {
        entry.enabled = enabled
        entry.onBack = onBack
    }
    DisposableEffect(Unit) {
        PcBack.entries += entry
        onDispose { PcBack.entries -= entry }
    }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = PredictiveBackHandler(enabled) { onBack() }

/** Asks the user for something outside the app (here: a folder). */
class ManagedActivityResultLauncher<I, O>(private val contract: ActivityResultContract<I, O>, private val onResult: () -> (O) -> Unit) {
    fun launch(input: I) = SwingUtilities.invokeLater { onResult()(contract.ask(input)) }
}

@Composable
fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): ManagedActivityResultLauncher<I, O> {
    val latest by rememberUpdatedState(onResult)
    return remember { ManagedActivityResultLauncher(contract) { latest } }
}
