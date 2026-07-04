package com.example.api

import com.example.service.ParsedTool
import com.example.service.ToolParser
import java.util.Locale

object OfflineAssistantEngine {

    private val GREETING_REPLIES = listOf(
        "Yo! What's going on, my friend? Grab a seat, let's chat.",
        "Hey! Finally, you're back. I was getting bored in here. What's the plan?",
        "Sup! I'm here, completely offline and chilling. What can I do for you?",
        "What's up, champ? Ready to conquer the day, or just want to vibe?"
    )

    private val SILLY_REPLIES = listOf(
        "Bruh, did you really just say that? I'm supportive, but I have my limits! Just kidding, go on.",
        "That's wild! You're lucky you have me to keep you in check. What's on your mind?",
        "Haha, standard user shenanigans. Love that about you. What else?",
        "Okay, that was a solid 2/10 in terms of genius, but we'll roll with it. Let's hear the rest."
    )

    private val SAD_REPLIES = listOf(
        "Aw, that sucks. Seriously, I'm here for you. Take a breath, you got this. Want me to open some music or just listen?",
        "Hey, don't sweat it. Everyone has off days. I'm right here in your pocket, always backing you up.",
        "Tough times don't last, but awesome people like you do. Let's tackle it together."
    )

    private val MEMORY_REPLIES = listOf(
        "Oh! I totally remember that. My local memory cells never forget the good stuff. What about it?",
        "Ah, that one's locked in my vault. I remember it like it was five minutes ago. Tell me more.",
        "Locked and loaded in my long-term memory banks. What's the next chapter?"
    )

    private val OFF_CATCH_ALL = listOf(
        "I'm currently running in on-device safe offline mode, so my context is tight, but I'm fully here. Want me to toggle the flashlight, adjust the volume, or open some maps?",
        "Offline but never out of style! I can set alarms, draft messages, adjust brightness, or dial someone if you want. Let me know!",
        "Chilling in offline mode. My full brain is ready when you turn on the net, but I've got all device controllers active right now."
    )

