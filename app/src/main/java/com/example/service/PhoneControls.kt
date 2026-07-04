package com.example.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast

object PhoneControls {

    /**
     * Toggles the physical device flashlight.
     */
    fun toggleFlashlight(context: Context, turnOn: Boolean) {
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull()
            if (cameraId != null) {
                cameraManager.setTorchMode(cameraId, turnOn)
                val status = if (turnOn) "ON" else "OFF"
                Toast.makeText(context, "Flashlight turned $status", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "No flashlight found on this device", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Flashlight control error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Adjusts system media volume (0 to 100).
     */
    fun setVolume(context: Context, percent: Int) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVolume = (maxVolume * (percent.coerceIn(0, 100) / 100.0)).toInt()
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, AudioManager.FLAG_SHOW_UI)
            Toast.makeText(context, "Volume set to $percent%", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Volume control error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Sets a device alarm using system clock.
     */
    fun setAlarm(context: Context, hour: Int, minute: Int, label: String) {
        try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Toast.makeText(context, "Setting alarm for ${String.format("%02d:%02d", hour, minute)}...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Alarm set error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Dials a phone number (opens system dialer).
     */
    fun makePhoneCall(context: Context, phoneNumber: String) {
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Toast.makeText(context, "Dialing $phoneNumber...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Phone call error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Drafts an SMS message with phone and body.
     */
    fun sendSMS(context: Context, phoneNumber: String, body: String) {
        try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Toast.makeText(context, "Drafting SMS to $phoneNumber...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "SMS compose error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Sets screen brightness inside the active activity.
     */
    fun setScreenBrightness(activity: Activity, percent: Int) {
        try {
            val layoutParams = activity.window.attributes
            layoutParams.screenBrightness = (percent.coerceIn(0, 100) / 100f)
            activity.window.attributes = layoutParams
            Toast.makeText(activity, "Brightness set to $percent%", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(activity, "Brightness adjustment error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens system navigation maps for a given location or address.
     */
    fun openMaps(context: Context, address: String) {
        try {
            val encodedAddress = Uri.encode(address)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encodedAddress")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Toast.makeText(context, "Opening maps for $address...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Maps error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Triggers basic media playback commands via simulated KeyEvents.
     */
    fun controlMedia(context: Context, command: String) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val keyCode = when (command.lowercase()) {
                "play", "resume" -> KeyEvent.KEYCODE_MEDIA_PLAY
                "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                "skip", "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                "previous", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                else -> null
            }
            if (keyCode != null) {
                val keyEventDown = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
                val keyEventUp = KeyEvent(KeyEvent.ACTION_UP, keyCode)
                audioManager.dispatchMediaKeyEvent(keyEventDown)
                audioManager.dispatchMediaKeyEvent(keyEventUp)
                Toast.makeText(context, "Media command: ${command.uppercase()}", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Media control error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens a device application matching the requested name.
     */
    fun openApp(context: Context, appName: String) {
        try {
            val lowercaseName = appName.lowercase().trim()
            val intent = when (lowercaseName) {
                "youtube", "yt" -> context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                "chrome", "browser" -> context.packageManager.getLaunchIntentForPackage("com.android.chrome")
                "spotify" -> context.packageManager.getLaunchIntentForPackage("com.spotify.music")
                "whatsapp" -> context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                "maps", "google maps" -> context.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
                "gmail", "email" -> context.packageManager.getLaunchIntentForPackage("com.google.android.gm")
                "camera" -> context.packageManager.getLaunchIntentForPackage("com.android.camera")
                "facebook" -> context.packageManager.getLaunchIntentForPackage("com.facebook.katana")
                "instagram" -> context.packageManager.getLaunchIntentForPackage("com.instagram.android")
                "twitter", "x" -> context.packageManager.getLaunchIntentForPackage("com.twitter.android")
                else -> {
                    val pm = context.packageManager
                    val packages = pm.getInstalledPackages(0)
                    var matchedIntent: Intent? = null
                    for (pkg in packages) {
                        val appInfo = pkg.applicationInfo
                        if (appInfo != null) {
                            val label = pm.getApplicationLabel(appInfo).toString().lowercase()
                            if (pkg.packageName.contains(lowercaseName) || label.contains(lowercaseName)) {
                                matchedIntent = pm.getLaunchIntentForPackage(pkg.packageName)
                                if (matchedIntent != null) break
                            }
                        }
                    }
                    matchedIntent
                }
            }

            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                Toast.makeText(context, "Opening $appName...", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "App '$appName' is not installed", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to open $appName: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Executes global accessibility gestures on behalf of the user using the custom Accessibility Service.
     */
    fun performGesture(context: Context, params: List<String>): Boolean {
        val service = EchoAccessibilityService.instance
        if (service == null) {
            Toast.makeText(context, "Please enable Echo Accessibility Service in Settings!", Toast.LENGTH_LONG).show()
            return false
        }
        val gestureType = params.firstOrNull()?.lowercase()?.trim() ?: "home"
        return when (gestureType) {
            "back" -> service.performBackAction()
            "home" -> service.performHomeAction()
            "recents" -> service.performRecentsAction()
            "notifications" -> service.performNotificationsAction()
            "quick_settings" -> service.performQuickSettingsAction()
            "scroll_down", "scroll_forward", "page_down" -> service.performScrollAction(forward = true)
            "scroll_up", "scroll_backward", "page_up" -> service.performScrollAction(forward = false)
            "click", "tap" -> {
                val x = params.getOrNull(1)?.toFloatOrNull() ?: 50f
                val y = params.getOrNull(2)?.toFloatOrNull() ?: 50f
                service.performClickAction(x, y)
            }
            "swipe", "drag" -> {
                val sx = params.getOrNull(1)?.toFloatOrNull() ?: 50f
                val sy = params.getOrNull(2)?.toFloatOrNull() ?: 80f
                val ex = params.getOrNull(3)?.toFloatOrNull() ?: 50f
                val ey = params.getOrNull(4)?.toFloatOrNull() ?: 20f
                service.performSwipeAction(sx, sy, ex, ey)
            }
            else -> {
                Log.e("PhoneControls", "Unknown accessibility gesture: $gestureType")
                false
            }
        }
    }
}
