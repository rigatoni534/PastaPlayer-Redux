package androidx.activity.result

import android.content.IntentSender

class ActivityResult(val resultCode: Int)

class IntentSenderRequest private constructor() {
    class Builder(@Suppress("UNUSED_PARAMETER") sender: IntentSender) { fun build() = IntentSenderRequest() }
}
