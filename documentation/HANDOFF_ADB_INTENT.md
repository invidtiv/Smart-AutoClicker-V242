# Handoff: ADB Intent Launch Feature

**Status:** Implemented  
**Primary Author:** Kevin Buzeau (per file headers)  
**Related Spec:** [2025 Feature Specification](./FEATURE_SPEC_2025.md)  
**User-Facing Docs:** [ADB Command Guide](./ADB_COMMANDS.md)

## 1. What Changed

Added support for launching SmartAutoClicker scenarios remotely via ADB using an explicit intent. Scenarios can be targeted by their database ID or their exact name. Both Smart and Dumb scenarios are supported.

### Key Behavior

- Intent action: `com.buzbuz.smartautoclicker.action.START_SCENARIO`
- Supported extras:
  - `SCENARIO_ID` (`Long`) — database ID of the scenario.
  - `SCENARIO_NAME` (`String`) — exact scenario name.
- Resolution order:
  1. If `SCENARIO_ID` is provided, search Smart then Dumb repositories by ID.
  2. If no `SCENARIO_ID` is provided and `SCENARIO_NAME` is present, search by exact name.
  3. If both are provided, ID takes precedence; no fallback to name after a failed ID lookup.
- On success, the scenario starts through the normal permission/troubleshooting flow.
- On failure (not found), a short toast `Scenario not found` is shown and the activity remains idle.
- Required runtime permissions are still enforced:
  - `SYSTEM_ALERT_WINDOW` (overlay)
  - Accessibility service bound to `SmartAutoClickerService`
  - MediaProjection consent for Smart scenarios
  - Foreground service permission on Android P+ (`FOREGROUND_SERVICE`)

## 2. Files Touched

| File | Change |
|------|--------|
| `smartautoclicker/src/main/AndroidManifest.xml` | Added intent filter for `START_SCENARIO` on `ScenarioActivity` (exported). |
| `smartautoclicker/src/main/java/com/buzbuz/smartautoclicker/scenarios/ScenarioActivity.kt` | Handles `START_SCENARIO` in `onCreate`, resolves ID/name, and delegates to existing `startScenario(...)`. |
| `smartautoclicker/src/main/java/com/buzbuz/smartautoclicker/scenarios/viewmodel/ScenarioViewModel.kt` | Added four suspend lookup helpers: `getSmartScenarioById`, `getSmartScenarioByName`, `getDumbScenarioById`, `getDumbScenarioByName`. |
| `smartautoclicker/src/main/res/values/strings.xml` | Added `toast_scenario_not_found` string. |
| `documentation/FEATURE_SPEC_2025.md` | Marked ADB launch by name/ID as implemented. |
| `documentation/ADB_COMMANDS.md` | User-facing command reference. |

## 3. Entry Point Detail

The activity short-circuits normal cold-start flow when `intent.action == ACTION_START_SCENARIO`:

```kotlin
if (intent?.action == ACTION_START_SCENARIO) {
    val scenarioId = intent.getLongExtra(EXTRA_SCENARIO_ID, -1L)
    val scenarioName = intent.getStringExtra(EXTRA_SCENARIO_NAME)

    if (scenarioId != -1L || scenarioName != null) {
        lifecycleScope.launch { /* resolve and start */ }
        return  // Skip scenarioViewModel.stopScenario() / consent gate
    }
}
```

Important: the `return` inside `onCreate` prevents the default scenario-list UI from initializing. If required permissions are missing, the permission flow still runs because `startScenario(...)` calls `startPermissionFlowIfNeeded(...)`, which handles overlay and accessibility setup.

## 4. How to Test

### 4.1 Build / Install

Build and install the desired variant, e.g.:

```bash
./gradlew :smartautoclicker:installDebug
```

### 4.2 ADB Commands

> Replace `com.buzbuz.smartautoclicker.debug` with the package of the installed variant.

**Launch by database ID:**

```bash
adb shell am start \
  -a com.buzbuz.smartautoclicker.action.START_SCENARIO \
  -p com.buzbuz.smartautoclicker.debug \
  --el SCENARIO_ID 42
```

**Launch by exact name:**

```bash
adb shell am start \
  -a com.buzbuz.smartautoclicker.action.START_SCENARIO \
  -p com.buzbuz.smartautoclicker.debug \
  --es SCENARIO_NAME "My Scenario"
```

### 4.3 Manual QA Checklist

- [ ] Overlay permission granted.
- [ ] Accessibility service enabled for the app.
- [ ] Smart scenario launch prompts for MediaProjection and works.
- [ ] Dumb scenario launch works without MediaProjection.
- [ ] Invalid ID shows `Scenario not found` toast.
- [ ] Invalid name shows `Scenario not found` toast.
- [ ] Passing both ID and name starts the ID-matched scenario (name ignored).
- [ ] `am start` while service is already running behaves consistently with manual start.

## 5. Edge Cases & Constraints

