package com.harvey.assistant.actions

import android.content.Context

/**
 * Handles commands that don't need the network or the AI -- fast, free, works with no
 * connectivity. If nothing here matches, the caller should fall through to GeminiClient.
 *
 * This is intentionally a small, explicit set of patterns rather than a claim of full NLU --
 * matching the brief's "offline basic commands" requirement without pretending a regex router
 * understands open-ended language the way an LLM does.
 */
class OfflineCommandRouter(context: Context) {

    private val actions = PhoneActions(context)

    sealed class Outcome {
        data class Handled(val spokenReply: String) : Outcome()
        object NotHandled : Outcome()
    }

    fun route(transcript: String): Outcome {
        val text = transcript.trim().lowercase()

        openAppRegex.find(text)?.let { match ->
            val appName = match.groupValues[1].trim()
            return if (actions.openApp(appName)) {
                Outcome.Handled("Opening $appName.")
            } else {
                Outcome.Handled("I couldn't find an app called $appName.")
            }
        }

        callRegex.find(text)?.let { match ->
            val name = match.groupValues[1].trim()
            return when (actions.callContact(name)) {
                PhoneActions.CallResult.DIALED -> Outcome.Handled("Calling $name.")
                PhoneActions.CallResult.NOT_FOUND -> Outcome.Handled("I couldn't find $name in your contacts.")
                PhoneActions.CallResult.NO_PERMISSION -> Outcome.Handled("I need call and contacts permission for that.")
            }
        }

        if (text.contains("flashlight on") || text.contains("turn on the flashlight") || text.contains("turn on flashlight")) {
            return Outcome.Handled(if (actions.setFlashlight(true)) "Flashlight on." else "This device has no flash I can control.")
        }
        if (text.contains("flashlight off") || text.contains("turn off the flashlight") || text.contains("turn off flashlight")) {
            return Outcome.Handled(if (actions.setFlashlight(false)) "Flashlight off." else "This device has no flash I can control.")
        }

        volumeRegex.find(text)?.let { match ->
            val pct = match.groupValues[1].toIntOrNull() ?: return@let
            actions.setVolumePercent(pct.coerceIn(0, 100))
            return Outcome.Handled("Volume set to $pct percent.")
        }

        if (text.contains("what time is it") || text.contains("what's the time") || text == "time") {
            return Outcome.Handled("It's ${actions.currentTimeSpoken()}.")
        }
        if (text.contains("what's the date") || text.contains("what day is it") || text == "date") {
            return Outcome.Handled("Today is ${actions.currentDateSpoken()}.")
        }

        setAlarmRegex.find(text)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val isPm = match.groupValues[3].contains("p")
            return Outcome.Handled(
                if (actions.setAlarm(hour, minute, isPm)) {
                    "Alarm set."
                } else {
                    "I couldn't set that alarm."
                }
            )
        }

        return Outcome.NotHandled
    }

    companion object {
        private val openAppRegex = Regex("""(?:open|launch|start)\s+(.+)""")
        private val callRegex = Regex("""call\s+(.+)""")
        private val volumeRegex = Regex("""(?:set\s+)?volume\s+(?:to\s+)?(\d{1,3})(?:\s*(?:percent|%))?""")
        private val setAlarmRegex = Regex(
            """set (?:an |a )?alarm for (\d{1,2})(?::(\d{2}))?\s*(am|pm)?"""
        )
    }
}
