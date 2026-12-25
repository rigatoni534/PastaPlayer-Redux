package androidx.annotation

import kotlin.reflect.KClass

/** Android's own word for opting in; nothing needs it here. */
@Retention(AnnotationRetention.SOURCE)
annotation class OptIn(vararg val markerClass: KClass<out Annotation>)
