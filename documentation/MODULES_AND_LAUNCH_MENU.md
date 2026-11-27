# Modules and launch menu: author guide

This guide is for people who write scripts (Smart scenarios) in this fork. It describes what exists in the code on branch `feature/menu-and-modules`. Where the original design (`documentation/proposals/2026-11-26-modules-and-launch-menu-design.md`) and the code differ, this guide follows the code.

## What this adds

Two features, both optional. A script that uses neither starts and runs exactly as before.

1. **Launch menu.** A script can ask questions before it starts: a switch, a choice from a list, or a number. Each answer becomes the start value of one of the script's counters.
2. **Modules.** A script can include other scripts. Everything is loaded when the run starts. A module can run alongside the script, or sit idle until the script calls it by setting a counter.

A script that is only a menu plus includes works as a launcher: the answers decide which modules load.

The database of the app is not changed. The menu and the includes are stored in a separate database of this fork and travel with the script in export and import.

## Launch menu

### Marking a counter "Ask at launch"

1. Open the script (it must have been saved at least once), then open its counters list.
2. Expand a counter and tap **Ask at launch**. If the script was never saved the button says to save the script first.
3. Turn **Ask at launch** on and fill in:
   - **Question**: the text shown in the menu. If left empty the counter name is used.
   - **Answer type**: Switch, Choice or Number (a new item starts as Number).
4. Save. Turning the switch off and saving removes the item from the menu.

New items are added at the end of the menu. The menu is shown in the order the items were turned on. Only the items of the script itself are shown; the menu of a module is ignored.

### The three control types

| Type | What the player sees | Value given to the counter |
|---|---|---|
| Switch | An on/off switch | 1 when on, 0 when off |
| Choice | A list of options | The value of the selected option |
| Number | A text field | The typed number |

- **Choice**: add options, each with a label (required) and a value (any finite number). The options can be moved up and down. A Choice without any option cannot be saved, and if one is somehow stored it is not shown in the menu. The first option is selected when the pre-filled value matches no option.
- **Number**: **Minimum** and **Maximum** are optional. The minimum can't be above the maximum. In the menu, a number outside the limits, empty, or not a number disables **Start** and shows an error under the field.

### How a value reaches the script

The value becomes the starting value of the counter before the first event is processed. Events read it with the usual counter conditions and change it with Change Counter actions. The counter's own start value (set in the counters list) is the default.

### Value precedence

For every counter of the host, the start value is the first of these that exists:

1. an option value passed to the start (from ADB, or from the launch menu answers),
2. the last answer saved from the launch menu,
3. the counter's own start value.

Values that are not finite numbers are ignored.

A counter that only a module declares (not the host) takes an ADB option value if there is one, else its own start value. The menu answers and the last answers never apply to it.

### When the menu shows, and when it does not

The menu shows when you press the play button of the floating menu and the loaded script has at least one menu item that can be shown. It shows on every play, pre-filled with the last answers (or the defaults). **Start** saves all the answers as the new last answers and starts the script with them. The answers are saved before the start check, so they stay saved even if the start then fails (for example because a module is missing). **Cancel** starts nothing and saves nothing.

An item is not shown when its counter no longer exists in the saved script, or when it is a Choice without options. If no item remains, play starts the script directly.

The menu does not show:

