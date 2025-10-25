# ElderEase Project Structure

This document provides an overview of the ElderEase project structure and explains the purpose of each component.

## Project Overview

ElderEase is organized into several key packages, each responsible for a specific aspect of the application's functionality:

```
app/
├── src/main/java/com/veiren/elderease/
│   ├── ai/                 # AI and voice assistant components
│   ├── data/               # Data models and repositories
│   ├── service/            # Background services and receivers
│   ├── ui/                 # UI components and themes
│   └── [Activity].kt       # Main application screens
```

## Package Structure

### ai/ - AI and Voice Assistant Components

This package contains all components related to the Aimybox AI integration:

- **AimyboxManager.kt**: Manages the Aimybox voice assistant lifecycle, including starting/stopping recognition and handling timeouts
- **AIResponseGenerator.kt**: Generates contextual responses for various scenarios (greetings, well-being checks, etc.)

### data/ - Data Models and Repositories

This package handles all data-related functionality:

- **EmergencyContact.kt**: Data class for emergency contact information
- **Mood.kt**: Enum class representing different mood states for well-being tracking
- **Reminder.kt**: Data class for medication reminders
- **ReminderRepository.kt**: Repository for managing medication reminders
- **UserPreferencesRepository.kt**: Repository for user preferences and settings
- **WellBeingRepository.kt**: Repository for well-being tracking data
- **WellBeingResponse.kt**: Data class for well-being response records

### service/ - Background Services and Receivers

This package contains background services and broadcast receivers:

- **MorningGreetingReceiver.kt**: Handles morning greeting notifications
- **ReminderNotificationService.kt**: Manages medication reminder scheduling and notifications
- **ReminderReceiver.kt**: Handles reminder broadcast events
- **TextToSpeechService.kt**: Manages text-to-speech functionality
- **VoiceActivationService.kt**: Handles voice activation (e.g., "Hey ElderEase")
- **WellBeingReceiver.kt**: Handles well-being check notifications

### ui/theme/ - UI Themes and Styling

This package contains the application's theme definitions:

- **Color.kt**: Color palette definitions
- **Theme.kt**: Theme composition and styling
- **Type.kt**: Typography definitions

## Main Application Components

### ElderEaseApplication.kt

The custom Application class that initializes the Aimybox SDK and provides it to the rest of the application.

### ElderEaseMainActivity.kt

The main entry point of the application after the initial setup. This activity provides:

- Quick access to all major features
- Voice assistant activation
- Navigation to other screens
- Emergency SOS functionality

### AliasSetupActivity.kt

The first-time setup screen where users enter their preferred name/alias.

### ChatDialog.kt

The chat interface component that allows users to interact with the AI assistant through text input.

### WellBeingDialog.kt

The well-being check component that allows users to report their daily mood.

### RemindersDialog.kt

The medication reminder management component that allows users to view and manage their medication schedule.

### SettingsDialog.kt

The settings component that allows users to customize their experience.

## Data Flow

The application follows a unidirectional data flow pattern:

1. **UI Components** trigger actions based on user input
2. **Repositories** handle data operations (local storage, API calls)
3. **Services** perform background operations (notifications, TTS)
4. **AI Components** process voice/text input and generate responses
5. **UI Components** update based on data changes

## Dependency Injection

The application uses constructor injection for dependencies:

- Repositories are injected into activities/services
- Services are initialized in the Application class
- AI components are managed through the AimyboxManager

## Testing

The application includes both unit tests and instrumented tests:

- Unit tests are located in `src/test/`
- Instrumented tests are located in `src/androidTest/`

## Build Configuration

The project uses Gradle with Kotlin DSL for build configuration:

- **build.gradle.kts**: Main build configuration
- **gradle/libs.versions.toml**: Dependency version management
- **proguard-rules.pro**: ProGuard configuration for release builds

## Resources

The application resources are organized in the `res/` directory:

- **drawable/**: Image resources
- **mipmap/**: Launcher icons
- **values/**: String, color, and theme resources
- **xml/**: Configuration files (backup rules, data extraction rules)