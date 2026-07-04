package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class EchoAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "EchoAccessibility"
        var instance: EchoAccessibilityService? = null
            private set

        val isServiceRunning: Boolean
            get() = instance != null
    }

    fun captureSystemScreenshot(onScreenshotCaptured: (android.graphics.Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                takeScreenshot(
                    android.view.Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshotResult: ScreenshotResult) {
                            try {
                                val hardwareBuffer = screenshotResult.hardwareBuffer
                                val colorSpace = screenshotResult.colorSpace
                                val bitmap = android.graphics.Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                                val softwareBitmap = bitmap?.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                                hardwareBuffer.close()
                                onScreenshotCaptured(softwareBitmap)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error converting screenshot hardware buffer: ${e.message}")
                                onScreenshotCaptured(null)
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.e(TAG, "Failed to capture accessibility screenshot, error code: $errorCode")
                            onScreenshotCaptured(null)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error invoking takeScreenshot: ${e.message}")
                onScreenshotCaptured(null)
            }
        } else {
            onScreenshotCaptured(null)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "Echo Accessibility Service Connected successfully!")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op - we don't monitor privacy-sensitive text events unless needed, to stay lightweight
    }

    override fun onInterrupt() {
        Log.d(TAG, "Echo Accessibility Service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        Log.d(TAG, "Echo Accessibility Service Destroyed")
    }

    fun performBackAction(): Boolean {
        Log.d(TAG, "Performing BACK action")
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun performHomeAction(): Boolean {
        Log.d(TAG, "Performing HOME action")
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun performRecentsAction(): Boolean {
        Log.d(TAG, "Performing RECENTS action")
        return performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun performNotificationsAction(): Boolean {
        Log.d(TAG, "Performing NOTIFICATIONS action")
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    fun performQuickSettingsAction(): Boolean {
        Log.d(TAG, "Performing QUICK_SETTINGS action")
        return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    }

    fun performScrollAction(forward: Boolean): Boolean {
        Log.d(TAG, "Performing Scroll Action, forward: $forward")
        val rootNode = rootInActiveWindow
        val targetNode = findScrollableNode(rootNode)
        return if (targetNode != null) {
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            val success = targetNode.performAction(action)
            targetNode.recycle()
            success
        } else {
            swipeScreen(forward)
        }
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child)
            if (found != null) {
                // If it's not the scrollable one, recycle it to avoid leaks
                if (found != child) {
                    child.recycle()
                }
                return found
            }
            child.recycle()
        }
        return null
    }

    private fun swipeScreen(forward: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val path = Path()
            val displayMetrics = resources.displayMetrics
            val width = displayMetrics.widthPixels
            val height = displayMetrics.heightPixels
            
            val startX = width / 2f
            val startY = if (forward) height * 0.8f else height * 0.2f
            val endX = width / 2f
            val endY = if (forward) height * 0.2f else height * 0.8f

            path.moveTo(startX, startY)
            path.lineTo(endX, endY)

            val gestureBuilder = GestureDescription.Builder()
            val strokeDescription = GestureDescription.StrokeDescription(path, 0, 300)
            gestureBuilder.addStroke(strokeDescription)
            
            return dispatchGesture(gestureBuilder.build(), null, null)
        }
        return false
    }

    fun performClickAction(xPercent: Float, yPercent: Float): Boolean {
        Log.d(TAG, "Performing Click Action at: ($xPercent%, $yPercent%)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val displayMetrics = resources.displayMetrics
            val x = (xPercent.coerceIn(0f, 100f) / 100f) * displayMetrics.widthPixels
            val y = (yPercent.coerceIn(0f, 100f) / 100f) * displayMetrics.heightPixels

            val path = Path()
            path.moveTo(x, y)

            val gestureBuilder = GestureDescription.Builder()
            val strokeDescription = GestureDescription.StrokeDescription(path, 0, 60)
            gestureBuilder.addStroke(strokeDescription)
            
            return dispatchGesture(gestureBuilder.build(), null, null)
        }
        return false
    }

    fun performSwipeAction(startXPercent: Float, startYPercent: Float, endXPercent: Float, endYPercent: Float): Boolean {
        Log.d(TAG, "Performing Swipe Action from: ($startXPercent%, $startYPercent%) to ($endXPercent%, $endYPercent%)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val displayMetrics = resources.displayMetrics
            val sx = (startXPercent.coerceIn(0f, 100f) / 100f) * displayMetrics.widthPixels
            val sy = (startYPercent.coerceIn(0f, 100f) / 100f) * displayMetrics.heightPixels
            val ex = (endXPercent.coerceIn(0f, 100f) / 100f) * displayMetrics.widthPixels
            val ey = (endYPercent.coerceIn(0f, 100f) / 100f) * displayMetrics.heightPixels

            val path = Path()
            path.moveTo(sx, sy)
            path.lineTo(ex, ey)

            val gestureBuilder = GestureDescription.Builder()
            val strokeDescription = GestureDescription.StrokeDescription(path, 0, 350)
            gestureBuilder.addStroke(strokeDescription)
            
            return dispatchGesture(gestureBuilder.build(), null, null)
        }
        return false
    }
}