- for the notification play button,
- for `PLAY_SCENARIO` sent over ADB (see [ADB](#adb)),
- while the script is already running (play then stops it).

In those cases the script starts with the last answers, or the defaults when there are none. An answer remembered by the menu is applied as is, even if the range or the options of the menu changed since.

## Modules

### Adding a module

1. Open the script (saved at least once), go to the **More** tab of the script dialog and open **Modules**.
2. Pick a script in **Add a module**. The list offers every other script that is not already included. A script can't include itself.
3. Tap the settings button of the module to set its call counter, whether it pauses the script, and an optional "load only when" condition (see below). The module can be moved up and down, or removed.

A module is a normal script. Edit it by opening it as a script.

### What "preloaded" means

When the run starts, the app reads the script and all its modules and gives all their events and counters to the detector at once. Nothing is loaded or swapped while the script runs. Reaching a point where a module is needed only turns on events that are already in memory.

If a module is not loaded at start (see "Load only when"), it is not available for the whole run.

### One level deep

Only the includes of the script that is started are followed. A module's own includes and its own menu are ignored. A script that is already loaded is not loaded twice.

### Shared counters and the host-wins rule

Counters are shared by name between the script (the host) and all its modules. When the host and a module declare a counter with the same name, the run has one counter with that name and the host's start value is used. Otherwise the module's counter is added to the run with its own start value, unless an ADB option value is given for it.

The menu answers apply to the counters of the host only. To set a counter that belongs to a module from the menu, declare a counter with the same name in the host and mark that one "Ask at launch".

In the editors, the counter pickers of the Change Counter action, the counter condition and the counter selection also offer the counters of the included modules, shown with the module name. The coordinate, notification and text pickers list the host counters only (see [Known limits](#known-limits)).

### Event order

The events of the host come first. Screen events of the modules follow, module after module in the order of the Modules list, each module keeping the order of its own events. Screen events are checked in that order, so a host event wins over a module event when both could act in the same pass. Trigger events of the modules are added after the host's.

A script with no enabled event of its own can still be started if it has at least one included module.

A run whose merged events (host and loaded modules) have none enabled stops on its first frame. This happens when no "load only when" condition matches, or when every loaded module has a call counter whose start value is 0 and the host has no enabled event.

## Calling a module

By default a module simply runs next to the host with its own "enabled on start" flags. To make the host call it on demand, give the module a **call counter**.

### The call counter convention

- The call counter is a counter declared **by the module** (so the module can be tested on its own). Pick it in the module settings of the host.
- When the counter goes from 0 to any other value, the module is called.
- When the counter goes back to 0, the module returns.
- With a call counter, every event of the module is disabled at start, except that the events the module marked "enabled on start" are remembered as its **entry events**. A call enables the entry events. The rest of the module is switched on by the module's own events.
- The host usually calls with a Change Counter action. The module's last event normally returns it with a Change Counter action that sets the counter to 0.
- A called module with no event enabled on start has no entry event: it returns immediately.

### Worked example

Module "Ads", with a counter `ad.run` (start value 0) and these events:

1. "Open ad" (enabled on start, so it is the entry event): detects the ad button, taps it, then enables "Skip ad".
2. "Skip ad" (disabled on start): detects the skip button, taps it, then sets `ad.run` to 0.

Host "Farm": in the Modules list, include "Ads", set its call counter to `ad.run`, keep **Pause this script while it runs** on. In the host, an event detects the ad prompt and runs Change Counter: `ad.run` set to 1.

Run: the host event sets `ad.run` to 1. All other events are suspended and "Open ad" is enabled. Once "Skip ad" sets `ad.run` back to 0, all the module events are disabled and the events that were enabled before the call are enabled again.

### Pause the host

With **Pause this script while it runs** on (the default), a call disables every event outside the module, remembering which were enabled. When the module returns, that remembered set is enabled again. The remaining actions of the event that makes the call still run. Changes made to a suspended event during the call (by the module's actions) only edit that remembered set. With the option off, the host keeps running while the module runs. Without a call counter the option is not available.

### Call at start

A call counter whose start value is not 0 calls its module as soon as the run starts, exactly as if an action had set it. That is how a menu answer, or an ADB `opt.<counter>` value, can switch a module on from the beginning (for example `ad.run` set to 1 from a Switch). The start value of the call counter can come from the host (same-name counter, host wins) or from an ADB option value.

### Auto-return when the module has nothing enabled

If a called module has no enabled event left (and none waiting to be restored after the host pause), the app sets its call counter to 0 itself, so the host takes over instead of the run going idle. The check is deferred until the end of an event's whole action list, so a module that disables an event and enables another in the same action list is not returned in between. There is no timeout: a module that loops forever is an authoring mistake.

### "Toggle all" is scoped to the script

The Enable all, Disable all and Toggle all options of a Toggle Event action only act on the events of the script that owns the action. A "disable all" in a module does not stop the host, and the other way round.

## Launcher scripts

A launcher is a script with a menu and includes, and usually no events of its own. If nothing is enabled once the modules are loaded (no "load only when" matches, or every loaded module has a call counter starting at 0 and the launcher has no enabled event), the run stops on its first frame. Give each include no call counter and set **Load only when**: pick a counter of the launcher and a value. The module is loaded at start only if that counter has that value at start (after the precedence above is applied). With **None**, the module always loads. A loaded module without a call counter runs with its own enabled-on-start flags.

Example: a Choice "Build" on the counter `build` with options B1 = 1, B3 = 3, B5 = 5, and three modules "Build B1", "Build B3", "Build B5", each loaded only when `build` equals 1, 3 or 5. The player picks a build and presses Start; only that script's events are loaded. After a stop the launcher is played again from the start and the menu shows again.

Notes from the code:

- "Load only when" compares the counters of the launcher (the host). If the chosen counter doesn't exist in the host, or its start value isn't the value given, the module is not loaded.
- The comparison is exact (1 and 1.0 are equal; 0.999 is not).

## Export and import

### What travels

Exporting a script adds its menu and its includes to the backup, and adds the **resolved modules of every exported script to the same zip** (one level). An include whose module can't be found is exported by name only.

A stock build of this app (without this feature) still imports these files and drops the menu and includes.

### Reuse by name

Includes refer to modules by script name. At import:

- An include whose module is not in the zip is linked to an existing script of that name, if there is one.
- If the zip carries a module and a script with that name already exists on the device, the existing script is **reused**: the copy in the zip is not imported, and nothing is overwritten. The import result names the reused modules. This applies to scripts of the zip that another script of the zip includes.
- If several existing scripts share the name, the most recently created one is used.
- Otherwise the scripts of the zip are imported (modules before the scripts that include something) and the includes are linked to them.

### Unresolved modules

A zip may reference a module without carrying it. If no script of that name exists, the include is kept with the module name and no script. It is linked as soon as a script with that name is imported or created. Until then the host **refuses to start** and shows a message naming the missing modules ("This script can't be started, these modules are missing: ..."). The import result also lists the unresolved includes. The same check applies when the script is started from ADB or the notification (a toast is shown). A missing module whose "load only when" condition is not met is not loaded, so it doesn't block the start.

## ADB

`LIST_SCENARIOS` shows the menu (counter names, types, defaults) and the modules of every Smart script; see [ADB_COMMANDS.md](./ADB_COMMANDS.md) and [ADB_INTENTS.md](./ADB_INTENTS.md).

`PLAY_SCENARIO` accepts `opt.<counterName>` extras (`--ef`, `--ei`, `--el`, `--ez` with true as 1, or numeric `--es`). They set start values for that run only. They are never saved as last answers, the menu is never shown, and unknown names are ignored and logged.

```text
# read which options a script has
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p com.buzbuz.smartautoclicker.debug

# load script 1, then play it with ads on and building 3, without any menu
adb shell am start -W -a com.buzbuz.smartautoclicker.action.START_SCENARIO -p com.buzbuz.smartautoclicker.debug --el SCENARIO_ID 1
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO --ef opt.ads 1 --ei opt.building 3 -p com.buzbuz.smartautoclicker.debug

# call a module from the start (call counter ad.run, declared by the module)
adb shell am broadcast -a com.buzbuz.smartautoclicker.action.PLAY_SCENARIO --ei opt.ad.run 1 -p com.buzbuz.smartautoclicker.debug
```

The `opt.<counter>` values apply to the counters of the host and to the counters of the loaded modules. A value for a counter that no loaded script declares is ignored.

## Known limits

- Only the overlay play button shows the menu. The notification play button and ADB start with the last answers or the defaults.
- Only one module can hold the host pause at a time. A second paused call made meanwhile is ignored (and logged): reset its counter to 0 before calling it again.
- Two modules with "pause the host" on that share one call counter: only the first is called and holds the pause, the others are ignored (and logged). All of them return when the counter goes to 0. Modules with the pause off that share a counter are called together.
- Menu and module settings are saved immediately by their own dialogs. Cancelling a script edit does not undo them.
- Copying an action or a condition that uses a module counter, into this script or another one, reports it as a missing counter.
- The coordinate, notification and text pickers list the host counters only.
- A screen resolution mismatch between a module and the host is not detected. The existing import warning about screen size is the only guard.
- The menu and the includes of a module are ignored: only the host's are used, and includes are followed one level deep.
- A module with a call counter is disabled at start, so a module that is never called does nothing.
- The debug report timeline does not show module events.
- Renaming or deleting a counter hides its menu item until a counter with that name exists again.
- A remembered last answer is applied as is on notification and ADB starts, even if the range or the options of the menu changed since.

As of 2026-11-27 the dialogs described here have not yet been verified on a device.
