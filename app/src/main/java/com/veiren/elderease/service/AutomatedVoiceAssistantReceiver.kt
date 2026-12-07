package com.veiren.elderease.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.veiren.elderease.ai.AIResponseGenerator
import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date

/** Daily spoken check-ins (morning, noon, evening). */
class AutomatedVoiceAssistantReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slot = runCatching {
            AlarmScheduler.CheckInSlot.valueOf(intent.getStringExtra(AlarmScheduler.EXTRA_CHECK_IN_SLOT) ?: "")
        }.getOrNull() ?: return

        goAsyncSafely(context) { appContext ->
            val prefs = UserPreferencesRepository(appContext)
            val settings = prefs.currentSettings()
            if (!settings.dailyCheckIns) return@goAsyncSafely
            AlarmScheduler.scheduleCheckIn(appContext, slot) // tomorrow

            val alias = prefs.getUserAlias().first()
            val reminders = prefs.getMedicationReminders().first().filter { it.isActive }
            val message = buildMessage(slot, settings.language, alias, reminders.map { "${it.name} (${it.time})" })

            val fil = settings.language == AppLanguage.FILIPINO
            ReminderNotificationService(appContext).showReminderNotification(
                if (fil) "Kumusta ka?" else "Daily check-in",
                message
            )
            if (settings.voiceFeedback) SpeechHelper.speakOnce(appContext, message, settings.language)
        }
    }

    companion object {
        fun buildMessage(
            slot: AlarmScheduler.CheckInSlot,
            language: AppLanguage,
            alias: String?,
            medicines: List<String>,
        ): String {
            val fil = language == AppLanguage.FILIPINO
            val greeting = AIResponseGenerator(language).generateGreeting(alias, slot.hour)
            return when (slot) {
                AlarmScheduler.CheckInSlot.MORNING -> {
                    val date = SimpleDateFormat("EEEE, MMMM d", language.locale).format(Date())
                    val meds = if (medicines.isEmpty()) "" else if (fil) " Mga gamot mo ngayon: ${medicines.joinToString(", ")}." else " Your medicines today: ${medicines.joinToString(", ")}."
                    if (fil) "$greeting Ngayon ay $date.$meds Magandang araw sa iyo!"
                    else "$greeting Today is $date.$meds Have a wonderful day!"
                }
                AlarmScheduler.CheckInSlot.NOON ->
                    if (fil) "$greeting Kumain ka na ba ng tanghalian? Huwag kalimutang uminom ng tubig."
                    else "$greeting Have you had lunch? Remember to drink some water."
                AlarmScheduler.CheckInSlot.EVENING ->
                    if (fil) "$greeting Kumusta ang araw mo? Buksan ang ElderEase para itala ang iyong pakiramdam."
                    else "$greeting How was your day? Open ElderEase to record how you feel."
            }
        }
    }
}
