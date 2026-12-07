# ElderEase — Your Personal AI Companion for Independent Senior Living

ElderEase is an Android app for older adults who live on their own. It speaks and listens in
**English or Filipino**, reminds them to take their medicine, checks in on how they feel, and
calls and texts their family when they press **SOS**.

## Features

| | |
|---|---|
| 🎙️ **Talk or type** | Tap the big microphone and speak, or use Chat. Works in English and Filipino/Tagalog. |
| 🤖 **AI assistant (Claude)** | Warm, short, spoken answers from Claude through a small backend. Falls back to built-in offline replies when there is no internet. |
| 🗣️ **Voice commands** | "Tulong!" / "Help!" → SOS · "Tawagan si anak" / "Call my daughter" → calls family · "Nainom ko na" / "I took my medicine" → logs the dose · "Paalala" / "Reminders" → opens reminders |
| 🆘 **SOS** | 10-second countdown (cancel if it was an accident), then calls the emergency contact and texts them a Google Maps link to your location. |
| 💊 **Medicine reminders** | Exact-time alarms with a spoken reminder and a **"Nainom ko na / I took it"** button. If a dose isn't confirmed within 30 minutes, the family contact gets a text. Alarms come back after the phone restarts. |
| ❤️ **Mood check-ins** | Daily "How are you feeling?" with a two-week mood history. Flags a run of hard days. |
| ⏰ **Daily check-ins** | Spoken greetings at 7 AM, 12 PM and 5 PM (can be turned off). |
| 👓 **Accessibility** | Large text mode, high-contrast mode (black/yellow), big buttons, everything read aloud. |

ElderEase does not replace a doctor or emergency services. In immediate danger, call **911**.

## Build and run

Requirements: Android Studio (or JDK 17+ and the Android SDK, platform 36).

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Run the unit tests with:

```bash
./gradlew :app:testDebugUnitTest
```

On first launch, the app asks for the user's name and language. Then open **Settings** to add an
**emergency contact**. The app will ask for permission to call, text and read location, which SOS needs.

## AI backend

The Anthropic API key must **never** be put in the app: anyone can unpack an APK and read it. Instead, the
app talks to the small server in [`backend/`](backend/), which holds the key and calls Claude
(`claude-opus-5-5`).

Without a backend, the app still works and uses its offline replies.

### 1. Run the backend

```bash
cd backend
npm install
cp .env.example .env    # then fill in ANTHROPIC_API_KEY and APP_TOKEN
npm start
```

For local testing you can sign in with `ant auth login` instead of putting an API key in `.env`.

Deploy it anywhere that runs Node 20+ (Render, Railway, Fly.io, a VPS, …) and serve it over **HTTPS**.

### 2. Point the app at it

Add these lines to `local.properties` in the project root. That file is git-ignored, so the values stay off GitHub:

```properties
elderease.backendUrl=https://your-backend.example.com
elderease.appToken=the-same-APP_TOKEN-as-in-backend-.env
```

Rebuild the app. **About → AI assistant: online** confirms that it picked the values up.

The app token stops casual misuse of your server. It can still be pulled out of the APK, so keep the
backend's rate limit on and watch your usage in the Anthropic Console.

## Project structure

See [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md).

## Author

Junerie N. Vicoy
