# Beacon

**A lightweight, offline-first, friend-like Android personal reminder agent built with Kotlin, Jetpack Compose, and Material 3.**

[![Release](https://img.shields.io/badge/Release-v1.0.0%20Stable-2563EB)](#building--installing-cli)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)](#tech-stack--build-environment)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](#tech-stack--build-environment)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](#material-3-expressive-design--color-themes)
[![Offline First](https://img.shields.io/badge/Offline--First-100%25%20Local%20Alarms-0E9F6E)](#slash-commands--ai-first-routing)
[![Vibe Coded](https://img.shields.io/badge/Built%20With-Vibecoding-FF6B6B)](#why-i-built-this-vibecoded-for-myself)

---

## Why I Built This (Vibecoded for Myself)

> **Full transparency:** This project is **vibecoded**! I built **Beacon** with AI assistance because I genuinely needed a personal assistant/reminder app like this for myself — and nothing on the Play Store quite matched how I actually think and organize tasks.
>
> Most reminder apps either feel like filling out a tax form (title, date picker, time picker, folder, priority, repeat...) or punish you with angry red **OVERDUE** counters when life gets busy. I wanted something that feels like texting a sharp, chill friend: drop `"tmrw 9am check notes"`, `"/alarm 6:30am gym"`, or `"/note pick up espresso beans"` from anywhere on my phone (including right from the home screen), organize spaces like *Main*, *College*, and *Gym* with distinct colors, sync cleanly with my Obsidian vault, get nudged until urgent stuff is actually done, and silently roll missed items forward without guilt.
>
> Because it was vibecoded for personal daily use, it prioritizes speed, zero subscriptions, bring-your-own-API-key (or 100% offline with zero keys), encrypted local storage, and hackability over enterprise boilerplate. Feel free to fork, tweak, or build it for yourself!

---

## Key Features

### 1. Friend-Like Chat Interface & Custom Spaces
- **Custom Spaces (`ChatContainerEntity`):** Organize reminders into dedicated chat spaces (*Main*, *College*, *Gym*, *Home*, etc.), each with its own curated emoji avatar, pending reminder badge, and independent vibrant color theme.
- **Live Chat Header:** Replaces static app bars with a tinted, edge-to-edge header showing the space avatar, animated live status dot, horizontal pill switcher, and live subtitle (*"Thinking..."*, *"X queued offline"*, *"X active reminders · Ready"*, or *"All clear · Ready"*).
- **Human-Like Messaging Feel:**
  - Smart 3-minute same-sender message grouping with tight intra-group spacing, left accent bars on reminder cards, and asymmetric bubble tails.
  - Floating date divider pills (`Today`, `Yesterday`, `Dec 12`) and a scroll-to-latest pill when browsing older messages.
  - Warm, varied conversational bot confirmations (*"Got it — I'll ping you at 6:00 PM to call dad"*, *"Locked in for tomorrow at 9:00 AM"*).
  - **Bot Execution Source Attribution:** Every bot reply displays a subtle bottom-left source tag with a color-coded status dot (`Primary · qwen3.8-27b`, `Backup · openrouter/free`, `Local · Regex`, `Local · Alarm`, `Local · Obsidian`, `Local · DB`, or `Local · Queued`, automatically updated in place when offline queued items finish parsing).
  - Compact inline action chips under each reminder card: **Done**, **Edit**, **Delete**, and **Nag** (Urgent), plus long-press to copy any message.
  - Animated 3-dot bouncing typing indicator while AI is thinking, and a friendly empty-state greeting card with 3 tappable starter chips when a space is empty.
  - Floating pill composer docked above the keyboard with a 1-tap `/` command button, active slash-mode chip, `!` urgent toggle, focused border glow, bouncy spring Send button, and subtle haptic feedback.
- **Reminder-Safe Clear Chat:** Clearing a space lets you choose between:
  1. **Clear Messages Only (Recommended):** Wipes chat bubbles in that space while keeping all active reminders, alarms, and Calendar items intact.
  2. **Clear Chat & Pending Reminders:** Wipes messages *and* cancels/deletes pending reminders belonging to that space.

### 2. Slash Commands & Live `/` Autocomplete
Typing `/` (or tapping the `/` button in the composer) reveals an animated floating command palette right above the pill bar:

| Command | Hint | Behavior |
| :--- | :--- | :--- |
| `/ai <text>` | Ask AI directly | Bypasses Tier-1 regex; sends straight to the AI Agent |
| `/off <text>` | Offline parser only | Bypasses AI; runs Tier-1 offline parser immediately (0 ms) |
| `/alarm <text>` | Set ringing alarm | Fires real Android Clock alarm (`AlarmClock.ACTION_SET_ALARM`) or urgent fallback |
| `/nag <text>` | Urgent 15m nag loop | Schedules with `isUrgentNag = true` (re-pings every 15 min until Done/Snooze) |
| `/plan <goal>` | Break down a big task | Forces `propose_plan` mode to propose 3–5 selectable micro-tasks |
| `/note <text>` | Save to Obsidian | Appends `- [YYYY-MM-DD HH:mm] <text>` directly to `Inbox.md` (0 ms, offline) |
| `/list` | Show upcoming tasks | Posts an inline card of upcoming `PENDING` reminders (0 ms, offline) |

### 3. Action-Based Personal AI Agent (Primary + Backup Failover)
- **AI-First When Online:** Plain messages automatically route to the AI Agent first whenever internet and an API provider are configured (so natural sentences like *"dinner tomorrow morning"* ask a friendly clarification instead of getting misparsed by regex). Offline or unconfigured users hit Tier-1 offline parsing (0 ms) and `WorkManager` background retries.
- **Lean 8K-TPM Context:** Every agent call includes current date/time + 7-day calendar lookup, the last 6 chat turns in the current space, up to 20 upcoming reminders, and up to 3,000 chars from user-selected Obsidian context `.md` files.
- **7 Structured Actions:** `create_reminder`, `propose_plan` (interactive checklist + **Add Selected**), `set_alarm`, `edit_reminder`, `delete_reminder`, `save_note`, and `chat` / `ask_clarification`.
- **Automatic Failover:** Tries Primary endpoint first (12s connect / 20s read timeout, automatic HTTP 400 retry without optional fields) and fails over immediately to your optional Backup endpoint before queueing retryable errors in `WorkManager` with exact `created_at` preserved.

### 4. Native Material You Home Screen Widgets
Built with lightweight native `AppWidgetProvider`, `RemoteViews`, and `RemoteViewsService` (zero extra dependencies, adapting automatically to Android 12+ Material You wallpaper colors and Light/Dark mode):
- **Beacon Quick Capture (`4×1`, horizontally resizable):** Tap the pill (`"Ask Beacon..."`) to open the translucent Quick Capture overlay immediately, or tap the circular **Alarm** (`/alarm `) and **Note** (`/note `) shortcuts to open pre-filled with the cursor ready to type.
- **Beacon Upcoming (`4×2`, horizontally & vertically resizable):** Displays live pending count (`"3 upcoming"` / `"All clear"`), a `+` quick-capture button, and a scrollable list of upcoming reminders with Space-colored accent dots. Tap any row to jump straight into its Space, or tap **✓** to complete the reminder, cancel its alarm/notification, and sync Obsidian without even opening the app.
- **Instant Live Refresh:** Both widgets refresh automatically whenever reminders or Spaces change from Chat, Quick Capture, Calendar, notifications, WorkManager retries, midnight rollover, or reboot.

### 5. Real System Clock Alarms (`AlarmClock.ACTION_SET_ALARM`)
- `/alarm 6:30am wake up` or natural requests like *"wake me up at 6:30"* fire Android's built-in Clock alarm (`EXTRA_SKIP_UI = true`, optional recurring `EXTRA_DAYS`) and display a clock confirmation card in chat.
- If no Clock app is available or the requested date is >24 hours away, Beacon gracefully falls back to scheduling an urgent `AlarmManager` nag reminder and lets you know in chat.

### 6. Obsidian Vault Bridge (Conflict-Free for FIT Git Sync)
Connect any local Obsidian vault folder in **Settings** via Android's Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`):
- **`/note` → `Inbox.md`:** Appends timestamped bullets offline (searches existing documents by exact `DISPLAY_NAME` so Android never creates duplicate `Inbox (1).md` files).
- **Auto-Mirrored `Bot-Reminders.md`:** Automatically regenerates a clean single-writer Markdown checklist (`"wt"` truncation) whenever reminders are created, edited, completed, rolled over, or deleted — safe alongside Obsidian FIT Git sync.
- **Read-Only AI Context (Optional, max 2 files):** Toggle up to 2 vault `.md` files (e.g., `Timetable.md`, `Goals.md`) to give Beacon personal context (strictly capped at 3,000 chars and wrapped in prompt-injection boundaries).

### 7. Material 3 Expressive Design & Color Themes
- **6 Vibrant Light & Dark Palettes** with rich `surfaceContainer` tonal layering (no flat pure-black/grey dark mode):
  - `Dynamic` (Android 12+ wallpaper colors, Cobalt fallback) · `Cobalt` · `Coral` · `Mint` · `Violet` · `Amber`
- **Per-Space Animated Theme Override:** Switching spaces smoothly cross-fades the entire chat color scheme (`animateColorAsState`).
- **Craft Details:** Semantic color tokens, tabular numerals (`tnum`) for crisp aligned times, `enableEdgeToEdge()` transparent system bars, spring physics across bubbles/pills/sheets, and directional transitions between Chat, Calendar, and months.

### 8. Forgiving Local Scheduling & Zero-Friction Capture
- **Exact Alarms & Reboot Persistence:** `AlarmManager.setExactAndAllowWhileIdle` (with graceful inexact fallback) + `BOOT_COMPLETED` recovery.
- **Direct Notification Controls:** **Done**, **Snooze 15m**, and inline **Reply** (`RemoteInput` to reschedule straight from the notification shade).
- **Escalating Urgent Nag Loop:** Urgent reminders re-ping every 15 minutes until explicitly marked **Done** or **Snoozed**.
- **Guilt-Free Midnight Auto-Rollover:** Daily `00:05` `WorkManager` job silently rolls previous-day pending items to today at `9:00 AM` with a calm *"Moved to today"* badge — never angry red "OVERDUE" badges.
- **Zero-Friction Capture:**
  - **Quick Settings Tile (`Quick Beacon`):** Translucent overlay dialog with space selector chips + auto-focused input.
  - **Android Share Sheet (`ACTION_SEND`):** Share text/links straight into Beacon.
  - **Auto-Watch VIPs (`NotificationListenerService`):** Alerts `"Reply to [Contact]"` if a VIP's notification goes unanswered past your timer (strictly ignores Beacon's own package).
  - **Daily Check-In Ping:** Configurable evening ping (*"Anything to remember for tomorrow?"*) with inline `RemoteInput` reply.
- **Container-Aware Monthly Calendar:** Lightweight custom 7-column Compose grid with a live summary strip, up to 3 container-themed colored dots per day, and space badges on each reminder row.

---

## Offline Shorthand Cheat Sheet (Tier 1 — 0ms, No Internet Needed)

| Input Example | Parsed Title | Scheduled For | Urgent Nag? |
| :--- | :--- | :--- | :---: |
| `/off in 20m stretch` | `stretch` | Now + 20 min | No |
| `check oven 15m` | `check oven` | Now + 15 min | No |
| `2h take meds` | `take meds` | Now + 2 hours | No |
| `in 3d cancel free trial` | `cancel free trial` | Now + 3 days | No |
| `in 1w follow up` | `follow up` | Now + 1 week | No |
| `call dad 6pm` | `call dad` | Today 6:00 PM *(or tomorrow if past)* | No |
| `submit form at 18:30` | `submit form` | Today 6:30 PM *(or tomorrow if past)* | No |
| `tmrw 9am check notes` | `check notes` | Tomorrow 9:00 AM | No |
| `tonight pack gym bag` | `pack gym bag` | Today 9:00 PM | No |
| `next mon 10:30am dentist` | `dentist` | Next Monday 10:30 AM | No |
| `! pay rent 5pm` / `/nag pay rent 5pm` | `pay rent` | Today 5:00 PM | **Yes (15m nag)** |

---

## AI Provider Presets & Failover Configuration

AI is **100% optional** — Beacon works offline out of the box with Tier 1 & `/off`. To enable the AI Agent and `/plan`, open **Settings** and configure a **Primary AI Provider** (plus an optional **Backup AI Provider**):

| Preset | Base URL | Default Model | `reasoning_effort` |
| :--- | :--- | :--- | :--- |
| **Groq** *(Default)* | `https://api.groq.com/openai/v1` | `qwen/qwen3.8-27b` | `"none"` |
| **OpenRouter Free** | `https://openrouter.ai/api/v1` | `openrouter/free` | *(omitted)* |
| **Gemini** | `https://generativelanguage.googleapis.com/v1beta/openai` | `gemini-3.8-flash` | `"low"` |
| **Any OpenAI-Compatible** | Your custom `.../v1` URL | Your model ID | Auto (`none` for `qwen/*`, `low` for `openai/gpt-oss*` / `gemini-*`, omitted otherwise) |

Both Primary and Backup sections include **Test Primary** / **Test Backup** buttons displaying live latency (`Connected (342 ms)`) or exact HTTP errors (`HTTP 401: Invalid API Key`).

---

## Tech Stack & Build Environment

- **Language & UI:** Kotlin `2.0.21`, Jetpack Compose (`compose-bom:2024.06.00`), Material 3 (`1.2.1`)
- **Persistence:** Room `2.6.1` with KSP `2.0.21-1.0.27` (Schema **v3** with safe `MIGRATION_1_2` and `MIGRATION_2_3`) + local `SharedPreferences`
- **Widgets & Background:** Native `AppWidgetProvider` / `RemoteViewsService`, `AlarmManager`, `AlarmClock`, `BroadcastReceiver`, `WorkManager 2.9.1`, Kotlin Coroutines `1.8.1`
- **Networking & Storage:** Built-in `java.net.HttpURLConnection`, `org.json`, Android Keystore AES-256-GCM, and Android SAF (`DocumentsContract`)
- **Android SDK:** `minSdk = 26` (Android 8.0+), `compileSdk = 34`, `targetSdk = 34`, `buildToolsVersion = "34.0.0"`
- **Build Toolchain:** OpenJDK 21, Gradle `8.7` (`-Xmx2048m`, `org.gradle.workers.max=2`), AGP `8.5.2`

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

# Run all 55 local JVM unit tests across 10 suites
./gradlew testDebugUnitTest
```

### Install on Your Phone via ADB
Enable **USB Debugging** on your Android device, connect it, and run:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
*(Or download the APK directly from the [GitHub Releases](../../releases) page. Beacon preserves `applicationId = "com.reminderapp"`, Room `reminder_app.db`, and `reminder_app_prefs` across upgrades so `adb install -r` never loses reminders, spaces, API keys, or vault permissions.)*

---

## On-Device Permissions & Setup

Open **Settings** (top-right `⋮` menu → **Settings**) — every permission shows a live status badge with a one-tap link to Android System Settings:

1. **Notifications (`POST_NOTIFICATIONS`):** Required for reminder alerts, urgent nag loops, and Daily Check-In pings.
2. **Alarms & Reminders (`SCHEDULE_EXACT_ALARM`):** Enable on Android 12+ for exact-minute alarms (falls back gracefully to inexact alarms if disabled).
3. **Notification Access (`NotificationListenerService`):** Only needed if you use the **VIP Watchlist** auto-watch feature.
4. **Obsidian Vault (Optional):** Tap **Select Obsidian Vault Folder** in Settings to enable `/note` → `Inbox.md`, auto-mirrored `Bot-Reminders.md`, and optional AI context files.
5. **Home Screen Widgets (Optional):** Long-press your Android home screen → **Widgets** → **Beacon** → add **Beacon Quick Capture** (`4×1`) and/or **Beacon Upcoming** (`4×2`).
6. **Quick Settings Tile (Optional):** Pull down the Quick Settings shade → tap **Edit** (pencil icon) → drag **Quick Beacon** into your active tiles.
7. **Battery Mode (Recommended on OEM ROMs):** On aggressive battery-saving ROMs (Xiaomi/MIUI, Samsung, OnePlus), set Beacon to **Unrestricted** battery usage in Android App Info.

---

## Privacy & Security

- **100% Local Data:** All chat messages, reminders, spaces, and VIP contacts live solely in an on-device Room SQLite database (`reminder_app.db`). No telemetry, no analytics, no backend server.
- **Hardware-Backed API Key Encryption:** Zero hardcoded keys. Your optional Primary and Backup API keys are encrypted at rest with **Android Keystore AES-256-GCM** (`KeystoreSecretBox`), and `android:allowBackup="false"` prevents cloud/ADB extraction.
- **Network & Input Hardening:** Remote AI endpoints enforce HTTPS via `network_security_config.xml` and URL validation (HTTP permitted only for local loopback/RFC1918 LAN servers); HTTP reads are capped at 512 KB, vault reads at 64 KB, shared text at 2,000 chars, and error diagnostics scrub Bearer/API tokens automatically.
- **Lock-Screen & Vault Safety:** Reminder notifications use `VISIBILITY_PRIVATE` with clean lock-screen redaction; vault access is strictly scoped via Android SAF to your chosen folder, vault AI context is isolated in prompt-injection boundaries, and VIP notification titles are matched strictly locally in memory.
