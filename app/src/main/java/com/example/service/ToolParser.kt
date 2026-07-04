package com.example.service

import android.app.Activity
import android.content.Context
import android.util.Log

data class ParsedTool(
    val actionType: String, // "FLASHLIGHT", "VOLUME", "ALARM", "CALL", "SMS", "MAP", "MEDIA", "BRIGHTNESS"
    val params: List<String>,
    val originalTag: String
)

object ToolParser {
    private const val TAG = "ToolParser"
    private val TOOL_REGEX = Regex("\\[TOOL:\\s*([A-Z_]+)(?:\\s*,\\s*([^]]+))?]")

    /**
     * Parses all tool tags from a given message text.
     */
    fun parseTools(text: String): List<ParsedTool> {
        val matches = TOOL_REGEX.findAll(text)
        return matches.map { matchResult ->
            val actionType = matchResult.groupValues[1].uppercase().trim()
            val paramString = matchResult.groupValues.getOrNull(2) ?: ""
            val params = if (paramString.isNotEmpty()) {
                paramString.split(",").map { it.trim() }
            } else {
                emptyList()
            }
            ParsedTool(
                actionType = actionType,
                params = params,
                originalTag = matchResult.value
            )
        }.toList()
    }

    /**
     * Cleans all tool tags from the message text to show a clean response to the user.
     */
    fun cleanText(text: String): String {
        return text.replace(TOOL_REGEX, "").trim()
    }

    /**
     * Executes the parsed tools on the device.
     */
    fun executeTools(context: Context, tools: List<ParsedTool>) {
        val activity = context as? Activity
        for (tool in tools) {
            try {
                Log.d(TAG, "Executing tool: ${tool.actionType} with params ${tool.params}")
                when (tool.actionType) {
                    "FLASHLIGHT" -> {
                        val turnOn = tool.params.firstOrNull()?.uppercase() == "ON"
                        PhoneControls.toggleFlashlight(context, turnOn)
                    }
                    "VOLUME" -> {
                        val percent = tool.params.firstOrNull()?.toIntOrNull() ?: 50
                        PhoneControls.setVolume(context, percent)
                    }
                    "ALARM" -> {
                        val timeStr = tool.params.firstOrNull() ?: "08:00"
                        val label = tool.params.getOrNull(1) ?: "Alarm"
                        val timeParts = timeStr.split(":")
                        val hour = timeParts.getOrNull(0)?.toIntOrNull() ?: 8
                        val minute = timeParts.getOrNull(1)?.toIntOrNull() ?: 0
                        PhoneControls.setAlarm(context, hour, minute, label)
                    }
                    "CALL" -> {
                        val phone = tool.params.firstOrNull() ?: ""
                        if (phone.isNotEmpty()) {
                            PhoneControls.makePhoneCall(context, phone)
                        }
                    }
                    "SMS" -> {
                        val phone = tool.params.firstOrNull() ?: ""
                        val body = tool.params.getOrNull(1) ?: "Hey!"
                        if (phone.isNotEmpty()) {
                            PhoneControls.sendSMS(context, phone, body)
                        }
                    }
                    "MAP" -> {
                        val address = tool.params.firstOrNull() ?: "New York"
                        PhoneControls.openMaps(context, address)
                    }
                    "MEDIA" -> {
                        val cmd = tool.params.firstOrNull() ?: "play"
                        PhoneControls.controlMedia(context, cmd)
                    }
                    "BRIGHTNESS" -> {
                        val percent = tool.params.firstOrNull()?.toIntOrNull() ?: 70
                        if (activity != null) {
                            PhoneControls.setScreenBrightness(activity, percent)
                        }
                    }
                    "OPEN_APP" -> {
                        val appName = tool.params.firstOrNull() ?: "youtube"
                        PhoneControls.openApp(context, appName)
                    }
                    "GESTURE" -> {
                        PhoneControls.performGesture(context, tool.params)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to execute tool ${tool.actionType}: ${e.message}")
            }
        }
    }
}