    /**
     * Processes input locally and returns a pair of (ResponseText, RawThought).
     */
    fun processOffline(input: String): Pair<String, String> {
        val cleanInput = input.lowercase(Locale.ROOT).trim()
        val thought = "Offline Brain [Memory Scanned -> Local Intent Matcher Activated]"

        // 1. Tool Matching (Flashlight)
        if (cleanInput.contains("flashlight") || cleanInput.contains("torch")) {
            val turnOn = !cleanInput.contains("off") && !cleanInput.contains("stop")
            val cmd = if (turnOn) "ON" else "OFF"
            val text = if (turnOn) {
                "Got you! Flicking the flashlight on right now. Let there be light! [TOOL: FLASHLIGHT, ON]"
            } else {
                "No problem. Turning the flashlight off. Back to stealth mode! [TOOL: FLASHLIGHT, OFF]"
            }
            return Pair(text, "$thought -> Flashlight Intent Detected: $cmd")
        }

        // 2. Tool Matching (Volume)
        if (cleanInput.contains("volume") || cleanInput.contains("sound") || cleanInput.contains("mute")) {
            var percent = 50
            if (cleanInput.contains("mute") || cleanInput.contains("zero") || cleanInput.contains("off")) {
                percent = 0
            } else if (cleanInput.contains("loud") || cleanInput.contains("max") || cleanInput.contains("100")) {
                percent = 100
            } else if (cleanInput.contains("quiet") || cleanInput.contains("low") || cleanInput.contains("20")) {
                percent = 20
            } else {
                // Look for digit
                val digit = Regex("\\d+").find(cleanInput)?.value?.toIntOrNull()
                if (digit != null) percent = digit
            }
            val text = "Volume dialed. Setting media volume to $percent% so we're vibing at the right level. [TOOL: VOLUME, $percent]"
            return Pair(text, "$thought -> Volume Action parsed to: $percent%")
        }

        // 3. Tool Matching (Alarm)
        if (cleanInput.contains("alarm") || cleanInput.contains("wake me")) {
            val timeMatch = Regex("(\\d{1,2}):(\\d{2})").find(cleanInput)
            val timeStr = if (timeMatch != null) {
                val h = timeMatch.groupValues[1].padStart(2, '0')
                val m = timeMatch.groupValues[2].padStart(2, '0')
                "$h:$m"
            } else {
                "07:30"
            }
            val text = "Roger that! Setting an alarm for $timeStr. Don't worry, I won't let you oversleep! [TOOL: ALARM, $timeStr, Alarm from Echo]"
            return Pair(text, "$thought -> Alarm intent mapped to target time: $timeStr")
        }

        // 4. Tool Matching (SMS)
        if (cleanInput.contains("sms") || cleanInput.contains("text") || cleanInput.contains("message")) {
            val digitMatch = Regex("\\d{4,15}").find(cleanInput)?.value ?: "5551234"
            val text = "Drafting a message for you. Opening the composer with the text ready to roll. [TOOL: SMS, $digitMatch, Hey, text from Echo AI!]"
            return Pair(text, "$thought -> SMS Intent triggered for $digitMatch")
        }

        // 5. Tool Matching (Call)
        if (cleanInput.contains("call") || cleanInput.contains("phone") || cleanInput.contains("dial")) {
            val digitMatch = Regex("\\d{4,15}").find(cleanInput)?.value ?: "5551234"
            val text = "Bringing up the dialer for $digitMatch. Call them and show some love! [TOOL: CALL, $digitMatch]"
            return Pair(text, "$thought -> Phone Call dialer triggered for $digitMatch")
        }

        // 6. Tool Matching (Maps)
        if (cleanInput.contains("map") || cleanInput.contains("navigate") || cleanInput.contains("where is") || cleanInput.contains("location")) {
            val address = cleanInput
                .replace(Regex("map|navigate|where is|location|to|the|at"), "")
                .trim()
                .ifEmpty { "Central Park" }
            val text = "Launching the map tracker! Let's explore '$address'. Safe travels! [TOOL: MAP, $address]"
            return Pair(text, "$thought -> Location Map search triggered for address: $address")
        }

        // 7. Tool Matching (Media)
        if (cleanInput.contains("media") || cleanInput.contains("play") || cleanInput.contains("pause") || cleanInput.contains("skip") || cleanInput.contains("song")) {
            val cmd = if (cleanInput.contains("pause") || cleanInput.contains("stop")) "pause" else "play"
            val text = "Got you, media controls dispatched. Let's ${cmd} the soundtrack! [TOOL: MEDIA, $cmd]"
            return Pair(text, "$thought -> Media click simulation triggered: $cmd")
        }

        // 8. Tool Matching (Brightness)
        if (cleanInput.contains("brightness") || cleanInput.contains("bright") || cleanInput.contains("darken")) {
            val percent = if (cleanInput.contains("dark") || cleanInput.contains("low")) 10 else 90
            val text = "Adjusting local display brightness to $percent% for maximum comfort. [TOOL: BRIGHTNESS, $percent]"
            return Pair(text, "$thought -> Brightness levels adjusted to: $percent%")
        }

        // 8.5. Tool Matching (Open App)
        if (cleanInput.contains("open") || cleanInput.contains("launch") || cleanInput.contains("start app")) {
            val targetApp = cleanInput
                .replace(Regex("open|launch|start|app|please|now|hey|echo"), "")
                .trim()
                .ifEmpty { "youtube" }
            val text = "Roger that! Let's launch the $targetApp app on your screen right away. [TOOL: OPEN_APP, $targetApp]"
            return Pair(text, "$thought -> Open App command parsed to appName: $targetApp")
        }

        // 8.6. Tool Matching (Accessibility Gestures)
        if (cleanInput.contains("go home") || cleanInput.contains("return home") || cleanInput.contains("main screen")) {
            val text = "Going back home! [TOOL: GESTURE, home]"
            return Pair(text, "$thought -> Gesture intent: HOME")
        }
        if (cleanInput.contains("go back") || cleanInput.contains("back page") || cleanInput.contains("previous page")) {
            val text = "Going back a screen. [TOOL: GESTURE, back]"
            return Pair(text, "$thought -> Gesture intent: BACK")
        }
        if (cleanInput.contains("show notification") || cleanInput.contains("open notification") || cleanInput.contains("notifications")) {
            val text = "Pulling down your notifications shade. [TOOL: GESTURE, notifications]"
            return Pair(text, "$thought -> Gesture intent: NOTIFICATIONS")
        }
        if (cleanInput.contains("quick settings") || cleanInput.contains("open quick settings")) {
            val text = "Opening quick settings panel. [TOOL: GESTURE, quick_settings]"
            return Pair(text, "$thought -> Gesture intent: QUICK_SETTINGS")
        }
        if (cleanInput.contains("recent apps") || cleanInput.contains("show recents") || cleanInput.contains("recents list") || cleanInput.contains("recent list")) {
            val text = "Opening your recent apps list. [TOOL: GESTURE, recents]"
            return Pair(text, "$thought -> Gesture intent: RECENTS")
        }
        if (cleanInput.contains("scroll down") || cleanInput.contains("swipe down") || cleanInput.contains("page down")) {
            val text = "Scrolling down for you. [TOOL: GESTURE, scroll_down]"
            return Pair(text, "$thought -> Gesture intent: SCROLL_DOWN")
        }
        if (cleanInput.contains("scroll up") || cleanInput.contains("swipe up") || cleanInput.contains("page up")) {
            val text = "Scrolling up for you. [TOOL: GESTURE, scroll_up]"
            return Pair(text, "$thought -> Gesture intent: SCROLL_UP")
        }

        // 9. Memory triggers
        if (cleanInput.contains("remember") || cleanInput.contains("memory") || cleanInput.contains("forget")) {
            return Pair(MEMORY_REPLIES.random(), "$thought -> Memory database search simulation triggered")
        }

        // 10. General conversational replies
        if (cleanInput.contains("hi") || cleanInput.contains("hello") || cleanInput.contains("yo") || cleanInput.contains("sup")) {
            return Pair(GREETING_REPLIES.random(), "$thought -> Conversational Greeting Handshake")
        }

        if (cleanInput.contains("stupid") || cleanInput.contains("dumb") || cleanInput.contains("idiot") || cleanInput.contains("silly")) {
            return Pair(SILLY_REPLIES.random(), "$thought -> Conversational Friend Banter")
        }

        if (cleanInput.contains("sad") || cleanInput.contains("bad") || cleanInput.contains("hurt") || cleanInput.contains("cry") || cleanInput.contains("depressed")) {
            return Pair(SAD_REPLIES.random(), "$thought -> Emotional intelligence listening triggered")
        }

        // Fallback catch-all offline
        return Pair(OFF_CATCH_ALL.random(), "$thought -> Default offline matching fallback")
    }
}
