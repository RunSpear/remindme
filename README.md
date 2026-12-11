# RemindMe

**A lightweight, offline-first, friend-like Android reminder app built with Kotlin, Jetpack Compose, and Material 3.**

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)](#tech-stack--build-environment)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](#tech-stack--build-environment)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](#material-3-expressive-design--color-themes)
[![Offline First](https://img.shields.io/badge/Offline--First-100%25%20Local%20Alarms-0E9F6E)](#3-tier-local-first-parsing-brain)
[![Vibe Coded](https://img.shields.io/badge/Built%20With-Vibecoding-FF6B6B)](#why-i-built-this-vibecoded-for-myself)

---

## Why I Built This (Vibecoded for Myself)

> **Full transparency:** This project is **vibecoded**! I built it with AI assistance because I genuinely needed a reminder app like this for myself — and nothing on the Play Store quite matched how I actually think and organize tasks.
>
> Most reminder apps either feel like filling out a tax form (title, date picker, time picker, folder, priority, repeat...) or punish you with angry red **OVERDUE** counters when life gets busy. I wanted something that feels like texting a sharp, chill friend: drop `"tmrw 9am check notes"` or `"remind me to reply to mom after dinner"` from anywhere on my phone (even offline), organize spaces like *Main*, *College*, and *Gym* with distinct colors, get nudged until urgent stuff is actually done, and silently roll missed items forward without guilt.
>
> Because it was vibecoded for personal daily use, it prioritizes speed, zero subscriptions, bring-your-own-API-key (or 100% offline with zero keys), and hackability over enterprise boilerplate. Feel free to fork, tweak, or build it for yourself!

---

## Key Features

### 1. Friend-Like Chat Interface & Custom Spaces (Chat Containers)
- **Custom Spaces (`ChatContainerEntity`):** Organize reminders into dedicated chat spaces (*Main*, *College*, *Gym*, *Home*, etc.), each with its own curated emoji avatar and independent vibrant color theme.
- **Live Chat Header:** Replaces static app bars with a tinted, edge-to-edge header showing the space avatar, horizontal pill switcher, and live status subtitle (*"Thinking..."*, *"X queued offline"*, *"X active reminders · Ready"*, or *"All clear · Ready"*).
- **Human-Like Messaging Feel:**
  - Smart 3-minute same-sender message grouping with tight intra-group spacing and asymmetric bubble tails.
  - Floating date divider pills (`Today`, `Yesterday`, `Dec 11`).
  - Warm, varied conversational bot confirmations (*"Got it — I'll ping you at 6:00 PM to call dad"*, *"Locked in for tomorrow at 9:00 AM"*).
  - Compact inline action chips under each reminder card: **Done**, **Edit**, **Delete**, **Nag** (Urgent), and **Break down**.
  - Animated 3-dot bouncing typing indicator while AI is thinking.
  - Friendly empty-state greeting card with 3 tappable starter chips when a space is empty.
  - Floating pill composer docked above the keyboard with a `!` urgent toggle chip, bouncy spring Send button, and subtle haptic feedback.
- **Reminder-Safe Clear Chat:** Clearing a space lets you choose between:
  1. **Clear Messages Only (Recommended):** Wipes chat bubbles in that space while keeping all active reminders, alarms, and Calendar items intact.
  2. **Clear Chat & Pending Reminders:** Wipes messages *and* cancels/deletes pending reminders belonging to that space.

### 2. Material 3 Expressive Design & Color Themes
- **6 Vibrant Light & Dark Palettes** with rich `surfaceContainer` tonal layering (no flat pure-black/grey dark mode):
  - `Dynamic` (Android 12+ wallpaper colors, Cobalt fallback)
  - `Cobalt` · `Coral` · `Mint` · `Violet` · `Amber`
- **Per-Space Animated Theme Override:** Switching between spaces smoothly cross-fades the entire chat palette (`animateColorAsState`).
- **Global Appearance & Theme Controls:** Choose `System`, `Light`, or `Dark` appearance plus global theme for Calendar and Settings.
- **Edge-to-Edge & Spring Motion:** `enableEdgeToEdge()` with transparent system bars and reusable spring physics across bubbles, pills, buttons, and sheets.

### 3. 3-Tier Local-First Parsing Brain (with Primary + Backup AI Failover)
Every message — from Chat, Quick Tile, Share Sheet, or Daily Check-In — passes through a fast, resilient 3-tier pipeline:

```text
Incoming Text (+ exact created_at timestamp)
   │
   ▼
[Tier 1] Offline Fast Parser (0ms, pure Kotlin regex + java.time)
   ├── Match ──▶ Save to Room + Schedule Exact Alarm + Confirm Immediately
   │
   ▼ (messy natural language)
[Tier 2] OpenAI-Compatible REST Client (HttpURLConnection + org.json, zero SDKs)
   ├── Attempt Primary Endpoint (12s connect / 20s read, HTTP 400 optional-field retry)
   ├── Fail? ──▶ Immediately Failover to Optional Backup Endpoint
   ├── Match ──▶ Save to Room + Schedule Exact Alarm + Confirm Immediately
   │
   ▼ (offline, missing key, timeout, 429, 5xx)
[Tier 3] WorkManager Background Retry Queue (NetworkType.CONNECTED + exponential backoff)
   └── Saves with exact created_at ─▶ Posts "Queued — will schedule once online"
       ─▶ Resolves relative times from original created_at when back online
       ─▶ Updates chat bubble IN PLACE & schedules alarm
```

*(If all configured endpoints return non-retryable config errors like HTTP `400`/`401`/`403`/`404`, RemindMe surfaces a clear error hint in chat instead of retrying forever.)*

### 4. On-Demand "Break It Down"
- Tapping **Break down** on any reminder asks your configured AI endpoint (using the same Primary → Backup failover chain) for **3–5 concrete micro-tasks** (15–30 min each).
- Renders an interactive checklist card right in the chat feed where you check the steps you want and tap **Add Selected** to turn them into real scheduled reminders in the same space.

### 5. Forgiving Scheduling Engine (100% Local)
- **Exact Alarms & Reboot Persistence:** Uses `AlarmManager.setExactAndAllowWhileIdle` (with graceful inexact fallback if exact alarms aren't granted) plus a `BOOT_COMPLETED` receiver that reschedules all pending/snoozed reminders after a phone restart.
- **Direct Notification Controls:** Every reminder notification includes:
  - **Done:** Marks complete, cancels any urgent nag loop, dismisses notification.
  - **Snooze 15m:** Reschedules +15 minutes and pauses nagging.
  - **Reply (`RemoteInput`):** Type e.g. `"tomorrow 5pm"` or `"in 2h"` straight from the notification shade to reschedule that reminder without opening the app.
- **Escalating Urgent Nag Loop:** Prefixing `!` or `urgent` (or toggling the `!` chip / **Nag** chip) re-pings every 15 minutes until you explicitly hit **Done** or **Snooze**.
- **Guilt-Free Midnight Auto-Rollover:** A daily `00:05` `WorkManager` job silently rolls previous-day pending reminders to today at `9:00 AM`, increments `rolloverCount`, and shows a calm *"Moved to today"* badge — never harsh red "OVERDUE" warnings.

### 6. Zero-Friction Capture (Never Have to Open the App)
- **Quick Settings Tile (`Quick Remind`):** Launches a lightweight translucent dialog with a scrollable space selector and auto-focused text field. Hit Enter → brief Toast → closes immediately.
- **Android Share Sheet (`ACTION_SEND` `text/plain`):** Share links or messages from WhatsApp, browsers, or any app straight into the same quick-capture dialog.
- **Auto-Watch VIPs (`NotificationListenerService`):** Add VIP contact names (e.g., `"Dad"`) and per-contact wait timers (default 30 min) in Settings. If an incoming notification from another app matches a VIP and you haven't cleared/replied to it when the timer fires, RemindMe creates *"Reply to [Contact]"*. Clearing the notification early cancels the timer automatically. Strictly ignores its own package to prevent loops.
- **Daily Check-In Ping:** Configurable daily notification (default 9:00 PM) asking *"Anything to remember for tomorrow?"* with an inline `RemoteInput` reply box that turns replies straight into reminders.

### 7. Container-Aware Monthly Calendar
- Custom lightweight Compose 7-column calendar grid (no heavy third-party calendar libraries).
- Displays up to **3 container-themed colored dots** underneath dates with active reminders.
- Tapping any date lists that day's reminders with tinted space badges (e.g., `📚 College`, `💪 Gym`), haptic checkboxes, and inline Edit/Delete actions.

---

## Offline Shorthand Cheat Sheet (Tier 1 — 0ms, No Internet Needed)

| Input Example | Parsed Title | Scheduled For | Urgent Nag? |
| :--- | :--- | :--- | :---: |
| `in 20m stretch` | `stretch` | Now + 20 min | No |
| `check oven 15m` | `check oven` | Now + 15 min | No |
| `2h take meds` | `take meds` | Now + 2 hours | No |
| `in 3d cancel free trial` | `cancel free trial` | Now + 3 days | No |
| `in 1w follow up` | `follow up` | Now + 1 week | No |
| `call dad 6pm` | `call dad` | Today 6:00 PM *(or tomorrow if past)* | No |
| `submit form at 18:30` | `submit form` | Today 6:30 PM *(or tomorrow if past)* | No |
| `tmrw 9am check notes` | `check notes` | Tomorrow 9:00 AM | No |
| `tonight pack gym bag` | `pack gym bag` | Today 9:00 PM | No |
| `next mon 10:30am dentist` | `dentist` | Next Monday 10:30 AM | No |
| `! pay rent 5pm` | `pay rent` | Today 5:00 PM | **Yes (15m nag)** |
| `urgent submit assignment 11pm` | `submit assignment` | Today 11:00 PM | **Yes (15m nag)** |

Any messy natural language that Tier 1 doesn't match (e.g., *"remind me to water the plants sometime Saturday afternoon"*) automatically falls through to **Tier 2** (AI) or **Tier 3** (Offline Queue).

---

## AI Provider Presets & Failover Configuration

AI is **100% optional** — the app works offline out of the box with Tier 1. To enable Tier 2 natural-language parsing and **Break down**, open **Settings** and configure a **Primary AI Provider** (plus an optional **Backup AI Provider** for automatic failover).

One-tap preset chips in Settings fill the Base URL and Model Name without wiping your typed API key:

| Preset | Base URL | Default Model | `reasoning_effort` |
| :--- | :--- | :--- | :--- |
| **Groq** *(Default)* | `https://api.groq.com/openai/v1` | `qwen/qwen3.8-27b` | `"none"` |
| **OpenRouter Free** | `https://openrouter.ai/api/v1` | `openrouter/free` | *(omitted)* |
| **Gemini** | `https://generativelanguage.googleapis.com/v1beta/openai` | `gemini-3.8-flash` | `"low"` |
| **Any OpenAI-Compatible** | Your custom `.../v1` URL | Your model ID | Auto (`none` for `qwen/*`, `low` for `openai/gpt-oss*` / `gemini-*`, omitted otherwise) |

- Both Primary and Backup sections include **Test Primary** / **Test Backup** buttons that ping your endpoint with `Reply with {"ok": true}` and display live latency (`Connected (342 ms)`) or exact HTTP errors (`HTTP 401: Invalid API Key`).
- If a provider rejects `response_format` or `reasoning_effort` with HTTP `400`, the client automatically retries that same endpoint once without those optional fields before failing over.

---

## Tech Stack & Build Environment

Built strictly with lightweight AndroidX + JDK standard libraries (zero heavy AI/HTTP/calendar SDKs):

- **Language & UI:** Kotlin `2.0.21`, Jetpack Compose (`compose-bom:2024.06.00`), Material 3 (`1.2.1`)
- **Persistence:** Room `2.6.1` with KSP `2.0.21-1.0.27` (Schema **v2** with safe `MIGRATION_1_2`) + local `SharedPreferences`
- **Background & Scheduling:** `AlarmManager`, `BroadcastReceiver`, `WorkManager 2.9.1`, Kotlin Coroutines `1.8.1`
- **Networking:** Built-in `java.net.HttpURLConnection` + `org.json`
- **Android SDK:** `minSdk = 26` (Android 8.0+), `compileSdk = 34`, `targetSdk = 34`, `buildToolsVersion = "34.0.0"`
- **Build Toolchain:** OpenJDK 21, Gradle `8.7` (`-Xmx2048m`, `org.gradle.workers.max=2`), AGP `8.5.2`

---

## Project Architecture

```text
app/src/main/java/com/reminderapp/
├── ReminderApp.kt                      # Initializes notification channels, midnight rollover & daily check-in
├── data/
│   ├── AppDatabase.kt                  # Room v2 singleton, MIGRATION_1_2, default "Main" space seeding
│   ├── AiEndpointConfig.kt             # Reusable (baseUrl, apiKey, modelName) endpoint config
│   ├── SettingsStore.kt                # Local SharedPreferences (AI endpoints, themes, last space, check-in)
│   ├── entity/                         # ChatContainerEntity, ChatMessageEntity, ReminderEntity, VipContactEntity, Enums
│   └── dao/                            # ChatContainerDao, ChatMessageDao, ReminderDao, VipContactDao
├── parser/
│   ├── OfflineFastParser.kt            # Tier 1: 0ms pure-Kotlin deterministic regex + java.time parser
│   ├── OpenAiCompatibleClient.kt       # Tier 2: Generic /chat/completions client + Primary->Backup failover
│   ├── ReminderPipeline.kt             # Unified 3-tier ingestion + warm conversational confirmation formatter
│   └── PendingParseWorker.kt           # Tier 3: WorkManager retry queue preserving original created_at
├── engine/
│   ├── AlarmScheduler.kt               # Exact AlarmManager with graceful fallback & nag scheduling
│   ├── AlarmReceiver.kt                # Fires notifications & schedules 15m urgent nag re-pings
│   ├── NotificationHelper.kt           # Channels + Done / Snooze 15m / RemoteInput Reply actions
│   ├── NotificationActionReceiver.kt   # Handles Done, Snooze, and inline notification reply rescheduling
│   ├── BootReceiver.kt                 # Reschedules pending alarms & rollover on reboot / permission change
│   └── MidnightRolloverWorker.kt       # Daily 00:05 guilt-free rollover of missed tasks to 9:00 AM today
├── service/
│   ├── QuickCaptureTileService.kt      # Android Quick Settings Tile (API 34+ PendingIntent compatible)
│   ├── VipNotificationListenerService.kt # Watches external notifications for VIP contacts (ignores self)
│   ├── VipWatchWorker.kt               # Fires "Reply to [Contact]" if VIP notification stays uncleared
│   ├── DailyCheckInScheduler.kt        # Schedules configurable daily check-in ping
│   └── DailyCheckInReceiver.kt         # Fires check-in notification & parses inline RemoteInput replies
└── ui/
    ├── theme/
    │   ├── ExpressiveTheme.kt          # 6 Light/Dark M3 palettes, typography, spring motion, color cross-fade
    │   └── Theme.kt                    # Backwards-compatible theme entry point
    ├── MainActivity.kt                 # Edge-to-edge host, animated per-container theme, Chat <-> Calendar
    ├── MainViewModel.kt                # Container CRUD, clear chat, 3-tier pipeline, AI tests, VIP & settings
    ├── ContainersUi.kt                 # LiveChatHeader, Space Switcher/Create-Edit sheets, ClearChatDialog
    ├── ChatScreen.kt                   # Grouped bubbles, date pills, typing dots, empty state, pill composer
    ├── CalendarScreen.kt               # Custom monthly grid with container-colored dots & space badges
    ├── SettingsSheet.kt                # Appearance/Theme, Primary/Backup AI + presets, VIPs, Permissions
    └── QuickCaptureActivity.kt         # Translucent Quick Tile + Share Sheet dialog with space chip picker
```

---

## Building & Installing (CLI)

### Prerequisites
- **JDK 21** (or JDK 17+)
- **Android SDK** with Platform `android-34` and Build Tools `34.0.0`
- A `local.properties` file in the project root pointing to your Android SDK:
  ```properties
  sdk.dir=/path/to/your/android-sdk
  ```

### Build Debug APK & Run Unit Tests
```bash
# Build debug APK
./gradlew assembleDebug

# Run all 35 local JVM unit tests (parser, rollover, OpenAI failover, VIP/check-in logic, DB defaults)
./gradlew testDebugUnitTest
```

### Install on Your Phone via ADB
Enable **USB Debugging** on your Android device, connect it, and run:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
*(Room `MIGRATION_1_2` preserves existing reminders and chat messages when upgrading over an older build with `-r`.)*

---

## On-Device Permissions & First-Time Setup

Open the **Settings** sheet (top-right `⋮` menu → **Settings**) — every permission shows a live status badge with a one-tap link to Android System Settings:

1. **Notifications (`POST_NOTIFICATIONS`):** Required for reminder alerts, urgent nag loops, and Daily Check-In pings (also requested automatically on Android 13+ first launch).
2. **Alarms & Reminders (`SCHEDULE_EXACT_ALARM`):** Enable on Android 12+ for exact-minute alarms (falls back gracefully to inexact alarms if disabled).
3. **Notification Access (`NotificationListenerService`):** Only needed if you use the **VIP Watchlist** auto-watch feature.
4. **Quick Settings Tile (Optional):** Pull down the Quick Settings shade → tap **Edit** (pencil icon) → drag **Quick Remind** into your active tiles.
5. **Battery Mode (Recommended on OEM ROMs):** On aggressive battery-saving ROMs (Xiaomi/MIUI, Samsung, OnePlus, etc.), set RemindMe to **Unrestricted** battery usage in Android App Info for reliable alarms and VIP notification listening.

---

## Privacy & Security

- **100% Local Data:** All chat messages, reminders, spaces, and VIP contacts live solely in an on-device Room SQLite database (`reminder_app.db`). There is no telemetry, no analytics, and no backend server.
- **No Hardcoded Keys:** API keys are never bundled in the codebase. Your optional Primary/Backup keys are stored strictly in local `SharedPreferences` and sent only to the endpoint URL you configure via `Authorization: Bearer`.
- **VIP Listener Privacy:** Notification titles are matched locally in memory against your VIP watchlist — nothing from external notifications is ever sent over the network.
