package com.example.feinelsora.index

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.util.Log

enum class PauseReason {
  THERMAL,
  LOW_BATTERY,
}

data class DeviceConditionResult(val canProceed: Boolean, val pauseReason: PauseReason? = null)

class DeviceConditions(context: Context) {
  private val appContext = context.applicationContext

  fun check(): DeviceConditionResult {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val powerManager = appContext.getSystemService(PowerManager::class.java)
        if (powerManager != null && powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
          return DeviceConditionResult(canProceed = false, pauseReason = PauseReason.THERMAL)
        }
      }

      val batteryManager = appContext.getSystemService(BatteryManager::class.java)
      if (batteryManager != null) {
        val capacity = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (
          capacity in 0 until LOW_BATTERY_THRESHOLD &&
            !batteryManager.isCharging
        ) {
          return DeviceConditionResult(canProceed = false, pauseReason = PauseReason.LOW_BATTERY)
        }
      }
      DeviceConditionResult(canProceed = true)
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Couldn't read device conditions; continuing", e)
      DeviceConditionResult(canProceed = true)
    }
  }

  companion object {
    private const val LOG_TAG = "DeviceConditions"
    private const val LOW_BATTERY_THRESHOLD = 15
  }
}
