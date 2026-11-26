# ADB Intent Declarations

Smart AutoClicker (this fork, 3.5.x `IntentEntry` branch) exposes the following ADB-facing intent contract.

## Available Activity Actions

| Purpose | ADB command type | Action | Handler |
|---|---|---|---|
| Load a stored Smart or Dumb scenario (overlay) | `am start` | `com.buzbuz.smartautoclicker.action.START_SCENARIO` | `ScenarioActivity` |

## Available Broadcast Actions

| Purpose | ADB command type | Action | Handler |
|---|---|---|---|
| Play (start detection/execution of) the loaded scenario | `am broadcast` | `com.buzbuz.smartautoclicker.action.PLAY_SCENARIO` | `SmartAutoClickerService` |
| Stop detection/execution of the loaded scenario (overlay stays) | `am broadcast` | `com.buzbuz.smartautoclicker.action.STOP_SCENARIO` | `SmartAutoClickerService` |
| List every stored Smart and Dumb scenario | `am broadcast` | `com.buzbuz.smartautoclicker.action.LIST_SCENARIOS` | `ScenarioQueryReceiver` |
| Report the current automation status | `am broadcast` | `com.buzbuz.smartautoclicker.action.GET_STATUS` | `ScenarioQueryReceiver` |

`PLAY_SCENARIO` and `STOP_SCENARIO` control the scenario that `START_SCENARIO` has already loaded into the running `SmartAutoClickerService`. They are handled by a receiver registered by the service while the accessibility service is bound, so they are dropped if the service is not running.

### Query broadcasts return JSON

`LIST_SCENARIOS` and `GET_STATUS` are **read-only** and answer with a JSON string, returned two ways: as the ordered-broadcast **result data** (printed by `am broadcast` as `Broadcast completed: result=0, data="..."`) and logged to logcat (`adb logcat -s ScenarioQueryReceiver`). They work **whether or not a scenario is loaded** (the receiver is manifest-declared, so it cold-starts the app process if needed).

```text
# list scenarios
adb -s <serial> shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p com.buzbuz.smartautoclicker.debug
# -> Broadcast completed: result=0, data="{"count":1,"scenarios":[{"id":1,"name":"...","type":"smart"}]}"

# current status
adb -s <serial> shell am broadcast -a com.buzbuz.smartautoclicker.action.GET_STATUS -p com.buzbuz.smartautoclicker.debug
# -> Broadcast completed: result=0, data="{"serviceRunning":true,"scenarioLoaded":true,"scenarioId":1,"scenarioName":"...","scenarioType":"smart","detecting":false}"
```

Fields:

- `LIST_SCENARIOS`: `count`, then `scenarios[]` with `id` (Long), `name` (String), `type` (`smart`/`dumb`).
- `GET_STATUS`: `serviceRunning` (accessibility service bound), `scenarioLoaded` (overlay loaded), `scenarioId`, `scenarioName`, `scenarioType` (`smart`/`dumb`/`null`), `detecting` (Smart detection or Dumb execution running).

## Two-step flow

`START_SCENARIO` only loads the overlay; it does not press play. Starting the automation without touching the screen is a separate broadcast:

```text
# 1) load the overlay for scenario id 1
adb -s <serial> shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID 1

# 2) press play - no screen tap
adb -s <serial> shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO -p com.buzbuz.smartautoclicker.debug

# stop again (overlay stays loaded, can be replayed)
adb -s <serial> shell am broadcast -a com.buzbuz.smartautoclicker.action.STOP_SCENARIO -p com.buzbuz.smartautoclicker.debug
```

`STOP_SCENARIO` takes no extras. `PLAY_SCENARIO` optionally takes counter start values (see below). Both act on whichever scenario is currently loaded. `PLAY_SCENARIO` is ignored if no scenario is loaded, if the detection engine is not ready yet, or if the scenario is already running (it is safe to send repeatedly). `STOP_SCENARIO` stops the run but leaves the overlay loaded; it does not close the overlay. Use the overlay stop button or open the app's main activity (`am start -W -n <package>/com.buzbuz.smartautoclicker.scenarios.ScenarioActivity`) for a full teardown; `am force-stop` also works but unbinds the accessibility service.

### `PLAY_SCENARIO` start values

Extras named `opt.<counterName>` set the starting value of that counter for this run only; nothing is stored. Accepted types are `--ef`, `--ei`, `--el`, `--ez` (true is 1, false is 0) and numeric `--es`. Unknown counter names and non-numeric values are ignored and logged. Option extras have no effect (and are logged as ignored) if the scenario is already running or is a Dumb scenario. Counter names are case-sensitive; a name containing spaces must be quoted for `adb shell`. `--ef` sends a 32-bit float, so use `--ei`/`--el` for whole numbers, or a numeric `--es` when a fractional value must be exact. Send one `PLAY_SCENARIO` per run: two sent in quick succession with different values race and only one applies.

```text
adb -s <serial> shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO --ef opt.ads 1 --ef opt.building 3 -p com.buzbuz.smartautoclicker.debug
```

## `START_SCENARIO`

```text
com.buzbuz.smartautoclicker.action.START_SCENARIO
```

This action starts a stored scenario through the normal app permission and consent flow. It is registered as an activity intent filter, not as a broadcast receiver action.

### Extras

| Extra | Type | ADB option | Meaning |
|---|---|---|---|
| `SCENARIO_ID` | Long | `--el SCENARIO_ID <id>` | Database ID of the Smart or Dumb scenario to start. |
| `SCENARIO_NAME` | String | `--es SCENARIO_NAME "<name>"` | Exact, case-sensitive scenario name to start. |

At least one selector extra is required. If both are provided, `SCENARIO_ID` takes precedence and `SCENARIO_NAME` is ignored, even when the ID is not found.

### Packages

| Variant | Package |
|---|---|
| Release | `com.buzbuz.smartautoclicker` |
| Debug | `com.buzbuz.smartautoclicker.debug` |

Add `-s <device-serial>` after `adb` when more than one device or emulator is connected.

## Not Available As ADB Intents

| Action | Status |
|---|---|
| `com.buzbuz.smartautoclicker.action.PAUSE_SCENARIO` | Not available - use `STOP_SCENARIO` (stops the run, overlay stays) |

See [ADB_COMMANDS.md](./ADB_COMMANDS.md) for copyable operational commands and [launch_with_adb.md](./launch_with_adb.md) for the end-to-end guide.
