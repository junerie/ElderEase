# ElderEase Project Structure

```
app/src/main/java/com/veiren/elderease/
├── AliasSetupActivity.kt        # Launcher: first-time name + language, then opens the main screen
├── ElderEaseMainActivity.kt     # Home: microphone, today's medicines, SOS, shared UI components
├── ChatDialog.kt                # Typed chat with the assistant
├── WellBeingDialog.kt           # "How are you feeling?" mood picker
├── MoodHistoryActivity.kt       # Two-week mood history
├── MedicationReminderActivity.kt# Add/delete medicine reminders
├── SettingsActivity.kt          # Name, emergency contact, language, display, reminders
├── AboutActivity.kt
├── ElderEaseApplication.kt      # Re-schedules alarms on start
├── ai/
│   ├── AssistantClient.kt       # Calls the backend (Claude); falls back to offline replies
│   ├── AIResponseGenerator.kt   # Offline English/Filipino replies, greetings, mood replies
│   └── VoiceCommandParser.kt    # "Tulong", "Nainom ko na", "Tawagan si anak"… → actions
├── data/
│   ├── UserPreferencesRepository.kt # Settings, alias, emergency contact, reminders, dose log (DataStore)
│   ├── WellBeingRepository.kt   # Mood history (DataStore, JSON)
│   ├── WellBeingResponse.kt     # Mood enum (score, colour, labels)
│   ├── AppLanguage.kt           # English / Filipino
│   └── EmergencyContact.kt
├── emergency/
│   └── EmergencyHelper.kt       # Call, SMS, last known location, SOS message
├── service/
│   ├── AlarmScheduler.kt        # All exact alarms (medicine, missed-dose check, daily check-ins)
│   ├── ReminderReceiver.kt      # Medicine due → notification + speech + tomorrow's alarm
│   ├── MedicationReceivers.kt   # "Nainom ko na" button, missed-dose text to family, boot re-schedule
│   ├── AutomatedVoiceAssistantReceiver.kt # Daily spoken check-ins
│   ├── ReminderNotificationService.kt
│   ├── TextToSpeechService.kt   # Screen TTS (queues text until ready) + SpeechHelper for receivers
│   └── ReceiverUtils.kt         # goAsync helper for receivers
└── ui/theme/                    # Colours, typography, large-text / high-contrast / language theme

app/src/test/…                   # Unit tests (parser, replies, alarms, mood storage, phone numbers)

backend/                         # Node server: POST /chat → Claude. Holds the API key, not the app.
├── server.mjs
├── prompt.mjs                   # System prompt + request validation
└── prompt.test.mjs
```

## How a few things work

- **Language**: `AppSettings.language` is provided to every screen via `ElderEaseAppTheme`; UI text uses
  `tr("English", "Filipino")`. The same setting picks the speech recognizer and TTS language and is sent to the backend.
- **Large text** scales all `sp` sizes by 1.3× through `LocalDensity`; **high contrast** swaps the colour scheme.
- **Reminders** are one-shot exact alarms; each receiver schedules the next one. `BootReceiver` and
  `ElderEaseApplication` put them back after a reboot or update.
- **SOS** shows a 10-second cancellable countdown, then `EmergencyHelper.triggerSos` texts (with location) and calls.
