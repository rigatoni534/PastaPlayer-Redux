@file:Suppress("UNUSED_PARAMETER", "unused")

package android.hardware

// PCs don't have these, so nobody ever hears from them: snow just falls straight down.

class Sensor {
    companion object { const val TYPE_ACCELEROMETER = 1 }
}

class SensorEvent(val values: FloatArray)

interface SensorEventListener {
    fun onSensorChanged(e: SensorEvent)
    fun onAccuracyChanged(sensor: Sensor?, accuracy: Int)
}

class SensorManager {
    fun getDefaultSensor(type: Int): Sensor? = null
    fun registerListener(listener: SensorEventListener, sensor: Sensor, rate: Int) = false
    fun unregisterListener(listener: SensorEventListener) = Unit

    companion object { const val SENSOR_DELAY_GAME = 1 }
}
