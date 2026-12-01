package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HealthSensorManager(private val context: Context) {

  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val stepCounterSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
  private val stepDetectorSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
  private val heartRateSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)

  val isStepSensorAvailable: Boolean
    get() = stepCounterSensor != null || stepDetectorSensor != null

  val isHeartSensorAvailable: Boolean
    get() = heartRateSensor != null

  private val _rawStepCounter = MutableStateFlow<Float?>(null)
  val rawStepCounter: StateFlow<Float?> = _rawStepCounter.asStateFlow()

  private val _detectedStepDelta = MutableStateFlow(0)
  val detectedStepDelta: StateFlow<Int> = _detectedStepDelta.asStateFlow()

  private val _liveHeartRate = MutableStateFlow<Int?>(null)
  val liveHeartRate: StateFlow<Int?> = _liveHeartRate.asStateFlow()

  private var stepListenerRegistered = false
  private var heartListenerRegistered = false

  private val stepListener =
    object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
          Sensor.TYPE_STEP_COUNTER -> {
            event.values.firstOrNull()?.let { _rawStepCounter.value = it }
          }
          Sensor.TYPE_STEP_DETECTOR -> {
            if (stepCounterSensor == null) {
              _detectedStepDelta.value += 1
            }
          }
        }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

  private val heartListener =
    object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_HEART_RATE) {
          val bpm = event.values.firstOrNull()?.toInt() ?: 0
          if (bpm in 30..230) {
            _liveHeartRate.value = bpm
          }
        }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

  fun hasStepPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasHeartPermission(): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.BODY_SENSORS) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun startStepTracking(powerSaverMode: Boolean) {
    if (!hasStepPermission() || stepListenerRegistered) return
    val delay =
      if (powerSaverMode) SensorManager.SENSOR_DELAY_NORMAL else SensorManager.SENSOR_DELAY_UI
    stepCounterSensor?.let {
      sensorManager.registerListener(stepListener, it, delay)
      stepListenerRegistered = true
    }
    if (stepCounterSensor == null) {
      stepDetectorSensor?.let {
        sensorManager.registerListener(stepListener, it, delay)
        stepListenerRegistered = true
      }
    }
  }

  fun restartStepTracking(powerSaverMode: Boolean) {
    stopStepTracking()
    startStepTracking(powerSaverMode)
  }

  fun stopStepTracking() {
    if (stepListenerRegistered) {
      sensorManager.unregisterListener(stepListener)
      stepListenerRegistered = false
    }
  }

  fun startHeartRateMeasurement(): Boolean {
    if (!hasHeartPermission() || heartRateSensor == null) return false
    stopHeartRateMeasurement()
    _liveHeartRate.value = null
    heartListenerRegistered =
      sensorManager.registerListener(heartListener, heartRateSensor, SensorManager.SENSOR_DELAY_NORMAL)
    return heartListenerRegistered
  }

  fun stopHeartRateMeasurement() {
    if (heartListenerRegistered) {
      sensorManager.unregisterListener(heartListener)
      heartListenerRegistered = false
    }
  }
}
