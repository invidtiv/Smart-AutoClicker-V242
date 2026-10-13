# How to Launch a Scenario with ADB

End-to-end guide for driving **Smart AutoClicker (Klick'r)** over ADB: find the stored script, satisfy the app permissions, load the overlay, start/stop the run without touching the screen, and read the status back. All commands were verified on `emulator-5556` (Android 9) with the fDroid **debug** build of this branch.

> Packages: debug install = `com.buzbuz.smartautoclicker.debug`, release install = `com.buzbuz.smartautoclicker`. Replace `-p <package>` accordingly. Every example targets a specific device with `-s emulator-5556`; drop it if only one device is attached.

---

## 0. Quick reference

| Goal | Command |
|---|---|
| List devices | `adb devices -l` |
| List scenarios (JSON) | `adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p com.buzbuz.smartautoclicker.debug` |
| Get status (JSON) | `adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.GET_STATUS -p com.buzbuz.smartautoclicker.debug` |
| Enable accessibility (prereq) | see [section 2](#2-one-time-permission-setup) |
| Load overlay for a scenario | `adb -s emulator-5556 shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID 1` |
| **Play (no tap)** | `adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO -p com.buzbuz.smartautoclicker.debug` |
| **Stop detection** | `adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.STOP_SCENARIO -p com.buzbuz.smartautoclicker.debug` |
| Full teardown (close overlay) | `adb -s emulator-5556 shell am start -W -n com.buzbuz.smartautoclicker.debug/com.buzbuz.smartautoclicker.scenarios.ScenarioActivity` |

---

## 1. Find the device and the script ID

```text
adb devices -l
```

When several emulators are attached, keep `-s <serial>` in every command.

Ask the app for its stored scenarios (works even if the app is not running):

```text
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p com.buzbuz.smartautoclicker.debug
```

```text
Broadcast completed: result=0, data="{"count":2,"scenarios":[{"id":1,"name":"My Smart Scenario","type":"smart"},{"id":1,"name":"My Dumb Scenario","type":"dumb"}]}"
```

Smart and Dumb scenarios live in separate databases, so a Smart and a Dumb scenario may share the same `id`. `START_SCENARIO` looks up the Smart scenario first.

Fallback without the broadcast (debug build only, needs `sqlite3` on the device):

```text
adb -s emulator-5556 shell "run-as com.buzbuz.smartautoclicker.debug sqlite3 databases/click_database 'SELECT id, name FROM scenario_table;'"
adb -s emulator-5556 shell "run-as com.buzbuz.smartautoclicker.debug sqlite3 databases/dumb_database 'SELECT id, name FROM dumb_scenario_table;'"
```

---

## 2. One-time permission setup

ADB grants **no** permission bypass; the app runs its normal flow. A Smart scenario needs:

- **Accessibility service** enabled and bound (to inject gestures)
- **Draw over other apps** (overlay)
- **MediaProjection** consent (screen capture), Smart scenarios only

On an emulator you can pre-grant these from ADB.

> ### Order matters
> Enabling the accessibility service and then **force-stopping the app disables it again** (Android drops an accessibility service whose process is force-killed). Always **force-stop first, then enable**, and do **not** force-stop afterwards.

```text
# 1) clean state FIRST
adb -s emulator-5556 shell am force-stop com.buzbuz.smartautoclicker.debug

# 2) enable the accessibility service, then the master flag
adb -s emulator-5556 shell settings put secure enabled_accessibility_services com.buzbuz.smartautoclicker.debug/com.buzbuz.smartautoclicker.SmartAutoClickerService
adb -s emulator-5556 shell settings put secure accessibility_enabled 1

# 3) grant overlay + screen-capture app-ops
adb -s emulator-5556 shell appops set com.buzbuz.smartautoclicker.debug SYSTEM_ALERT_WINDOW allow
adb -s emulator-5556 shell appops set com.buzbuz.smartautoclicker.debug PROJECT_MEDIA allow
```

Verify it stuck:

```text
adb -s emulator-5556 shell settings get secure enabled_accessibility_services
adb -s emulator-5556 shell settings get secure accessibility_enabled
```

Notes:

- If the device already runs other accessibility services, `enabled_accessibility_services` is a **colon-separated** list. Append the Smart AutoClicker component instead of overwriting.
- The setting persists across app reinstalls (same package), but a fresh install kills the process; the service rebinds on next launch.
- If you can't pre-grant from ADB, launch the scenario once and complete the **Accessibility service** and **screen recording** dialogs on screen, then re-run the load command.
- `GET_STATUS` reports `serviceRunning` = whether the accessibility service is currently bound.

---

## 3. Load the scenario (overlay only)

`START_SCENARIO` is an **activity** intent handled by `ScenarioActivity`. It loads the overlay and shows the floating menu on **Play**; it does **not** start running.

```text
# by database ID (recommended)
adb -s emulator-5556 shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID 1

# by exact name (case-sensitive, full string)
adb -s emulator-5556 shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --es SCENARIO_NAME "My Smart Scenario"
```

- At least one selector is required. If **both** are supplied, `SCENARIO_ID` wins (no fallback to the name). Unknown selector gives a short **"Scenario not found"** toast.
- Expected reply: `Status: ok`, `Activity: ...ScenarioActivity`.
- `ScenarioActivity` consumes the intent only in `onCreate` (no `onNewIntent`). For a repeatable cold-start, force-stop **before** loading, but remember [section 2](#2-one-time-permission-setup).

---

## 4. Play and stop (no screen tap)

Two **broadcasts**, handled by the running `SmartAutoClickerService`, press play/pause over ADB. They take **no extras** and act on whichever scenario is currently loaded (Smart or Dumb).

```text
# PLAY: start detection / execution (equivalent to pressing play)
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO -p com.buzbuz.smartautoclicker.debug

# STOP: stop detection / execution, overlay stays loaded (equivalent to pressing pause)
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.STOP_SCENARIO -p com.buzbuz.smartautoclicker.debug
```

- Successful delivery prints `Broadcast completed: result=0`. That confirms delivery, not state change. Confirm with `GET_STATUS` (`"detecting":true`) or watch the overlay's play/pause button.
- Send `PLAY_SCENARIO` **after** the overlay has loaded (section 3). It is **idempotent**: ignored if nothing is loaded, if the engine isn't ready, or if already running.
- `STOP_SCENARIO` stops the run only; it **does not close the overlay**. The scenario can be replayed with another `PLAY_SCENARIO`.

### Full teardown

Opening the app's main activity stops the loaded scenario and closes the overlay, while keeping the accessibility service bound (verified on emulator-5556):

```text
adb -s emulator-5556 shell am start -W -n com.buzbuz.smartautoclicker.debug/com.buzbuz.smartautoclicker.scenarios.ScenarioActivity
adb -s emulator-5556 shell input keyevent 3     # optional: back to home
```

`am force-stop com.buzbuz.smartautoclicker.debug` also tears everything down, but it unbinds the accessibility service (see section 2), so the next `PLAY_SCENARIO` would be dropped until it is re-enabled. The Volume Down kill switch of older versions does not close the overlay on this build.

---

## 5. Read the status

```text
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.GET_STATUS -p com.buzbuz.smartautoclicker.debug
```

```text
Broadcast completed: result=0, data="{"serviceRunning":true,"scenarioLoaded":true,"scenarioId":1,"scenarioName":"My Smart Scenario","scenarioType":"smart","detecting":true}"
```

| Field | Meaning |
|---|---|
| `serviceRunning` | Accessibility service bound |
| `scenarioLoaded` | Overlay loaded for a scenario |
| `scenarioId` / `scenarioName` / `scenarioType` | Loaded scenario (`smart` / `dumb`), `null` when nothing is loaded |
| `detecting` | Smart detection or Dumb execution currently running |

---

## 6. Full end-to-end sequence

```text
# --- setup (once) ---
adb -s emulator-5556 shell am force-stop com.buzbuz.smartautoclicker.debug
adb -s emulator-5556 shell settings put secure enabled_accessibility_services com.buzbuz.smartautoclicker.debug/com.buzbuz.smartautoclicker.SmartAutoClickerService
adb -s emulator-5556 shell settings put secure accessibility_enabled 1
adb -s emulator-5556 shell appops set com.buzbuz.smartautoclicker.debug SYSTEM_ALERT_WINDOW allow
adb -s emulator-5556 shell appops set com.buzbuz.smartautoclicker.debug PROJECT_MEDIA allow

# --- discover ---
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p com.buzbuz.smartautoclicker.debug

# --- run ---
adb -s emulator-5556 shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID 1
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO -p com.buzbuz.smartautoclicker.debug
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.GET_STATUS -p com.buzbuz.smartautoclicker.debug

# --- stop ---
adb -s emulator-5556 shell am broadcast -a com.buzbuz.smartautoclicker.action.STOP_SCENARIO -p com.buzbuz.smartautoclicker.debug

# --- teardown (close overlay, keep accessibility) ---
adb -s emulator-5556 shell am start -W -n com.buzbuz.smartautoclicker.debug/com.buzbuz.smartautoclicker.scenarios.ScenarioActivity
```

---

## 7. Build & install the debug APK

This branch builds with **JDK 21** (`java = "21"` in `gradle/libs.versions.toml`).

PowerShell:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot'
$env:ANDROID_SERIAL = 'emulator-5556'   # picks the install target when several devices are attached
.\gradlew.bat :smartautoclicker:installFDroidDebug --console=plain
```

- `installFDroidDebug` installs `com.buzbuz.smartautoclicker.debug`.
- Release APK: `.\gradlew.bat :smartautoclicker:assembleFDroidRelease` (needs the signing config).

---

## 8. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| "Accessibility service" dialog after load | Service not bound. Run [section 2](#2-one-time-permission-setup) in the right order (force-stop **first**). |
| Accessibility setting reverts to empty / `0` | You force-stopped the app **after** enabling it. Force-stop first, enable second, don't force-stop again. |
| `Scenario not found` toast | Wrong ID, or wrong exact/case-sensitive name. If both extras present, drop `SCENARIO_ID` to test by name (no fallback after an ID miss). |
| `PLAY_SCENARIO` returns `result=0` but nothing runs | Overlay not loaded yet, engine not ready, or already running. Check `GET_STATUS`; load with `START_SCENARIO` first. |
| `PLAY_SCENARIO`/`STOP_SCENARIO` ignored and `GET_STATUS` says `serviceRunning:false` | The accessibility service is not bound, so the play/stop receiver is not registered. See [section 2](#2-one-time-permission-setup). |
| `am` reports "more than one device/emulator" | Add `-s <serial>` (from `adb devices`). |
| Intent can't be resolved | Wrong package. Debug install = `...smartautoclicker.debug`, release = `...smartautoclicker`. Check with `adb shell pm list packages`. |

See also [`ADB_INTENTS.md`](./ADB_INTENTS.md) and [`ADB_COMMANDS.md`](./ADB_COMMANDS.md).
