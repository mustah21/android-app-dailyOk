# DailyOK

An Android app that checks, once or twice a day, whether an older person is going about normal life, and alerts their family if there is no sign of it. It also reminds the person to take their medicines and has a one-tap "I need help" button.

> **Course-project prototype.**
> Once a contact has been entered, the app sends real SMS messages to it: a help message ("I need help! Please come now.") and, for a false alarm, an "All OK, sorry for the alarm" follow-up. See [Known limitations](#12-known-limitations-and-code-level-gaps) for what is still open.

- Package / application id: `com.example.dailyok`
- Single Gradle module: `:app` (root project name `DailyOk`)
- Language and UI: Kotlin 2.4.0, Jetpack Compose (Material 3)
- `minSdk` 24, `targetSdk` / `compileSdk` 37
- No backend. All data stays on the phone.

---

## Contents

1. [What the app does](#1-what-the-app-does)
2. [Tech stack and versions](#2-tech-stack-and-versions)
3. [Getting started](#3-getting-started)
4. [Architecture](#4-architecture)
5. [Project layout](#5-project-layout)
6. [Core behaviour in detail](#6-core-behaviour-in-detail)
7. [Data and persistence](#7-data-and-persistence)
8. [UI layer](#8-ui-layer)
9. [Android components, permissions and IDs](#9-android-components-permissions-and-ids)
10. [Demo mode](#10-demo-mode)
11. [Testing](#11-testing)
12. [Known limitations and code-level gaps](#12-known-limitations-and-code-level-gaps)
13. [Project links](#13-project-links)

---

## 1. What the app does

| Feature | How it works | Real SMS? |
| --- | --- | --- |
| **Morning check** | If there has been no sign of activity since waking by the morning check time, show the "Are you OK?" prompt. | n/a |
| **Daytime inactivity check** | If the phone shows no activity for the inactivity period (2–6 h, default 4 h) while the person is awake, show the prompt. | n/a |
| **Prompt → Alarm → Help sent** | Unanswered prompt becomes a loud alarm with a countdown, then the "help sent" step. | **Yes** |
| **I need help** | One tap sends an SMS to the saved contacts with a Google Maps link to the last known location. | **Yes** |
| **Cancel / "All OK"** | For a false alarm, sends an "All OK, sorry for the alarm. Everything is fine." SMS. | **Yes** |
| **Medication reminders** | Daily dose times, exact-alarm notification with an "I took it" action, taken/missed history. | n/a |
| **Pause for holidays** | A switch on the home screen turns all checks off. | n/a |
| **My day** | Wake and bed times set by the person. No checks while they sleep. | n/a |
| **Night mode** | Dark-grey theme, saved in DataStore. | n/a |
| **Activity log** | Shows the latest 5 recorded activity events in Settings. | n/a |
| **Demo mode** | Short timings and shortcut buttons for presentations. **On by default.** | n/a |

"Activity" (a sign of normal life) is any of:

- phone unlocked (`ACTION_USER_PRESENT`)
- charger unplugged (`ACTION_POWER_DISCONNECTED`)
- phone picked up (accelerometer-based `PickupDetector`)
- "I'm OK" pressed on the prompt/alarm screens or on the home screen
- a screen-on / keyguard-hidden event found in Android's usage log (only if *Usage access* is granted)

---

## 2. Tech stack and versions

Taken from `gradle/libs.versions.toml`, `app/build.gradle.kts` and the Gradle wrapper files.

| Area | Choice |
| --- | --- |
| Android Gradle Plugin | 9.4.1 |
| Gradle wrapper | 9.6.0 |
| Gradle daemon JVM | toolchain 25 (`gradle/gradle-daemon-jvm.properties`, resolved via the Foojay toolchain resolver) |
| Kotlin | 2.4.0 (Compose compiler plugin `org.jetbrains.kotlin.plugin.compose`) |
| KSP | 2.3.12 |
| Java language level | 11, with core library desugaring (`desugar_jdk_libs` 2.1.5) so `java.time` works on API 24+ |
| Compose BOM | 2026.02.01 |
| Material 3 | 1.4.0 (also pulled in through the BOM) |
| Material icons | `material-icons-core` |
| Navigation | `navigation-compose` 2.10.2 |
| Lifecycle | `lifecycle-runtime-ktx` 2.11.0, `lifecycle-viewmodel-compose` 2.11.0, `lifecycle-runtime-compose` 2.11.0 |
| Activity | `activity-compose` 1.13.0 |
| Core | `core-ktx` 1.19.1 |
| Persistence | Room 2.8.4 (KSP), DataStore Preferences 1.3.0, SharedPreferences |
| Background work | WorkManager 2.9.1 (`work-runtime-ktx`) |
| Unit tests | JUnit 4.13.2 |
| Instrumented tests | AndroidX JUnit 1.3.0, Espresso 3.7.0, Compose UI test (`ui-test-junit4`) |
| Declared but unused | Google Places SDK 6.0.2 (`libs.places`): no source file imports it |

Other build settings: configuration cache is on, the Gradle daemon heap is `-Xmx2048m`, and the `release` build type has optimization (R8) **disabled**. Dependency repositories are restricted to Google and Maven Central (`FAIL_ON_PROJECT_REPOS`).

---

## 3. Getting started

### Prerequisites

- Android Studio recent enough to support AGP 9.4.1.
- Android SDK Platform 37.
- A JDK that Gradle can use. The daemon toolchain is set to 25 and the Foojay resolver can download it on first run.
- A device or emulator on API 24 or higher. For the full experience use API 28+ (usage-log events need Android 9) and a device that can send SMS.

### Build and run

```bash
# Debug APK
./gradlew assembleDebug

# Install on a connected device/emulator
./gradlew installDebug
```

On Windows use `gradlew.bat`. Or just open the project in Android Studio and press Run.

### Run the tests

```bash
# JVM unit tests (domain logic)
./gradlew testDebugUnitTest

# Instrumented tests (needs a device/emulator; only a placeholder test exists)
./gradlew connectedDebugAndroidTest
```

> These commands are standard AGP tasks listed for convenience. The project was not built or run while writing this document.

### First launch on a device

1. **Onboarding** asks for name, email and date of birth (stored locally, never sent anywhere).
2. The app asks for notifications (Android 13+), SMS, and fine/coarse location in a single multi-permission request.
3. Enable **Usage access** by hand in the system settings (*Usage access*; the exact path varies by device). It cannot be granted with a dialog, and the home screen currently has no button for it (see §12).
4. Optional but recommended on Android 12+/14: allow *Alarms & reminders* for the app, otherwise check alarms use the inexact fallback and may fire a few minutes late.
5. Add contacts in the **Contacts** card in Settings. Onboarding does not collect them.

---

## 4. Architecture

The code is split into four layers under `app/src/main/java/com/example/dailyok/`.

| Layer | Package | Responsibility |
| --- | --- | --- |
| **Domain** | `domain/` | Pure Kotlin rules and contracts. No Android imports in the rule objects (`CheckEngine`, `DailyRoutine`, `MedicationSchedule`, `HelpChain`, `LocationText`, `PickupDetector`), so they are unit-testable with scripted days. |
| **Data** | `data/` | Storage: SharedPreferences (`CheckStore`, `DemoSettings`), DataStore (`UserManager`, `DataStoreActivityRepository`), Room (`MedicationDatabase`, `AppDatabase`). |
| **Platform** | `platform/` | Android integrations: `AlarmManager`, notifications, foreground service, broadcast receivers, WorkManager, `SmsManager`, `LocationManager`, `UsageStatsManager`, `SensorManager`. |
| **UI** | `ui/` | Compose screens, ViewModels, navigation and theme. |

### Wiring

There is no DI framework. Dependencies are wired in three ways:

- `DailyOkApp` (the `Application` subclass) holds lazily created singletons: `userManager`, `profileRepository`, `settings`, and `container`.
- `AppContainer` builds the usage-log pipeline once: `UsageActivitySource` → `DataStoreActivityRepository` → `SyncLastActivity`.
- Kotlin `object`s act as singletons for platform logic: `CheckScheduler`, `CheckNotifier`, `ActivityTracker`, `MedicationStore`, `MedicationReminders`, `DemoSettings`, `HelpRequester`, `SmsAlertSender`, `LastKnownLocation`.
- ViewModels are created through hand-written `ViewModelProvider.Factory` companions.

### How the pieces talk

```mermaid
flowchart TD
    subgraph Signals
        U[Unlock / charger unplugged<br/>runtime receiver]
        P[Pickup detector<br/>accelerometer in CheckService]
        W[WorkManager 12 h<br/>usage-log sync]
        OK["I'm OK button"]
    end

    U --> AT[ActivityTracker.record]
    P --> AT
    OK --> AT
    W --> SLA[SyncLastActivity]

    AT --> CS[(CheckStore<br/>SharedPreferences)]
    AT --> RDB[(Room activity_events)]
    AT --> RS[CheckScheduler.reschedule]
    SLA --> DS[(DataStore 'activity')]

    RS --> CE[CheckEngine.nextCheckTime]
    CE --> AM[AlarmManager]
    AM --> CAR[CheckAlarmReceiver]
    CAR --> RC[CheckScheduler.runCheck]
    RC --> EV[CheckEngine.evaluate]
    EV -->|Prompt| FLOW[Prompt flow + notification]
    FLOW --> UI[CheckInHost in MainActivity]
```

---

## 5. Project layout

```
android-app-dailyOk/
├── build.gradle.kts                 # plugins declared, applied in :app
├── settings.gradle.kts              # repositories, rootProject.name = "DailyOk", include(":app")
├── gradle/
│   ├── libs.versions.toml           # version catalog
│   ├── gradle-daemon-jvm.properties # daemon toolchain 25
│   └── wrapper/                     # Gradle 9.6.0
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/                 # strings, theme, icons, backup rules
        │   └── java/com/example/dailyok/
        │       ├── DailyOkApp.kt            # Application, startup wiring
        │       ├── AppContainer.kt          # usage-log pipeline wiring
        │       ├── MainActivity.kt          # permissions, CheckInHost, nav graph
        │       ├── domain/
        │       │   ├── CheckEngine.kt       # CheckConfig, CheckDecision, evaluate(), nextCheckTime()
        │       │   ├── DailyRoutine.kt      # wake/bed validation, morning check = wake + 3 h
        │       │   ├── help/HelpChain.kt    # chain of responsibility for contacts → 112
        │       │   ├── location/LocationText.kt
        │       │   ├── meds/Medication.kt   # models + MedicationSchedule rules
        │       │   ├── service/PickupDetector.kt
        │       │   ├── useCase/             # SyncLastActivity, MonitorPickups
        │       │   ├── interfaces/          # ActivitySource, ActivityRepository, AccelerometerSource
        │       │   └── model/AccelerometerReading.kt
        │       ├── data/
        │       │   ├── CheckStore.kt        # SharedPreferences "app_prefs"
        │       │   ├── UserSettingsStore.kt # UserManager (DataStore "user_prefs"); typealias UserSettingsStore
        │       │   ├── MedicationStore.kt   # facade over Room medication.db
        │       │   ├── DemoSettings.kt      # SharedPreferences "demo_prefs"
        │       │   ├── room/                # MedicationDatabase, entities, DAO
        │       │   ├── db/ + dao/           # AppDatabase (activity_events)
        │       │   └── repository/DataStoreActivityRepository.kt
        │       ├── platform/
        │       │   ├── check/               # CheckScheduler, CheckAlarmReceiver, CheckNotifier,
        │       │   │                        # CheckService, ActivityTracker, BootReceiver
        │       │   ├── meds/                # MedicationReminders, MedicationReminderReceiver
        │       │   ├── sms/SmsAlertSender.kt
        │       │   ├── help/HelpRequester.kt
        │       │   ├── location/LastKnownLocation.kt
        │       │   ├── usage/UsageActivitySource.kt
        │       │   ├── sensors/AndroidAccelerometerSource.kt
        │       │   └── worker/              # ActivitySyncWorker, ActivityScheduler, AppWorkerFactory
        │       └── ui/
        │           ├── navigation/          # NavGraph, BottomNavBar
        │           ├── checkin/             # CheckInHost (CheckInDemo.kt), AlarmEffects
        │           ├── common/              # DailyOkButton, HelpButton, StatusCard, WarningBanner
        │           ├── theme/               # Color, Type, Dimens, Theme
        │           └── screens/             # home, help, meds, settings, welcome, CheckInScreens.kt
        ├── test/java/com/example/dailyok/   # JVM unit tests
        └── androidTest/java/com/example/dailyok/
```

---

## 6. Core behaviour in detail

### 6.1 App startup

`DailyOkApp.onCreate()` does the following, in order:

1. `ActivityTracker.registerSystemSignals(this)`: registers a runtime receiver for `ACTION_USER_PRESENT` and `ACTION_POWER_DISCONNECTED` (not exported).
2. `CheckScheduler.reschedule(this)`: sets the next check alarm.
3. `CheckService.start(this)`: starts the foreground service.
4. `ActivityScheduler.schedule(this)`: enqueues the 12-hour usage-log sync.
5. `MedicationStore.onChanged = MedicationReminders::schedule`, then `MedicationReminders.schedule(this)`.

`DailyOkApp` implements `Configuration.Provider`, and the manifest removes the default `WorkManagerInitializer`, so WorkManager is configured with `AppWorkerFactory` (it injects `SyncLastActivity` into the worker).

`BootReceiver` redoes the scheduling parts (check alarm, foreground service, medication alarm) on `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`.

### 6.2 Recording activity

`ActivityTracker.record(context, source)` is the single entry point for "a sign of life":

1. Inserts an `ActivityEventEntity(timestamp, type)` into Room (`dailyok.db`) and trims the table to the newest **10** rows.
2. `CheckStore.recordActivity()` (only moves forward in time).
3. `CheckStore.clearCheckInFlow()`: any running prompt/alarm/help flow is reset.
4. `CheckScheduler.cancel()` (the main check alarm and both timeout alarms) and `CheckNotifier.cancelPrompt()`.
5. `CheckScheduler.reschedule()`.

Callers: the unlock/charger receiver (`"phone unlocked"`, `"charger unplugged"`), `CheckService` (`"phone picked up"`), and `MainActivity` (`"I'm OK pressed"`, from the prompt/alarm screens).

The home screen's round **I'm OK** button is separate: `HomeViewModel.onOkClicked()` stores `last_click_time` in `app_prefs`. `CheckStore.lastActivity()` returns the later of `check_last_activity_ms` and `last_click_time`, so this button counts as activity too. It does not clear a running flow. The button can be pressed once per 24 hours and not while paused (`HomeUiState.canPressOk`).

### 6.3 The check engine (`domain/CheckEngine.kt`)

`CheckEngine` is a pure function of time and recent events.

**`CheckConfig` defaults**

| Field | Default | Notes |
| --- | --- | --- |
| `wakeTime` | 07:00 | Start of the waking day |
| `morningCheckTime` | 10:00 | Must fall between wake and bed |
| `bedTime` | 22:00 | End of the waking day |
| `inactivityHours` | 4 | Allowed 2–6 |
| `paused` | false | No checks at all |
| `demoInactivitySeconds` | null | If set, 10–3600 s replaces the hours |

The constructor rejects configs with fewer than 2 h awake or fewer than 4 h asleep, a morning check outside the waking day, hours outside 2–6, and demo seconds outside 10–3600.

**`evaluate(now, lastActivity, lastPrompt, config)` returns `AllWell` or `Prompt(reason)`**

1. Paused → `AllWell`.
2. Already prompted and no newer activity (`lastPrompt` later than `lastActivity`) → `AllWell`. Only one prompt per quiet period.
3. Outside the waking day (before wake or at/after bed) → `AllWell` (skipped in demo mode).
4. No activity since waking (`lastActivity` null or before today's wake time) → `Prompt(MORNING_NO_ACTIVITY)` once `now >= morningCheckTime`, otherwise `AllWell`.
5. Otherwise the deadline is `lastActivity + inactivity`. If `now >= deadline` **and** the deadline falls before bedtime → `Prompt(DAYTIME_INACTIVITY)`.

Activity at night (for example 03:00) does not count as "this morning", and a quiet period that runs into bedtime never prompts.

**`nextCheckTime(...)` says when to look again**

| Situation | Next check |
| --- | --- |
| Paused, or waiting for an answer after a prompt | The earlier of "in 1 hour" and the next morning check |
| Outside the waking day | The next morning check |
| Not active since waking | The morning check time, or "now" if it is already overdue |
| Active, deadline falls at or after bedtime | The next morning check |
| Active, deadline already passed | Now |
| Active otherwise | The deadline |

`CheckScheduler.reschedule()` turns that into an `AlarmManager` alarm, at least one second in the future. It uses `setExactAndAllowWhileIdle` when exact alarms are allowed (always below Android 12, otherwise `canScheduleExactAlarms()`), and `setAndAllowWhileIdle` otherwise.

### 6.4 Daily routine (`domain/DailyRoutine.kt`)

Settings → **My day** lets the person enter wake and bed times. `DailyRoutine.apply()` validates them and sets `morningCheckTime = wakeTime + 3 h`.

Rejected: wake equals bed, less than 4 h of sleep, less than 4 h awake, or a morning check that would not fall between wake and bed. Sleep across midnight (for example bed 01:00, wake 07:00) is accepted. Other config fields are kept.

### 6.5 Check-in flow: Prompt → Alarm → Help sent

The flow step is stored in `CheckStore` (`checkin_flow_step`: `NONE`, `PROMPT`, `ALARM`, `HELP_SENT`) together with start timestamps.

```mermaid
stateDiagram-v2
    [*] --> NONE
    NONE --> PROMPT: CheckScheduler.runCheck decides Prompt
    PROMPT --> ALARM: prompt timeout alarm fires
    ALARM --> HELP_SENT: alarm timeout fires
    PROMPT --> NONE: I am OK or any activity
    ALARM --> NONE: I am OK or any activity
    HELP_SENT --> NONE: Cancel or any activity
```

What each transition does in `CheckScheduler`:

| Step | Actions |
| --- | --- |
| `runCheck` → Prompt | `startPromptFlow()` (also records `lastPrompt`), `requestPrompt()` (a `StateFlow` the UI collects), `CheckNotifier.showPrompt()` (high-priority, full-screen-intent notification "Are you OK?"), then a prompt-timeout alarm. |
| `onPromptTimeout` | `startAlarmFlow()`, `requestPrompt()`, `CheckNotifier.showAlarm()`, then an alarm-timeout alarm. |
| `onAlarmTimeout` | `startHelpSentFlow()`, `HelpRequester.requestHelp()`, `requestPrompt()`, `CheckNotifier.showHelpSent()`. |

`runCheck` first calls `syncPhoneActivity()`, which (if Usage access is granted) records the newest usage-log screen event since the last known activity into `CheckStore`, then evaluates the engine, then reschedules.

`CheckAlarmReceiver` dispatches on the intent action (`PROMPT_TIMEOUT`, `ALARM_TIMEOUT`, or the plain check alarm) and then makes sure `CheckService` is running.

**UI side** (`ui/checkin/CheckInDemo.kt`, `CheckInHost`): wraps the normal app content. It polls the stored step every 1–2 seconds and works out the visible step from elapsed real time, so the screen is correct even after the app was in the background. The three screens (`ui/screens/CheckInScreens.kt`):

- **Prompt**: greeting by time of day, one very large green *I'm OK* button, Back is disabled.
- **Alarm**: amber background, countdown to when the contact is messaged, large *I'm OK*, plus `AlarmEffects`: keeps the screen on at full brightness, repeating vibration (0.8 s on / 0.4 s off), and a repeating alarm tone every 2 s on the alarm stream.
- **Help sent**: "Help is on the way", names of contacts, a *Cancel* button.

`MainActivity` shows the prompt over the lock screen when opened from the notification (`EXTRA_START_CHECKIN`, `setShowWhenLocked`, `setTurnScreenOn`).

**Timings**

| Mode | Prompt waits | Alarm counts down |
| --- | --- | --- |
| Demo mode on (default) | 15 s (slider 5–120 s) | 30 s (slider 10–300 s) |
| Demo mode off ("real") | 10 min | 15 min |

See §12 about the background alarms not honouring the "real" values.

### 6.6 Manual help request

`Home → I NEED HELP → Help screen → "Send help alert"` calls `HelpViewModel.requestHelp()`:

1. Reads contacts from `UserManager.contactsFlow` (DataStore).
2. `LastKnownLocation.forSms()` builds the location text.
3. `SmsAlertSender.sendHelpRequest()` sends the SMS to **all** contacts.
4. The screen switches to "Help is on the way" with **Cancel – All OK**, which calls `sendCancellation()` to all contacts.

### 6.7 SMS and location

`SmsAlertSender` (uses `SmsManager`, requires `SEND_SMS`; messages longer than one part are sent multipart):

| Method | Body | Sent to |
| --- | --- | --- |
| `sendHelpRequest` | `DailyOK: I need help! Please come now.` + optional `Last known location: <link> (<age>)` on a new line | all contacts |
| `sendCancellation` | `DailyOK: All OK — sorry for the alarm. Everything is fine.` | all contacts |
| `sendNoAnswerAlert` | `⚠️ DailyOK alert: no response since H:mm.` + optional location + `Please check on them.` | contacts in list order |

`LastKnownLocation` uses Android's `LocationManager` (no Google Play services):

1. Needs fine or coarse location permission, otherwise the SMS is sent without a location.
2. Tries a fresh fix for up to **5 s** (`getCurrentLocation`, Android 11+). Provider order is fused (Android 12+), network, then GPS (only with fine permission).
3. Falls back to the newest `getLastKnownLocation` across enabled providers.

`LocationText` formats the result: `https://maps.google.com/?q=<lat>,<lon>` with 6 decimals, followed by an age such as `just now`, `5 min ago`, `2 h ago`, `3 days ago`.

### 6.8 Usage-log sync

Separate from the check alarms, a 12-hour WorkManager job keeps a "last phone activity" value:

- `ActivityScheduler`: unique periodic work `activity_sync`, every 12 h, `ExistingPeriodicWorkPolicy.KEEP`.
- `ActivitySyncWorker` runs `SyncLastActivity`: if `UsageActivitySource.hasPermission()`, query the last **24 h** and save the newest event only if it is newer than the stored one. `IOException` retries up to 3 attempts; other failures end the work as failed.
- `UsageActivitySource` reads `UsageStatsManager.queryEvents` and counts `SCREEN_INTERACTIVE` and `KEYGUARD_HIDDEN`. Permission is checked through `AppOpsManager` (`unsafeCheckOpNoThrow` on Android 10+).
- Result is stored in DataStore `activity` under `last_activity`.
- `HomeViewModel.refresh()` runs the same sync each time the home screen resumes.

Note that `CheckScheduler.runCheck()` has its own `syncPhoneActivity()` that feeds usage-log events straight into `CheckStore`, so usage-log activity does influence the checks (the older README says it does not).

### 6.9 Pickup detection

`CheckService` runs `MonitorPickups`, which starts `AndroidAccelerometerSource` (`SENSOR_DELAY_GAME`, a `MutableSharedFlow` with 64-slot buffer that drops the oldest) and feeds each reading to `PickupDetector`.

`PickupDetector` algorithm:

- Low-pass filters gravity (`ALPHA = 0.8`) and derives linear acceleration.
- The phone is "still" when linear acceleration stays under **0.4 m/s²** for **1000 ms**; it then becomes *armed* and the resting orientation is stored.
- Movement is linear acceleration above **1.2 m/s²**; a gap longer than **250 ms** ends a movement.
- A pickup fires when armed, the movement lasted at least **300 ms**, and the gravity vector turned at least **20°** from the resting orientation. It then disarms until the phone is still again.

If the device has no accelerometer, `MonitorPickups.start()` returns false and the service logs a warning.

### 6.10 Foreground service

`CheckService` keeps the process alive so the runtime receivers and the accelerometer work continuously. It posts a low-priority ongoing notification "DailyOK protection active", uses `foregroundServiceType="specialUse"` (subtype "Daily safety check monitoring"), returns `START_STICKY`, and wraps `startForeground` in a try/catch so a refused start (for example Android 12+ background restrictions) stops the service instead of crashing.

### 6.11 Medication reminders

Domain (`domain/meds/Medication.kt`):

- `Medication(id, name, dose, times)`: name required, at least one time.
- A `Dose` is `UPCOMING` before its time, `DUE` from its time, `MISSED` once `MISSED_AFTER` = **3 h** has passed, and `TAKEN` if a `TakenRecord(medicationId, date, scheduledTime)` exists.
- `MedicationSchedule` offers `dosesOn`, `upcoming` (home preview: due doses first, then upcoming, continuing into tomorrow, default limit 3), `history` (last N days, newest first), `nextReminder` and `dueAt`.

Platform (`platform/meds/MedicationReminders.kt`):

- One exact alarm is always set for the next `UPCOMING` dose (today or tomorrow). If there are no medicines the alarm is cancelled.
- When it fires, a high-priority notification "Time for your medicine" lists the doses due at that time, with an **I took it** action that marks them all taken.
- The alarm is re-set after every change (`MedicationStore.onChanged`), on app start, on boot, and after each reminder or action.
- If nothing is due any more, a still-visible reminder is cancelled.

UI: the **Medicines** tab shows today's doses (with undo), "My medicines" (add/edit/delete via a dialog with a time picker), and the last 7 days of history. The home screen shows a 3-dose preview.

---

## 7. Data and persistence

| Store | Name | Holds |
| --- | --- | --- |
| SharedPreferences | `app_prefs` (`CheckStore`, `HomePreferences`) | `check_last_activity_ms`, `last_click_time` (home I'm OK), `check_last_prompt_ms`, `check_wake_minute`, `check_morning_minute`, `check_bed_minute`, `check_inactivity_hours`, `is_paused`, check-in flow step and timestamps, `contacts_list_json` (secondary contact list, see §12) |
| SharedPreferences | `demo_prefs` | Demo enabled flag, prompt seconds, alarm seconds, inactivity seconds |
| SharedPreferences | `help_prefs` | `help_requested_ms` (open help request) |
| DataStore Preferences | `user_prefs` (`UserManager`) | Name, email, date of birth (epoch day as Int, 0 if missing), onboarding done, night mode, contact 1 and contact 2 (name + phone) |
| DataStore Preferences | `activity` | `last_activity` from the usage log (epoch ms) |
| Room | `dailyok.db`, v1 | `activity_events(id, timestamp, type)`, trimmed to the newest 10 rows |
| Room | `medication.db`, v1 | `medications(id, name, dose, timesJson)` and `taken_records(medicationId, date, scheduledTime, takenAt)` with a composite primary key |

Details worth knowing:

- Both Room databases use `exportSchema = false` and have no migrations.
- Medication times are stored as a JSON array of `HH:mm` strings; dates and datetimes are ISO strings.
- `MedicationStore` exposes a `StateFlow<MedicationData>` and reads/writes on `Dispatchers.IO`. Reads and the flow only include taken records from the last **60 days**. Deleting a medicine leaves its past taken records in the table.
- `UserManager.PhoneValidator` accepts 7–15 digits matching `Patterns.PHONE`.
- `allowBackup` is true and the backup/data-extraction XML files are the unedited templates, so default Auto Backup behaviour applies to app data.

---

## 8. UI layer

### Navigation (`ui/navigation/NavGraph.kt`)

| Route | Screen | Bottom bar |
| --- | --- | --- |
| `welcome` | Onboarding (name, email, date of birth) | no |
| `home` | Home | yes |
| `meds` | Medicines | yes |
| `help` | I need help | no |
| `settings` | Settings | no |
| `contacts` | Empty stub (`TODO`) | no |

The start destination is `home` when onboarding is done and `welcome` otherwise. The nav graph renders nothing until the onboarding flag has been read. The bottom bar has two tabs (Home, Medicines); `navigateToTab()` pops back to Home so Back never piles up tabs.

`MainActivity` wraps everything in `DailyOkTheme(darkTheme = nightMode)` and `CheckInHost`, so the check-in screens can take over the whole window regardless of the current route.

### Screens and ViewModels

| Screen | ViewModel | Notes |
| --- | --- | --- |
| Welcome | `WelcomeViewModel` | Name required, email validated with `Patterns.EMAIL_ADDRESS`. Saves through `ProfileRepository`. |
| Home | `HomeViewModel` | Date header, settings icon, round I'm OK button, medicine preview, I NEED HELP, pause switch. |
| Help | `HelpViewModel` | `HelpUiState(sending, helpSent)`; double-tap protected. |
| Medicines | `MedsViewModel` | Combines the medication flow, a 30-second clock and the dialog draft. |
| Settings | `SettingsViewModel` | Night mode, My day, inactivity slider (2–6 h), contacts (add/edit/delete/reorder), activity log, Demo section. |

### Theme and design tokens (from `ui/theme/`)

Principles used across the code: large type, large touch targets, state shown with words and icons as well as colour, and red reserved for help and alarms. Dynamic colour (Material You) is intentionally not used so the palette and contrast rules hold.

**Light palette (`Color.kt`)**

| Token | Hex | Use |
| --- | --- | --- |
| `Background` | `#F8F5EE` | Screen background (warm cream) |
| `Surface` | `#FFFFFF` | Cards |
| `MainText` | `#2C2C2C` | Body text and headings |
| `SecondaryText` | `#5F6862` | Labels, times, hints |
| `ForestGreen` | `#256D45` | Primary colour, "all well" |
| `MintBg` | `#E2F0E7` | Light green card background |
| `HelpRed` | `#C62828` | Help button and errors |
| `WarningAmber` | `#FFE8A3` | Warning banner, alarm background |

**Night palette:** background `#1E1E1E`, surface `#2C2C2E`, text `#F2F2F2`, secondary text `#B8B8BE`, primary `#356AC3`, all-well green `#2E854B`, warning background `#4A3B12` with text `#FFE8A3`. Help red is unchanged.

**Typography (`Type.kt`, `FontFamily.Default`, sizes in `sp`)**

| Style | Size / weight |
| --- | --- |
| `StatusText` | 32 sp bold |
| `HeadingText` | 26 sp bold |
| `ButtonText` | 22 sp bold |
| `BodyText` | 20 sp regular |
| `SmallText` | 18 sp regular (the stated minimum) |

**Dimensions (`Dimens.kt`):** button height 56 dp, help button 64 dp, minimum touch target 56 dp, list row 64 dp, space between targets 16 dp, screen margin 24 dp, card padding 20 dp, corner radius 20 dp.

Shared components in `ui/common/`: `DailyOkButton`, `HelpButton`, `StatusCard`, `WarningBanner`. Wrap screens in `DailyOkTheme { … }` and read status colours through `DailyOkTheme.status`.

---

## 9. Android components, permissions and IDs

### Manifest components

| Component | Type | Exported | Purpose |
| --- | --- | --- | --- |
| `MainActivity` | Activity | yes (launcher) | `singleTop`, `adjustResize`; handles the check-in notification intent |
| `CheckAlarmReceiver` | Receiver | no | Check alarm and the two timeout alarms |
| `MedicationReminderReceiver` | Receiver | no | Medication alarm and the "I took it" action |
| `BootReceiver` | Receiver | yes | `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` |
| `CheckService` | Service | no | Foreground service, type `specialUse` |
| `androidx.startup.InitializationProvider` | Provider | no | Removes the default WorkManager initializer |

### Permissions

| Permission | Why | How it is obtained |
| --- | --- | --- |
| `POST_NOTIFICATIONS` | Prompt, alarm and reminder notifications | Runtime, Android 13+ |
| `SEND_SMS` | Alert and help messages | Runtime |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Location link in SMS | Runtime |
| `PACKAGE_USAGE_STATS` | Read the usage log | Manual: Settings → Usage access |
| `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM` | Exact check and reminder alarms | Declared; the app checks `canScheduleExactAlarms()` and falls back to inexact alarms |
| `USE_FULL_SCREEN_INTENT` | Prompt over the lock screen | Declared only; the app does not prompt for it |
| `RECEIVE_BOOT_COMPLETED` | Restart checks after reboot | Install time |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Background monitoring service | Install time (declared twice in the manifest) |
| `VIBRATE` | Alarm vibration | Install time |

### Notification channels and IDs

| Channel id | Name | Importance | Notification id |
| --- | --- | --- | --- |
| `checkin` | Daily check-in | High | 4202 (prompt, alarm and help-sent share it) |
| `dailyok_service` | Background Service | Low | 4203 |
| `medication` | Medication reminders | High | 4300 |

PendingIntent request codes: 4201 check alarm, 4204 prompt timeout, 4205 alarm timeout, 4301 medication alarm, 4302 "I took it", 4303 open app. Intent actions: `com.example.dailyok.PROMPT_TIMEOUT`, `ALARM_TIMEOUT`, `MED_REMIND`, `MED_TAKEN`; extra `com.example.dailyok.START_CHECKIN`.

---

## 10. Demo mode

**Settings → Demo** (always shown in Settings) holds mock values for presentations. It is **enabled by default**, so a fresh install runs the short timings. Changes apply immediately and are saved in `demo_prefs`.

| Setting | Range (default) |
| --- | --- |
| Demo mode | on / off (on) |
| Prompt waits before alarm | 5–120 s (15 s) |
| Alarm countdown before SMS | 10–300 s (30 s) |
| Inactivity period for the daytime check | Normal (the 2–6 h setting), 30 s, 1, 2, 5, 10, 30 or 60 min |

Buttons: **Start 30s check timer**, **Simulate a missed morning**, **Simulate inactivity (daytime check)**, **Run the check now**, **Test notification now**, **Reset check times to normal**. A status panel (refreshed every 3 s) shows wake/morning/bed times, the inactivity period, last activity, last prompt and next check.

With demo mode on, long-pressing the invisible 64 dp square in the top-right corner of any screen opens a dialog with **Start prompt** and **Alarm now**.

Typical demo: turn on the 30 s timer, close the app, leave the phone still; after about 30 s the "Are you OK?" notification appears, then the alarm, then the help-sent step.

---

## 11. Testing

JVM unit tests cover the pure domain logic (`app/src/test/java/com/example/dailyok/domain/`):

| File | Tests | Covers |
| --- | --- | --- |
| `CheckEngineTest` | 24 | Normal day, lie-in, night activity, first use, daytime inactivity, naps, sleep hours, pause, one-prompt-per-quiet-period, demo seconds, config validation, custom times, `nextCheckTime` |
| `DailyRoutineTest` | 8 | Morning check = wake + 3 h, cross-midnight sleep, minimum sleep/awake, same wake and bed |
| `HelpChainTest` | 9 | Contact order, skipping, fall-through to 112, steps list |
| `LocationTextTest` | 6 | Maps link and age text |
| `MedicationScheduleTest` | 16 | Dose statuses, 3 h missed threshold, home preview, history, next reminder, `dueAt` |

`ExampleUnitTest` and `ExampleInstrumentedTest` are the unmodified Android Studio templates. There are no tests for the platform, data or UI layers.

---

## 12. Known limitations and code-level gaps

These come from reading the code. They matter if you plan to take this beyond a prototype.

**Alerting**

1. **SMS needs a saved contact and the SMS permission.** Help and "All OK" messages are sent to the contacts entered in Settings and only if `SEND_SMS` was granted; with no contact or no permission, nothing is sent (the app only logs it).
2. **Which code path sends the alarm-timeout SMS was not re-checked.** The commit this document is based on (`c16071c`) routed that step through `HelpRequester`, whose default sender only logged, and `CheckInHost` never invoked its `onSendAlert` callback. SMS sending has since been confirmed working, so verify this section against the current code.
3. **"Real" timings are applied to the UI only.** `CheckScheduler` schedules the prompt and alarm timeout alarms from `DemoSettings.current().promptSeconds/alarmSeconds` directly, while `CheckInHost` uses `DemoConfig.timings` (10 min / 15 min when demo mode is off). With demo mode off, the stored step can advance on the slider values (default 15 s / 30 s) while the UI assumes 10 min / 15 min.
4. **Emergency number 112 is never dialled.** `HelpChain` ends with an `EmergencyHandler("112")`, but only `contactsInOrder()` is used (to order contacts). No call intent or `CALL_PHONE` permission exists.

**Contacts**

5. **Two contact stores.** The real SMS paths (`HelpViewModel`, `MainActivity`) and Settings use DataStore (`UserManager`, two slots with ids `"1"` and `"2"`). `HelpRequester`, `CheckNotifier.showHelpSent()` and the names shown by `CheckInHost` read `CheckStore.contacts()` (SharedPreferences), which returns the sample contacts *Anna (daughter)* and *Matti (neighbour)* when nothing was saved there.
6. **Reordering contacts is not persisted to the store used for SMS.** `onMoveContact` saves only to `CheckStore`; `UserManager.contactsFlow` always lists slot 1 then slot 2.
7. **Effective limit of two contacts.** "Add contact" with both slots filled overwrites slot 2.

**Onboarding and UI**

8. Onboarding says "Step 1 of 2" but there is no second step, and the `contacts` route is an empty stub. New users have no contacts in DataStore until they add them in Settings. Meanwhile the alarm and help-sent screens take their names from `CheckStore.contacts()`, so they show the sample names Anna and Matti (the "Contact 1" / "Contact 2" fallback in `MainActivity` is effectively never reached).
9. `HomeViewModel` tracks `hasUsageAccess` and the stored last phone activity, but `HomeScreen` renders neither, and `onGrantUsageAccess` is not wired to any visible control. Users must enable Usage access in system settings themselves.
10. Demo mode is on by default and the Demo section is always visible in Settings. Before real use, disable demo mode or remove `demoSection = { DemoSection() }` from `SettingsRoute`.
11. The date-of-birth value is not range-checked (a `birthDate_RANGE` constant exists but is unused).

**Platform**

12. `ActivityTracker`'s documentation lists "the app is opened" as an activity source, but nothing records it. Only the sources in §1 do.
13. Full-screen intents on newer Android versions and exact alarms can need user approval; the app does not guide the user to either setting.
14. The usage-log API needs Android 9+; on API 24–27 the sync returns nothing. `MainActivity.onCreate` is annotated `@RequiresApi(O)` although `minSdk` is 24.

