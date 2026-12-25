package androidx.activity.result.contract

import android.net.Uri
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import com.rigatoni534.pastaplayer.PcFiles

interface ActivityResultContract<I, O> {
    fun ask(input: I): O
}

class ActivityResultContracts {
    class OpenDocumentTree : ActivityResultContract<Uri?, Uri?> {
        override fun ask(input: Uri?): Uri? = PcFiles.chooseFolder(input?.file)?.let(Uri::fromFile)
    }

    /** Nothing on a PC needs asking for. */
    class RequestPermission : ActivityResultContract<String, Boolean> {
        override fun ask(input: String) = true
    }

    class StartIntentSenderForResult : ActivityResultContract<IntentSenderRequest, ActivityResult> {
        override fun ask(input: IntentSenderRequest) = ActivityResult(android.app.Activity.RESULT_OK)
    }
}
