# ElderEase - Your Personal AI Companion for Independent Senior Living

## 🧓 Overview

ElderEase is a voice-controlled Android assistant designed specifically for elderly users — powered by Aimybox AI for smart, natural conversations. It provides offline-friendly support, reminders, and emergency response tools — all through a simple and intuitive interface.

## 🩺 Problem

Many seniors who live alone often:

- Forget to take medication on time
- Feel socially isolated or anxious
- Struggle with complex smartphone apps and small interfaces
- Find it hard to call for help quickly in emergencies

## 💡 Solution

ElderEase addresses these challenges with a specialized design focused on accessibility and ease of use for seniors.

## 🔑 Key Features

### 🎙️ Aimybox AI Voice Assistant
- Natural two-way conversation using Aimybox's speech recognition and TTS
- Works both online and offline for essential tasks
- Can answer general questions, tell jokes, share news, or read weather updates
- Learns user preferences over time (custom greetings, responses, etc.)

### 💬 Chatbox + Voice Interface
- "Talk or type" design for accessibility — supports both text and speech
- Built-in Aimybox Chat Dialog with memory of past interactions
- Voice activation command: "Hey ElderEase"

### ⏰ Smart Reminders
- Medication reminders with voice and vibration alerts
- Scheduled daily well-being checks ("How are you feeling today?")
- Custom reminders for appointments or meals

### 🆘 Emergency SOS System
- One-tap SOS button (and voice command: "Help!")
- Automatically calls pre-set emergency contacts
- Sends location info and text message to family members (optional with permissions)

### ❤️ Well-Being & Mood Tracking
- Simple daily mood input (Great / Good / Okay / Not Good)
- Tracks trends and provides caring feedback via voice
- Optional data sync with caregivers or doctors

### 📞 Voice-Activated Actions
- Call or message family by saying "Call my daughter" or "Send message to John"
- Control device features like brightness and volume hands-free

### 🧠 Personalized AI Experience
- Uses Aimybox Manager for customizable skills and dialogue scenarios
- Can integrate with external APIs (weather, news, reminders, etc.)
- Private and secure — minimal cloud dependency

## 🌐 Tech Stack

- **Android (Kotlin, Jetpack Compose)** for accessibility-first UI
- **Aimybox SDK** for speech processing and AI dialogue management
- **TextToSpeech (TTS) + SpeechRecognizer** for offline voice control
- **DataStore** for local data storage (preferences, reminders, mood tracking)
- **Coroutines** for background task handling

## 📱 UI/UX Design Principles

ElderEase follows these design principles to ensure accessibility for seniors:

1. **Large Touch Targets** - All buttons and interactive elements are at least 48dp
2. **High Contrast** - Clear visual hierarchy with sufficient color contrast
3. **Simple Navigation** - Minimal screens with clear purpose
4. **Voice First** - Voice commands as primary interaction method
5. **Text Alternative** - All voice features have text alternatives
6. **Consistent Feedback** - Visual, auditory, and haptic feedback for all actions

## 🚀 Getting Started

### Prerequisites
- Android Studio with Kotlin support
- Android device or emulator running Android 6.0 (API level 23) or higher
- Aimybox account (free to create at [aimybox.com](https://aimybox.com))

### Setup Instructions

1. Clone the repository
2. Open the project in Android Studio
3. Create an Aimybox account and project at [https://aimybox.com](https://aimybox.com)
4. Enable the voice skills you want to use
5. Copy your project's API key from the project settings
6. In `ElderEaseApplication.kt`, replace the placeholder API key:
   ```kotlin
   private const val AIMYBOX_API_KEY = "your-actual-aimybox-api-key"
   ```
7. Sync the project with Gradle files
8. Build and run the application on your device or emulator

## 🏗️ Architecture

The app follows a clean architecture pattern with the following components:

```
app/
├── src/main/java/com/veiren/elderease/
│   ├── ai/                 # Aimybox integration and AI services
│   ├── data/               # Data models and repositories
│   ├── service/            # Background services and receivers
│   ├── ui/                 # UI components and themes
│   ├── ElderEaseMainActivity.kt  # Main application entry point
│   ├── ChatDialog.kt       # Chat interface component
│   ├── WellBeingDialog.kt  # Well-being tracking component
│   ├── RemindersDialog.kt  # Medication reminders component
│   └── SettingsDialog.kt   # Application settings component
```

## 🧪 Testing

The app includes both unit tests and instrumented tests:

- Unit tests are located in `src/test/`
- Instrumented tests are located in `src/androidTest/`

To run tests:
```bash
# Run unit tests
./gradlew test

# Run instrumented tests
./gradlew connectedAndroidTest
```

## 🛡️ Privacy & Security

ElderEase is designed with privacy in mind:

- **Minimal Data Collection** - Only collects necessary data for app functionality
- **Local Storage** - Most data is stored locally on the device
- **Permission Control** - Requests only essential permissions with clear explanations
- **Offline First** - Core features work without internet connectivity

## 🌟 Vision

To create an Alexa-style digital care companion, but one that is:

- **Simpler** - For elderly users with limited tech experience
- **Offline-first** - To work without constant internet
- **More empathetic** - Designed around companionship and well-being rather than productivity

## 🤝 Contributing

We welcome contributions from the community! To contribute:

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 📞 Support

For issues, questions, or feedback, please:

1. Check the [issues](https://github.com/your-username/elderease/issues) page
2. Create a new issue if your problem isn't already reported
3. Contact the development team at [support@elderease.com](mailto:support@elderease.com)

## 🙏 Acknowledgments

- [Aimybox](https://aimybox.com) - For the amazing voice assistant SDK
- All contributors who have helped shape ElderEase
- The elderly community for inspiring this project