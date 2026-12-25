package androidx.datastore.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import kotlin.properties.ReadOnlyProperty

/** The app's settings, in the same format as on the phone. */
fun preferencesDataStore(name: String): ReadOnlyProperty<Context, DataStore<Preferences>> {
    val store by lazy { PreferenceDataStoreFactory.create { File(Context.app.filesDir, "$name.preferences_pb") } }
    return ReadOnlyProperty { _, _ -> store }
}
