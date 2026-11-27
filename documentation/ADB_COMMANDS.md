# ADB Command Guide

## Objective
Enable remote control of scenarios via ADB commands. You can list the stored scenarios, launch a specific scenario by its database ID or its name, play/stop it without touching the screen, and query the current automation status.

| Purpose | ADB command type | Action | Handler |
|---|---|---|---|
| Load a stored Smart or Dumb scenario (overlay) | `am start` | `com.buzbuz.smartautoclicker.action.START_SCENARIO` | `ScenarioActivity` |
| Play (start detection/execution of) the loaded scenario | `am broadcast` | `com.buzbuz.smartautoclicker.action.PLAY_SCENARIO` | `SmartAutoClickerService` |
| Stop detection/execution (overlay stays loaded) | `am broadcast` | `com.buzbuz.smartautoclicker.action.STOP_SCENARIO` | `SmartAutoClickerService` |
| List every stored Smart and Dumb scenario (JSON) | `am broadcast` | `com.buzbuz.smartautoclicker.action.LIST_SCENARIOS` | `ScenarioQueryReceiver` |
| Report the current automation status (JSON) | `am broadcast` | `com.buzbuz.smartautoclicker.action.GET_STATUS` | `ScenarioQueryReceiver` |

See [launch_with_adb.md](./launch_with_adb.md) for the end-to-end guide (permissions setup, build, troubleshooting) and [ADB_INTENTS.md](./ADB_INTENTS.md) for the intent contract.

## ADB Launch Commands

To launch a scenario, use the following intent:
`com.buzbuz.smartautoclicker.action.START_SCENARIO`

If you have multiple app variants installed, add `-p <PACKAGE>` to target the correct one.
Example for the debug FDroid build:

```bash
adb shell am start -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID <ID>
```

### 1. Launch by Database ID
Use the `--el` flag to pass the scenario ID as a Long.

```bash
adb shell am start -a com.buzbuz.smartautoclicker.action.START_SCENARIO --el SCENARIO_ID <ID>
```

### 2. Launch by Name
Use the `--es` flag to pass the scenario name as a String.

```bash
adb shell am start -a com.buzbuz.smartautoclicker.action.START_SCENARIO --es SCENARIO_NAME "<NAME>"
```

## Play and stop the loaded scenario (no screen tap)

`START_SCENARIO` only loads the overlay; it leaves the floating menu on the play button without starting the scenario. To press play from ADB, send the `PLAY_SCENARIO` broadcast to the running service. These broadcasts act on whichever scenario is currently loaded (Smart or Dumb). `STOP_SCENARIO` takes no extras; `PLAY_SCENARIO` optionally takes counter start values (see below).

Load, then play:

```bash
adb shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID <ID>
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO -p com.buzbuz.smartautoclicker.debug
```

Play with counter start values: extras named `opt.<counterName>` set that counter's starting value for this run only. Accepted types are `--ef`, `--ei`, `--el`, `--ez` (true is 1, false is 0) and numeric `--es`. Unknown names and non-numeric values are ignored and logged. Option extras have no effect (and are logged as ignored) if the scenario is already running or is a Dumb scenario. Counter names are case-sensitive; a name containing spaces must be quoted for `adb shell`. `--ef` sends a 32-bit float, so use `--ei`/`--el` for whole numbers, or a numeric `--es` when a fractional value must be exact. Send one `PLAY_SCENARIO` per run: two sent in quick succession with different values race and only one applies. An omitted `opt.<counter>` uses the last answer saved by the launch menu, else `default`. The last answer is not shown in `LIST_SCENARIOS`.

```bash
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO --ef opt.ads 1 --ef opt.building 3 -p com.buzbuz.smartautoclicker.debug
```

These extras can set the launch menu options of the script (the `menu` array of `LIST_SCENARIOS`, see below), and any other counter of the script or of its modules. They win over the last answer and the default. The launch menu is never shown for `PLAY_SCENARIO`, and the values sent over ADB are not remembered as the last answers: a later play from the overlay shows the menu with the answers it had before. See [MODULES_AND_LAUNCH_MENU.md](./MODULES_AND_LAUNCH_MENU.md).

Stop detection (the overlay stays loaded and can be replayed):

```bash
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.STOP_SCENARIO -p com.buzbuz.smartautoclicker.debug
```

Notes:

- Send `PLAY_SCENARIO` after the overlay has loaded. The service waits for the load to finish internally, but the broadcast is dropped if it arrives before the accessibility service is running at all.
- `PLAY_SCENARIO` is idempotent: it is ignored if no scenario is loaded, if the engine is not ready, or if the scenario is already running. It follows the same path as the play button of the floating menu and of the notification.
- `STOP_SCENARIO` stops detection/execution only. It does not close the overlay. For a full teardown (close the overlay, keep the accessibility service bound) open the app's main activity: `adb shell am start -W -n <package>/com.buzbuz.smartautoclicker.scenarios.ScenarioActivity`. Avoid `am force-stop`: it unbinds the accessibility service.
- A successful broadcast prints `Broadcast completed: result=0`. That confirms delivery, not that the state changed; use `GET_STATUS` or observe the overlay's play/pause button to confirm.

