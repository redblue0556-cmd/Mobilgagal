package com.example.game

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.KeyEvent
import android.view.Surface
import android.view.WindowManager

class InputController(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    @Suppress("DEPRECATION")
    private val display = (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay

    @Volatile var touchLeft = false
    @Volatile var touchRight = false
    @Volatile var touchGas = false
    @Volatile var touchBrake = false
    @Volatile var touchNitro = false
    @Volatile var touchHandbrake = false
    @Volatile var touchWheelSteer = 0f

    @Volatile private var keyLeft = false
    @Volatile private var keyRight = false
    @Volatile private var keyUp = false
    @Volatile private var keyDown = false
    @Volatile private var keyNitro = false
    @Volatile private var keyHand = false

    @Volatile private var pendShiftUp = false
    @Volatile private var pendShiftDown = false
    @Volatile private var pendCam = false
    @Volatile private var pendReset = false
    @Volatile private var pendPause = false

    @Volatile private var tiltValue = 0f
    @Volatile private var tiltZero: Float? = null
    @Volatile var tiltSensitivity = 1.0f
    private var tiltListening = false

    fun startTilt() {
        if (tiltListening || sensorManager == null || accelSensor == null) return
        tiltZero = null
        sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
        tiltListening = true
    }

    fun stopTilt() {
        if (!tiltListening || sensorManager == null) return
        sensorManager.unregisterListener(this)
        tiltListening = false
    }

    fun calibrateTilt() {
        tiltZero = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        @Suppress("DEPRECATION")
        val rot = display?.rotation ?: Surface.ROTATION_0
        val rawTilt = when (rot) {
            Surface.ROTATION_90 -> y
            Surface.ROTATION_270 -> -y
            Surface.ROTATION_180 -> x
            else -> -x
        }
        val zero = tiltZero
        if (zero == null) {
            tiltZero = rawTilt
            tiltValue = 0f
            return
        }
        val maxTilt = 5.0f / tiltSensitivity.coerceIn(0.5f, 2.0f)
        tiltValue = ((rawTilt - zero) / maxTilt).coerceIn(-1f, 1f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun onKeyDown(keyCode: Int, repeatCount: Int): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> { keyLeft = true; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> { keyRight = true; return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> { keyUp = true; return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> { keyDown = true; return true }
            KeyEvent.KEYCODE_SPACE -> { keyHand = true; return true }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_N -> { keyNitro = true; return true }
        }
        if (repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_E -> { pendShiftUp = true; return true }
                KeyEvent.KEYCODE_Q -> { pendShiftDown = true; return true }
                KeyEvent.KEYCODE_C -> { pendCam = true; return true }
                KeyEvent.KEYCODE_R -> { pendReset = true; return true }
                KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_P -> { pendPause = true; return true }
            }
        }
        return false
    }

    fun onKeyUp(keyCode: Int): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> { keyLeft = false; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> { keyRight = false; return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> { keyUp = false; return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> { keyDown = false; return true }
            KeyEvent.KEYCODE_SPACE -> { keyHand = false; return true }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_N -> { keyNitro = false; return true }
        }
        return false
    }

    fun triggerShiftUp() { pendShiftUp = true }
    fun triggerShiftDown() { pendShiftDown = true }
    fun triggerCamera() { pendCam = true }
    fun triggerReset() { pendReset = true }
    fun triggerPause() { pendPause = true }

    fun resetAllTouch() {
        touchLeft = false; touchRight = false; touchGas = false
        touchBrake = false; touchNitro = false; touchHandbrake = false
        touchWheelSteer = 0f
        keyLeft = false; keyRight = false; keyUp = false; keyDown = false
        keyNitro = false; keyHand = false
    }

    data class PollResult(
        val carInput: CarInput,
        val cameraSwitch: Boolean,
        val resetCar: Boolean,
        val pausePressed: Boolean
    )

    fun poll(steeringMode: String): PollResult {
        var steer = (if (keyRight) 1f else 0f) - (if (keyLeft) 1f else 0f)
        steer += (if (touchRight) 1f else 0f) - (if (touchLeft) 1f else 0f) + touchWheelSteer
        if (steeringMode == "tilt") steer += tiltValue

        val inp = CarInput(
            steer = steer.coerceIn(-1f, 1f),
            throttle = if (keyUp || touchGas) 1f else 0f,
            brake = if (keyDown || touchBrake) 1f else 0f,
            nitro = keyNitro || touchNitro,
            handbrake = keyHand || touchHandbrake,
            shiftUp = pendShiftUp,
            shiftDown = pendShiftDown
        )
        val cam = pendCam
        val rst = pendReset
        val pause = pendPause
        pendShiftUp = false
        pendShiftDown = false
        pendCam = false
        pendReset = false
        pendPause = false
        return PollResult(inp, cam, rst, pause)
    }
}
