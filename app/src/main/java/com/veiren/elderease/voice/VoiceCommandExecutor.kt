package com.veiren.elderease.voice

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import com.veiren.elderease.CareNotesActivity
import com.veiren.elderease.MedicationReminderActivity
import com.veiren.elderease.SettingsActivity
import com.veiren.elderease.VitalsMonitorActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CommandExecutionResult(
    val handledLocally: Boolean,
    val spokenFeedback: String,
    val openElderEaseScreen: ElderEaseScreen? = null,
    val triggerSos: Boolean = false
)

/**
 * Executes structured [VoiceCommand]s safely using Android system Intents, CameraManager,
 * and AudioManager media key dispatches.
 */
class VoiceCommandExecutor(private val context: Context) {

    companion object {
        private const val TAG = "VoiceCommandExecutor"
        private const val AUTO_PLAY_DELAY_MS = 1500L
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    fun execute(command: VoiceCommand): CommandExecutionResult {
        return when (command) {
            is VoiceCommand.OpenAndPlayMedia -> executeOpenAndPlayMedia(command)
            is VoiceCommand.MediaControl -> executeMediaControl(command.action)
            is VoiceCommand.OpenApp -> executeOpenApp(command.app)
            is VoiceCommand.ToggleFlashlight -> executeToggleFlashlight(command.turnOn)
            is VoiceCommand.OpenElderEaseScreen -> executeOpenScreen(command.screen)
            is VoiceCommand.TellTime -> {
                val now = SimpleDateFormat("h:mm a, EEEE", Locale.getDefault()).format(Date())
                CommandExecutionResult(
                    handledLocally = true,
                    spokenFeedback = "It is $now."
                )
            }
            VoiceCommand.TriggerEmergencySos -> CommandExecutionResult(
                handledLocally = false,
                spokenFeedback = "Opening Emergency SOS now.",
                triggerSos = true
            )
            is VoiceCommand.AskAssistant -> CommandExecutionResult(
                handledLocally = false,
                spokenFeedback = ""
            )
        }
    }

    private fun executeOpenAndPlayMedia(command: VoiceCommand.OpenAndPlayMedia): CommandExecutionResult {
        val query = command.query
        return when (command.targetApp) {
            MediaApp.YOUTUBE_MUSIC -> {
                val ytMusicPkg = "com.google.android.apps.youtube.music"
                if (!query.isNullOrBlank()) {
                    val mediaSearchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                        setPackage(ytMusicPkg)
                        putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        putExtra(SearchManager.QUERY, query)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStartActivity(mediaSearchIntent)) {
                        return CommandExecutionResult(true, "Playing $query on YouTube Music.")
                    }
                    val deepLinkIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://music.youtube.com/search?q=${Uri.encode(query)}")
                    ).apply {
                        setPackage(ytMusicPkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStartActivity(deepLinkIntent)) {
                        return CommandExecutionResult(true, "Opening $query on YouTube Music.")
                    }
                    openWebUrl("https://music.youtube.com/search?q=${Uri.encode(query)}")
                    return CommandExecutionResult(true, "Opening YouTube Music in your browser.")
                } else {
                    val launched = launchPackage(ytMusicPkg)
                    if (launched) {
                        if (command.shouldAutoPlay) {
                            scheduleMediaKeyDispatch(KeyEvent.KEYCODE_MEDIA_PLAY, AUTO_PLAY_DELAY_MS)
                        }
                        return CommandExecutionResult(true, "Opening YouTube Music and playing your music.")
                    }
                    openWebUrl("https://music.youtube.com")
                    return CommandExecutionResult(true, "YouTube Music app is not installed, opening YouTube Music in browser.")
                }
            }

            MediaApp.YOUTUBE -> {
                val ytPkg = "com.google.android.youtube"
                if (!query.isNullOrBlank()) {
                    val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                        setPackage(ytPkg)
                        putExtra(SearchManager.QUERY, query)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStartActivity(searchIntent)) {
                        return CommandExecutionResult(true, "Searching YouTube for $query.")
                    }
                    openWebUrl("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
                    return CommandExecutionResult(true, "Opening YouTube for $query.")
                } else {
                    return if (launchPackage(ytPkg)) {
                        if (command.shouldAutoPlay) {
                            scheduleMediaKeyDispatch(KeyEvent.KEYCODE_MEDIA_PLAY, AUTO_PLAY_DELAY_MS)
                        }
                        CommandExecutionResult(true, "Opening YouTube.")
                    } else {
                        openWebUrl("https://www.youtube.com")
                        CommandExecutionResult(true, "Opening YouTube in your browser.")
                    }
                }
            }

            MediaApp.SPOTIFY -> {
                val spotifyPkg = "com.spotify.music"
                if (!query.isNullOrBlank()) {
                    val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                        setPackage(spotifyPkg)
                        putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        putExtra(SearchManager.QUERY, query)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStartActivity(searchIntent)) {
                        return CommandExecutionResult(true, "Playing $query on Spotify.")
                    }
                    val uriIntent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(query)}")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStartActivity(uriIntent)) {
                        return CommandExecutionResult(true, "Opening $query on Spotify.")
                    }
                    return CommandExecutionResult(true, "Spotify is not installed on this phone.")
                } else {
                    return if (launchPackage(spotifyPkg)) {
                        if (command.shouldAutoPlay) {
                            scheduleMediaKeyDispatch(KeyEvent.KEYCODE_MEDIA_PLAY, AUTO_PLAY_DELAY_MS)
                        }
                        CommandExecutionResult(true, "Opening Spotify and playing music.")
                    } else {
                        CommandExecutionResult(true, "Spotify is not installed on this phone.")
                    }
                }
            }

            MediaApp.DEFAULT_MUSIC -> {
                if (!query.isNullOrBlank()) {
                    val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                        putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        putExtra(SearchManager.QUERY, query)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStartActivity(searchIntent)) {
                        return CommandExecutionResult(true, "Playing $query.")
                    }
                }
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                val ytMusicInstalled = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.youtube.music") != null
                if (query.isNullOrBlank() && ytMusicInstalled) {
                    launchPackage("com.google.android.apps.youtube.music")
                    scheduleMediaKeyDispatch(KeyEvent.KEYCODE_MEDIA_PLAY, AUTO_PLAY_DELAY_MS)
                    return CommandExecutionResult(true, "Playing music on YouTube Music.")
                }
                return CommandExecutionResult(true, "Resuming your music.")
            }
        }
    }

    private fun executeMediaControl(action: MediaControlAction): CommandExecutionResult {
        val (keyCode, spoken) = when (action) {
            MediaControlAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE to "Paused music."
            MediaControlAction.RESUME -> KeyEvent.KEYCODE_MEDIA_PLAY to "Resuming music."
            MediaControlAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT to "Playing next song."
            MediaControlAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS to "Going to previous song."
            MediaControlAction.STOP -> KeyEvent.KEYCODE_MEDIA_STOP to "Stopped music."
        }
        dispatchMediaKey(keyCode)
        return CommandExecutionResult(handledLocally = true, spokenFeedback = spoken)
    }

    private fun executeOpenApp(app: SupportedApp): CommandExecutionResult {
        return when (app) {
            SupportedApp.CAMERA -> {
                val ok = tryStartActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                CommandExecutionResult(true, if (ok) "Opening Camera." else "Unable to open Camera.")
            }
            SupportedApp.CLOCK -> {
                val ok = tryStartActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                CommandExecutionResult(true, if (ok) "Opening Clock and Alarms." else "Unable to open Clock.")
            }
            SupportedApp.PHONE -> {
                val ok = tryStartActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                CommandExecutionResult(true, if (ok) "Opening Phone dialer." else "Unable to open Phone.")
            }
            SupportedApp.MESSAGES -> {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_APP_MESSAGING)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val ok = tryStartActivity(intent)
                CommandExecutionResult(true, if (ok) "Opening Messages." else "Unable to open Messages.")
            }
            else -> {
                val launched = app.packageNames.any { launchPackage(it) }
                if (launched) {
                    CommandExecutionResult(true, "Opening ${app.displayName}.")
                } else {
                    CommandExecutionResult(true, "${app.displayName} is not installed on this phone.")
                }
            }
        }
    }

    private fun executeToggleFlashlight(turnOn: Boolean): CommandExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (cameraId != null) {
                cm.setTorchMode(cameraId, turnOn)
                CommandExecutionResult(
                    handledLocally = true,
                    spokenFeedback = if (turnOn) "Flashlight turned on." else "Flashlight turned off."
                )
            } else {
                CommandExecutionResult(true, "This phone does not have a flashlight.")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to toggle flashlight", e)
            CommandExecutionResult(true, "Could not toggle the flashlight right now.")
        }
    }

    private fun executeOpenScreen(screen: ElderEaseScreen): CommandExecutionResult {
        val targetClass = when (screen) {
            ElderEaseScreen.VITALS -> VitalsMonitorActivity::class.java
            ElderEaseScreen.MEDICATIONS -> MedicationReminderActivity::class.java
            ElderEaseScreen.CARE_NOTES -> CareNotesActivity::class.java
            ElderEaseScreen.SETTINGS -> SettingsActivity::class.java
        }
        val intent = Intent(context, targetClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val label = when (screen) {
            ElderEaseScreen.VITALS -> "Health and Watch Vitals"
            ElderEaseScreen.MEDICATIONS -> "Medication Reminders"
            ElderEaseScreen.CARE_NOTES -> "Care Notes"
            ElderEaseScreen.SETTINGS -> "Settings"
        }
        return if (tryStartActivity(intent)) {
            CommandExecutionResult(true, "Opening $label.", openElderEaseScreen = screen)
        } else {
            CommandExecutionResult(true, "Could not open $label.")
        }
    }

    private fun launchPackage(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return tryStartActivity(launchIntent)
    }

    private fun openWebUrl(url: String) {
        tryStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun tryStartActivity(intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start activity for ${intent.action}", e)
            false
        }
    }

    private fun scheduleMediaKeyDispatch(keyCode: Int, delayMs: Long) {
        mainHandler.postDelayed({ dispatchMediaKey(keyCode) }, delayMs)
    }

    private fun dispatchMediaKey(keyCode: Int) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val eventTime = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (e: Exception) {
            Log.w(TAG, "Failed dispatching media key $keyCode", e)
        }
    }
}