## List scenarios and read status

Two read-only broadcasts answer with a JSON string. The answer is returned as the broadcast **result data** (printed inline by `am broadcast`) and also logged (`adb logcat -s ScenarioQueryReceiver`). Both work whether or not a scenario is loaded (the receiver is manifest-declared, so it cold-starts the app process if needed).

List every stored Smart and Dumb scenario (use this to find the `SCENARIO_ID` to start):

```bash
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p com.buzbuz.smartautoclicker.debug
```

```text
Broadcast completed: result=0, data="{"count":1,"scenarios":[{"id":1,"name":"My Scenario","type":"smart"}]}"
```

Report the current automation status:

```bash
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.GET_STATUS -p com.buzbuz.smartautoclicker.debug
```

```text
Broadcast completed: result=0, data="{"serviceRunning":true,"scenarioLoaded":true,"scenarioId":1,"scenarioName":"My Scenario","scenarioType":"smart","detecting":true}"
```

- `LIST_SCENARIOS` fields: `count`, then `scenarios[]` of `{id, name, type}` where `type` is `smart` or `dumb`. A `smart` scenario also has `menu` and `includes` arrays (below); a `dumb` one has neither.
- `GET_STATUS` fields: `serviceRunning` (accessibility service bound), `scenarioLoaded` (overlay loaded), `scenarioId`, `scenarioName`, `scenarioType` (`smart`/`dumb`/null), `detecting` (scenario currently running).
- These are read-only; they never start or stop automation.

### Launch menu and modules in `LIST_SCENARIOS`

Each Smart scenario carries:

- `menu[]`: the counters asked at launch, in menu order, as `{counter, label, type, options, min, max, default}`. `counter` is the name to use in `opt.<counter>`. `type` is `SWITCH`, `CHOICE` or `NUMBER`. `options` is always an array of `{label, value}`, empty unless `type` is `CHOICE`. `min` and `max` are `null` unless a `NUMBER` has a limit. `default` is the counter's own start value. An entry whose counter no longer exists is left out. A `CHOICE` with no options is listed but not shown in the launch menu.
- `includes[]`: the modules of the script, in load order, as `{module, resolved, callCounter, pauseHost}`. `resolved` is `false` when no script of that name exists yet (the script refuses to start if this include would be loaded, that is if its load-only-when condition matches). `callCounter` is `null` when the module runs with the script from the start.

Both arrays are empty for a script without a menu or modules. If reading them fails for one script, that script gets empty arrays (logged) and the rest of the answer is unaffected.

```text
Broadcast completed: result=0, data="{"count":1,"scenarios":[{"id":1,"name":"Farm","type":"smart","menu":[{"counter":"ads","label":"Watch ads","type":"SWITCH","options":[],"min":null,"max":null,"default":1},{"counter":"loops","label":"Loops","type":"NUMBER","options":[],"min":1,"max":50,"default":20}],"includes":[{"module":"Ads","resolved":true,"callCounter":"ad.run","pauseHost":true}]}]}"
```

## Technical Details

### Intent Action
`com.buzbuz.smartautoclicker.action.START_SCENARIO`

### Intent Extras
*   `SCENARIO_ID` (Long): The database ID of the scenario.
*   `SCENARIO_NAME` (String): The exact name of the scenario.

### Behavior
1.  If `SCENARIO_ID` is provided, the application searches for a Smart or Dumb scenario with that database ID.
2.  If `SCENARIO_ID` is not provided and `SCENARIO_NAME` is provided, the application searches for a Smart or Dumb scenario with that exact name.
3.  If both extras are provided, `SCENARIO_ID` takes precedence. The app does not fall back to `SCENARIO_NAME` after a failed ID lookup.
4.  Both Smart and Dumb scenarios are supported.
5.  If the scenario is found, it is launched automatically.
6.  Mandatory permissions are still required:
    - Overlay permission
    - Accessibility service permission
    - Media Projection permission for Smart scenarios
7.  If required permissions are missing, the application guides the user through the normal permission flow.

### Broadcast Actions
*   `com.buzbuz.smartautoclicker.action.PLAY_SCENARIO` / `STOP_SCENARIO`: handled by a receiver registered by `SmartAutoClickerService` while the accessibility service is bound; `PLAY_SCENARIO` takes optional `opt.<counterName>` start values, `STOP_SCENARIO` takes no extras.
*   `com.buzbuz.smartautoclicker.action.LIST_SCENARIOS` / `GET_STATUS`: handled by the manifest-declared `ScenarioQueryReceiver`; ordered broadcast, JSON in the result data.
*   `PAUSE_SCENARIO` is not available; use `STOP_SCENARIO` (stops the run, overlay stays).

## Support
For more details on automation, check the [2025 Feature Specification](./FEATURE_SPEC_2025.md) and the [implementation handoff](./HANDOFF_ADB_INTENT.md).