1. **Name matching is exact.** Case-sensitive, full string match against repository lookup. No partial or fuzzy search.
2. **Duplicate names:** If two scenarios share the same name, the first one returned by the repository wins. Behavior is not deterministic from the user’s perspective; prefer ID for automation.
3. **Permissions are not bypassed.** ADB launch still routes through the UI permission flow. This is by design for security.
4. **Cold start only path:** The intent is consumed inside `ScenarioActivity.onCreate`. Sending the intent while the activity is already running in the foreground may trigger `onNewIntent` depending on launch mode; currently there is no `onNewIntent` override, so behavior may vary.
5. **Empty scenario item wrappers:** The implementation builds `ScenarioListUiState.Item.ScenarioItem.Empty.Smart/Empty.Dumb` wrappers before passing to `startScenario(...)`. Ensure these wrappers remain compatible if the list UI model changes.
6. **No result code returned to ADB:** The caller receives standard activity-start semantics; success/failure of the scenario itself is not reported back via the intent result.

## 6. Follow-Up / Watch-Outs

- **Launch mode review:** Consider adding `android:launchMode="singleTask"` or handling `onNewIntent` if users expect to re-launch scenarios while the app is already in the foreground.
- **Duplicate name handling:** Consider documenting the ambiguity or adding a “list by name” fallback.
- **Unit tests:** Add tests around the lookup logic in `ScenarioViewModel` and the intent parsing in `ScenarioActivity` if instrumentation tests are introduced.
- **String localization:** `toast_scenario_not_found` should be translated if additional locales are supported.
- **Future actions:** `PLAY_SCENARIO`, `STOP_SCENARIO`, `LIST_SCENARIOS` and `GET_STATUS` are now implemented (see section 7); keep the manifest filter and constants centralized.

## 7. ADB Command Surface (Implemented)

Ported from the `codex/adb-intent-v242` branch (commits `813eb404` and `f706941e` of the V242 fork) onto this 3.5.x branch. Full contract in [ADB_INTENTS.md](./ADB_INTENTS.md), end-to-end guide in [launch_with_adb.md](./launch_with_adb.md).

### 7.1 Intent Actions

| Action | Type | Handler | Purpose |
|--------|------|---------|---------|
| `com.buzbuz.smartautoclicker.action.START_SCENARIO` | `am start` | `ScenarioActivity` | Load a scenario (overlay) by ID or name, through the normal permission flow. |
| `com.buzbuz.smartautoclicker.action.PLAY_SCENARIO` | `am broadcast` | `SmartAutoClickerService` | Start the loaded scenario (same path as the play button). |
| `com.buzbuz.smartautoclicker.action.STOP_SCENARIO` | `am broadcast` | `SmartAutoClickerService` | Stop the loaded scenario, overlay stays (same path as the pause button). |
| `com.buzbuz.smartautoclicker.action.LIST_SCENARIOS` | `am broadcast` (ordered) | `ScenarioQueryReceiver` | JSON list of all Smart and Dumb scenarios. |
| `com.buzbuz.smartautoclicker.action.GET_STATUS` | `am broadcast` (ordered) | `ScenarioQueryReceiver` | JSON automation status. |

`PAUSE_SCENARIO` is intentionally not implemented; `STOP_SCENARIO` already stops the run without closing the overlay.

### 7.2 Files Touched

| File | Change |
|------|--------|
| `smartautoclicker/src/main/java/com/buzbuz/smartautoclicker/localservice/ILocalService.kt` | Added `startDetection()` / `stopDetection()`. |
| `smartautoclicker/src/main/java/com/buzbuz/smartautoclicker/localservice/LocalService.kt` | Implemented them on top of the existing private `play()` / `pause()` used by the notification (waits for the delayed load job first). Works for Smart and Dumb scenarios. |
| `smartautoclicker/src/main/java/com/buzbuz/smartautoclicker/SmartAutoClickerService.kt` | Exported runtime `BroadcastReceiver` for `PLAY_SCENARIO` / `STOP_SCENARIO`, registered in `onServiceConnected`, unregistered in `onUnbind`. |
| `smartautoclicker/src/main/java/com/buzbuz/smartautoclicker/ScenarioQueryReceiver.kt` | New Hilt (`@AndroidEntryPoint`) manifest receiver answering `LIST_SCENARIOS` / `GET_STATUS` with JSON via `goAsync()` + `setResultData`. |
| `smartautoclicker/src/main/AndroidManifest.xml` | Exported `<receiver>` for the two query actions. |
| `documentation/ADB_COMMANDS.md`, `ADB_INTENTS.md`, `launch_with_adb.md` | Docs. |

### 7.3 Design Notes

- Play/stop are handled by a receiver registered by the running accessibility service, so they are silently dropped when the service is not bound. `GET_STATUS.serviceRunning` tells you whether they can be received.
- The query receiver is manifest-declared and Hilt-injected (`IRepository`, `IDumbRepository`, `SmartProcessingRepository`, `DumbEngine`), so it works from a cold process.
- Differences from the V242 port: `startDetection()` reuses `LocalService.play()` instead of calling the processing repository directly, so it also plays Dumb scenarios and honours the paywall/trial logic of the Play Store flavor; `GET_STATUS` adds a `scenarioType` field and reports Dumb execution in `detecting`.
- Security: the receivers are exported without a permission, as in V242. Anyone with shell access or any installed app can control/read automation state. Restrict with a signature permission if that matters.

## 8. Related Code References

- `ScenarioActivity.kt:56-58` — action and extra constants.
- `ScenarioActivity.kt:87-116` — intent handling and resolution.
- `ScenarioViewModel.kt:166-200` — lookup helpers.
- `AndroidManifest.xml:49-53` — intent filter registration.
- `LocalService.kt:52-257` — scenario lifecycle (start, pause, stop, state).
- `ILocalService.kt:23-28` — public service interface.
