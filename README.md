# AutoPie

[![Join Discord](https://img.shields.io/badge/Join_Discord-5865F2?logo=discord&logoColor=white)](https://discord.gg/BamSSN3TP)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy_Me_a_Coffee-support-FFDD00?logo=buymeacoffee&logoColor=000000)](https://buymeacoffee.com/cryptrr)

AutoPie is a command hub and workflow runner for Android. It gives shell commands and Python scripts a friendly UI, runs them inside an embedded Termux environment, and lets you trigger them manually, from Android's share sheet, when files appear, on a schedule, from a home-screen shortcut, or from another app.

### [Download the latest APK](https://github.com/cryptrr/AutoPie/releases/)

[<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/com.autopi/)

> AutoPie currently supports aarch64/arm64-v8a devices (most newer Android phones).

<div style="display:flex;flex-direction:row;justify-content:space-between">
<img src="https://github.com/user-attachments/assets/ff9d86db-fc71-45e6-bbe6-9891ab5af35c" alt="AutoPie screenshot" width="47%" height="auto">
<img src="https://github.com/user-attachments/assets/1e996b5f-02e5-46bd-9ff4-78bb886bd410" alt="AutoPie feature demo" width="47%" height="auto">
</div>

[<video src="https://cryptrr.github.io/AutoPie/fastlane/metadata/android/en-US/autopie-feature-demo1.mp4" width="47%" height="auto"></video>](https://github.com/user-attachments/assets/4b51312f-fb4a-4d7c-9318-0ffd1aed2dfb)

## What AutoPie supports

- Bash commands, shell scripts, inline Python, Python packages, and Termux packages.
- Multistage workflows with a persistent shell, per-step working directories and inputs, automatic step-to-step values, and reusable command steps.
- Share-sheet commands for text, URLs, one or many files, and directories.
- File observers with regular-expression filename filters.
- Periodic commands through Android WorkManager.
- Manual runs from the command hub, pinned home-screen shortcuts, and per-command home-screen widgets.
- Calls from other Android apps through an explicit intent, with asynchronous or final result reporting.
- Rich command inputs: strings, booleans, single-select, multi-select, flags, sliders, passwords/secrets, and file pickers.
- Conditional inputs, persistent internal configuration, environment-backed options, and realtime controls.
- A searchable command catalog with command documentation, install scripts, versions, and updates.
- Per-command history, process logs, success/failure notifications, command search, cloning, and editing.
- A full embedded Termux terminal. Install more software with `pkg` or `pip`.
- Config storage in shared external storage or AutoPie's private app-data home.

## Installation

1. Download an APK from [Releases](https://github.com/cryptrr/AutoPie/releases/) or build it from source.
2. Open the APK to install it. Google Play Protect may initially block installation with the message “This app was built for an older version of Android.” Expand the dialog and tap **Install anyway** to continue. [Termux APKs can trigger the same warning](https://github.com/termux/termux-app/discussions/4693).
3. Open AutoPie and wait for the embedded Termux bootstrap to finish installing.
4. Grant the requested storage and notification permissions.
5. If scheduled or background workflows are important, disable battery optimization for AutoPie.

If `pkg install` fails immediately after the first launch, reopen the terminal and give the bootstrap a little more time to finish.

### Secondary Android user spaces

Unlike Termux, AutoPie supports running in secondary Android user spaces. For a secondary user space, download and install the separate APK with secondary-user support included in [GitHub Releases](https://github.com/cryptrr/AutoPie/releases/).
Hence, AutoPie can be used as a Termux alternative on Android's secondary user spaces.

## Quick start

1. Open AutoPie and press the add button.
2. Choose **Share**, **Observer**, or **Cron**.
3. Give the command a name and enter Bash or Python code.
4. Optionally choose a working directory and add inputs under **Extras**.
5. Save the command, then run it from AutoPie or its configured trigger.

You can also browse the command catalog to install ready-made commands and their dependencies.

## Create command recipes with AI

You can ask an AI assistant to create an AutoPie command recipe for a task you describe:

1. Attach or share the [AutoPie GitHub repository](https://github.com/cryptrr/AutoPie) with your AI assistant so it can refer to the recipe format and supported features.
2. Describe what you want the recipe to do, flags or options you need. Ask the assistant to create a valid AutoPie recipe JSON.
3. Copy the generated JSON.
4. In AutoPie, tap **Create Command** on the home screen and add the recipe JSON.

Humans and AI agents are welcome and allowed to create pull requests for AutoPie recipes in the [autopie-commands repository](https://github.com/cryptrr/autopie-commands). Contributing reusable recipes helps expand the command catalog so more functionality is ready-made for users. Follow that repository's contribution instructions and recipe format when preparing a pull request.

## Command types and triggers

| Type | When it runs | Type-specific configuration |
| --- | --- | --- |
| `SHARE` | From AutoPie, Android's share sheet, a pinned shortcut, or another app | Receives text, URLs, files, or directories |
| `FILE_OBSERVER` | After a new file in the configured directory has finished being written | `selectors`: a list of regexes matched against the filename |
| `CRON` | Periodically in the background | `cronInterval`: values such as `15m`, `30m`, or `1h` |

Android limits periodic work to a minimum interval of 15 minutes. AutoPie raises shorter cron intervals to that minimum. File observers can be disabled globally from Settings.

File observers watch direct children of an existing directory. Newly created files run after a write-close event; files moved or renamed into the directory run under their final filename. Finish writing before moving a file into a watched directory. Existing-file edits, subdirectories, names starting with `.pending`, and names containing `.conv` are ignored. Selectors match the entire filename; an invalid regex disables that observer and is logged. Each observer runs commands sequentially with up to 64 waiting files; overflow is logged and skipped. Observation is best effort while Android allows the job to run, and files arriving while it is stopped are not replayed.

The three types live together in `commands.json`. If `type` is omitted, AutoPie treats the entry as a share command.

## Command environment

AutoPie exposes inputs and extras as environment variables. Use normal shell syntax such as `"$INPUT_FILE"` or `"${QUALITY}"`.

| Variable | Value |
| --- | --- |
| `INPUT` | The raw active input. When a folder is selected, this is the selected folder path. In a multistage workflow, the previous step's exported `OUTPUT` becomes the next step's `INPUT`. |
| `INPUT_TEXT` | Shared or manually entered text, including URL input. |
| `INPUT_FILE` | A single file path or first URL. For folder input, this is the current immediate child being processed. |
| `INPUT_FILES` | Multiple file paths separated by newlines. For folder input, this contains the folder's immediate children. |
| `INPUT_FILES_ARR` | `INPUT_FILES` converted to a Bash array; use `"${INPUT_FILES_ARR[@]}"`. |
| `INPUT_URL` | A single detected HTTP(S) URL. |
| `INPUT_URLS` | All detected URLs in shared text. |
| `FILENAME` | Input filename without its parent path. |
| `FILENAME_NO_EXT` | Filename without its parent path or extension. |
| `FILE_EXT` | File extension without the leading dot. |
| `DIRECTORY` | Parent directory of the input file. |
| `HOST` | Hostname for a URL input. |
| `RAND` | A random four-digit number for collision-resistant output names. |
| `COOKIE_JAR` | Path to the Netscape-format cookie jar populated by logins in AutoPie's browser. URL-based commands can pass it to tools that support Netscape cookie files. |

Availability depends on the kind of input. Extras are exported under their configured uppercase `name` as well.

When a folder is selected, AutoPie runs the command once for each immediate child in that folder. Use `INPUT` when the command needs the selected folder itself, and `INPUT_FILE` when it needs the child currently being processed.

Examples:

| Use | Command |
| --- | --- |
| Extract audio from a video | `ffmpeg -i "$INPUT_FILE" -b:a 192K -vn "$DIRECTORY/$FILENAME_NO_EXT.mp3"` |
| Combine images horizontally | `magick "${INPUT_FILES_ARR[@]}" +append "$DIRECTORY/$FILENAME_NO_EXT-horiz-$RAND.jpeg"` |
| Run inline Python | `#@PYTHON` followed by Python source on the next line |

## Structured stdout events

A running command can send structured events to AutoPie by printing a single line to standard output. The line must begin with `#@AUTOPIE`, followed by a JSON object:

```text
#@AUTOPIE {"type":"output","value":"3 new posts"}
```

Event lines are still included in the normal command log. Malformed events and unknown event types are ignored without interrupting the command.

### Widget output

An `output` event immediately updates every home-screen widget connected to the running command:

```text
#@AUTOPIE {"type":"output","value":"3 new posts"}
#@AUTOPIE {"type":"output","value":75}
#@AUTOPIE {"type":"output","value":["First item","Second item"]}
#@AUTOPIE {"type":"output","value":{"newPosts":3,"source":"Reddit"}}
```

The JSON shape of `value` controls the widget presentation:

| `value` shape | Widget presentation |
| --- | --- |
| Number | Large centered number |
| String | Left-aligned text (PNG/BMP paths and image data URIs render as images) |
| Image object (`type: "image"` or `"bitmap"`) | Image fits the widget width, preserving aspect ratio |
| Array of strings | List |
| Object or other JSON value | Pretty-printed, syntax-highlighted JSON |

To display a PNG or BMP, export its absolute path or emit an image object:

```sh
export OUTPUT="/sdcard/Pictures/chart.png"
printf '%s\n' '#@AUTOPIE {"type":"output","value":{"type":"image","path":"/sdcard/Pictures/chart.bmp","caption":"Chart"}}'
```

Images fit the widget width with no inset, title, or Run button. Tap the image
to run its command. Proportions are preserved. If the scaled image is taller than the widget, it is
centered and clipped vertically; reducing widget height never adds side gaps.
Shorter images leave space above and below.

Image objects accept `src` or `path` and `caption` or `alt`. Widgets load readable
absolute paths, `file://` and `content://` URIs, and `data:image/png;base64,...`
or `data:image/bmp;base64,...` strings. Sources must be accessible to AutoPie;
remote URLs are not fetched by widgets. Base64 sources are limited to 4 MiB of
text and files to 8 MiB. Images are decoded off the UI thread at their original
resolution. Only images exceeding Android’s widget bitmap limit are downscaled,
preserving their proportions. The limit is `6 × screen width × screen height`
bytes (decoded ARGB pixels, not PNG file size). The launcher scales to the widget width and
centers the image, clipping excess height. Resizing updates the layout. Unreadable or invalid images display
“Unable to load image”.

The latest `output` event is retained as the command's final widget value when the command does not export an `OUTPUT` environment variable. An explicitly exported `OUTPUT` takes precedence when the command finishes.

For Python, construct the entire event and encode it once. This preserves whether `output` is a string, number, list, or dictionary:

```python
import json

output = {"newPosts": 3, "source": "Reddit"}
print("#@AUTOPIE " + json.dumps({"type": "output", "value": output}))
```

For Bash, `jq` is useful when values are dynamic:

```bash
jq -cn --arg source "Reddit" --argjson count 3 \
  '{type:"output", value:{source:$source, newPosts:$count}}' \
  | sed 's/^/#@AUTOPIE /'
```

### Notifications

Use a `notification` event to post an Android notification. This works for foreground, standalone, observer, and cron commands. Tapping the notification opens the command log.

```text
#@AUTOPIE {"type":"notification","title":"Reddit","body":"3 new posts"}
```

Both `title` and `body` are required strings. AutoPie must have Android notification permission, and the **AutoPie main** notification channel must be enabled.

To explicitly open the command output when the notification is tapped, use an `open_output` action:

```text
#@AUTOPIE {"type":"notification","title":"Reddit","body":"3 new posts","action":{"type":"open_output"}}
```

To open a web page when the notification is tapped, add an `open_url` action:

```text
#@AUTOPIE {"type":"notification","title":"Reddit","body":"3 new posts","action":{"type":"open_url","url":"https://www.reddit.com/"}}
```

Only absolute `http` and `https` URLs are supported. Missing, malformed, or unsupported actions fall back to opening the command log.

### Progress

Use a `progress` event to update the progress bar on an existing running-command notification:

```text
#@AUTOPIE {"type":"progress","value":75}
```

`value` must be a JSON number representing a percentage. AutoPie rounds fractional values and clamps the result to `0..100`. Progress updates apply to commands that already have a running notification; cron commands do not create one.

## `commands.json`

AutoPie stores user and catalog commands in a single JSON object. Each top-level key is the command's display name.

```json
{
  "Convert image to WebP": {
    "id": "local.convert-image-webp",
    "type": "SHARE",
    "path": "Pictures",
    "command": "magick \"$INPUT_FILE\" -quality \"$QUALITY\" \"$DIRECTORY/$FILENAME_NO_EXT.webp\"",
    "extras": [
      {
        "id": "quality",
        "name": "QUALITY",
        "type": "SLIDER",
        "default": "1,85,100",
        "description": "WebP quality",
        "required": true,
        "flags": ["--int"]
      }
    ]
  }
}
```

Common command fields:

| Field | Meaning |
| --- | --- |
| `id` | Stable ID used by command references and Android intents. The top-level name is used as a fallback. |
| `type` | `SHARE`, `FILE_OBSERVER`, or `CRON`. |
| `path` | Working directory, normally relative to shared storage. |
| `command` | Bash command or inline script. |
| `selectors` | Regex list for a file observer. |
| `cronInterval` | Periodic interval for a cron command. |
| `flags` | Command-level behavior flags. |
| `extras` | Inputs exported as environment variables. |
| `multiStage` / `steps` | Enables and defines a multistage workflow. |
| `version` | Installed catalog-command version used for update detection. |

The legacy `exec` field is still accepted for packaged commands, but new shell commands can normally put the complete invocation in `command`.

You can edit `commands.json` directly from **Settings → Edit Config File**. AutoPie skips individual incompatible entries instead of hiding the rest of the valid configuration.

## Multistage workflows

Set `multiStage` to `true` and provide a `steps` array. Steps execute in order in the same shell and with the same process ID, so exported variables and other shell state survive between steps.

Use a `SHARE` command for a multistage workflow. AutoPie's command hub, share sheet, shortcuts, and direct-intent runner drive the step transitions and any per-step UI.

```json
{
  "Prepare and compress audio": {
    "id": "local.prepare-compress-audio",
    "type": "SHARE",
    "multiStage": true,
    "steps": [
      {
        "id": "prepare",
        "path": "Music",
        "command": "ffmpeg -y -i \"$INPUT_FILE\" \"$DIRECTORY/$FILENAME_NO_EXT.wav\"\nexport OUTPUT=\"$DIRECTORY/$FILENAME_NO_EXT.wav\""
      },
      {
        "id": "compress",
        "path": "Music",
        "command": "ffmpeg -y -i \"$INPUT\" -b:a \"$BITRATE\" \"$DIRECTORY/$FILENAME_NO_EXT-compressed.mp3\"",
        "extras": [
          {
            "id": "bitrate",
            "name": "BITRATE",
            "type": "SELECTABLE",
            "default": "192k",
            "selectableOptions": {
              "Small (128 kbps)": "128k",
              "Balanced (192 kbps)": "192k",
              "High (320 kbps)": "320k"
            }
          }
        ]
      }
    ]
  }
}
```

Workflow behavior:

- If a step succeeds, AutoPie advances to the next step. A failed step stops the workflow.
- `export OUTPUT=...` in one step passes that value to the next step as `INPUT`. AutoPie then clears `OUTPUT`, ready for the next handoff.
- Other exported variables remain available because the shell stays alive.
- A step with visible extras pauses the workflow and shows that step's input sheet. A step without visible extras continues automatically.
- Every step may define its own `id`, `path`, `command`, `flags`, and `extras`.
- An omitted step ID falls back to its zero-based position. At runtime, step IDs are namespaced under the parent command.
- Parent command flags apply to the first step; later steps use their own flags.
- Dismissing a workflow input sheet or cancelling its process stops the persistent shell.

### Fully interactive multistage example

This image workflow has three distinct stages:

1. Inspect the shared image and generate valid controls in the live shell.
2. Pause for editing options, render an intermediate file, and pass its path forward.
3. Pause for output settings, safely choose a destination, and move the result there.

“Interactive” here means AutoPie's per-step input UI. Do not add `#@INTERACTIVE`; that header opens the Termux terminal and is only supported for regular single-stage commands.

The workflow requires ImageMagick (`pkg install imagemagick`):

```json
{
  "Interactive image workflow": {
    "id": "local.interactive-image-workflow",
    "type": "SHARE",
    "multiStage": true,
    "steps": [
      {
        "id": "inspect",
        "path": "Pictures",
        "command": "set -e\nexport ORIGINAL_WIDTH=\"$(identify -format '%w' \"$INPUT_FILE\")\"\nexport ORIGINAL_HEIGHT=\"$(identify -format '%h' \"$INPUT_FILE\")\"\nsuggested=$(( ORIGINAL_WIDTH > 1920 ? 1920 : ORIGINAL_WIDTH ))\nexport WIDTH_RANGE=\"1,$suggested,$ORIGINAL_WIDTH\"\nexport EFFECT_OPTIONS='Keep original=none,Rotate 90 degrees=rotate,Grayscale=gray'\nprintf 'Input: %sx%s\\n' \"$ORIGINAL_WIDTH\" \"$ORIGINAL_HEIGHT\""
      },
      {
        "id": "edit",
        "path": "Pictures",
        "command": "set -e\ncase \"$EFFECT\" in\n  rotate) EFFECT_ARGS=(-rotate 90) ;;\n  gray) EFFECT_ARGS=(-colorspace Gray) ;;\n  *) EFFECT_ARGS=() ;;\nesac\nQUALITY_ARGS=()\nif [[ \"$FORMAT\" != png ]]; then QUALITY_ARGS=(-quality \"$QUALITY\"); fi\nintermediate=\"$DIRECTORY/.autopie-$RAND.$FORMAT\"\nmagick \"$INPUT_FILE\" \"${EFFECT_ARGS[@]}\" -resize \"${WIDTH}x>\" \"${QUALITY_ARGS[@]}\" \"$intermediate\"\nexport GENERATED_NAME=\"$FILENAME_NO_EXT-edited.$FORMAT\"\nexport OUTPUT=\"$intermediate\"",
        "extras": [
          {
            "id": "effect",
            "name": "EFFECT",
            "type": "SELECTABLE",
            "default": "none",
            "description": "Options are generated by the inspect step.",
            "selectableOptions": {
              "From inspect step": "$$EFFECT_OPTIONS"
            }
          },
          {
            "id": "width",
            "name": "WIDTH",
            "type": "SLIDER",
            "default": "$$WIDTH_RANGE",
            "description": "Output width, capped at the original image width.",
            "flags": ["--int", "--large"]
          },
          {
            "id": "format",
            "name": "FORMAT",
            "type": "SELECTABLE",
            "default": "webp",
            "selectableOptions": {
              "WebP": "webp",
              "JPEG": "jpg",
              "PNG": "png"
            }
          },
          {
            "id": "quality",
            "name": "QUALITY",
            "type": "SLIDER",
            "default": "1,85,100",
            "description": "Lossy output quality.",
            "flags": ["--int"],
            "visibleWhen": {
              "extraId": "format",
              "notEquals": "png"
            }
          }
        ]
      },
      {
        "id": "save",
        "path": "Pictures",
        "command": "set -e\nmkdir -p \"$OUTPUT_FOLDER\"\ntarget=\"$OUTPUT_FOLDER/$FINAL_NAME\"\nif [[ \"$OVERWRITE\" != true && -e \"$target\" ]]; then\n  stem=\"${FINAL_NAME%.*}\"\n  extension=\"${FINAL_NAME##*.}\"\n  target=\"$OUTPUT_FOLDER/$stem-$RAND.$extension\"\nfi\nmv -- \"$INPUT\" \"$target\"\nexport OUTPUT=\"$target\"\nprintf 'Saved: %s\\n' \"$OUTPUT\"",
        "extras": [
          {
            "id": "output_folder",
            "name": "OUTPUT_FOLDER",
            "type": "STRING",
            "default": "Pictures/AutoPie",
            "description": "Persistent destination folder.",
            "flags": ["--internal-config"]
          },
          {
            "id": "final_name",
            "name": "FINAL_NAME",
            "type": "STRING",
            "default": "$$GENERATED_NAME",
            "description": "Generated by the edit step.",
            "required": true,
            "flags": ["--large"]
          },
          {
            "id": "overwrite",
            "name": "OVERWRITE",
            "type": "BOOLEAN",
            "defaultBoolean": false,
            "description": "Replace an existing file with the same name."
          }
        ]
      }
    ]
  }
}
```

The important handoffs are:

- `inspect` exports `EFFECT_OPTIONS` and `WIDTH_RANGE`; AutoPie resolves the `$$...` defaults when it opens the `edit` step.
- `edit` exports the intermediate path as `OUTPUT`; AutoPie exposes it to `save` as `INPUT`.
- `edit` also exports `GENERATED_NAME`, which becomes the editable `FINAL_NAME` default.
- `QUALITY` is only visible for lossy formats because its rule watches the `format` extra by ID.
- `OUTPUT_FOLDER` is an internal config value. It is available to the command but stays collapsed after setup; users can reveal internal inputs from the step sheet when they need to change it.
- The final step quotes every path and adds `$RAND` instead of overwriting a collision unless `OVERWRITE` is enabled.

### Reuse an installed command as a step

A step can contain `commandId` instead of repeating a command:

```json
{
  "Reuse installed commands": {
    "id": "local.reuse-demo",
    "type": "SHARE",
    "multiStage": true,
    "steps": [
      { "commandId": "namespace.first-command" },
      { "commandId": "namespace.second-command" }
    ]
  }
}
```

`commandId` must exactly match the stable ID of an installed share command. AutoPie resolves that command's `path`, `command`, `flags`, and `extras` before the workflow starts. A missing reference fails the workflow with a clear error instead of running a partial pipeline.

## Extras and custom command UIs

An extra becomes an environment variable. For example, an extra named `QUALITY` is available as `$QUALITY` in the command.

| Extra type | UI and exported value |
| --- | --- |
| `STRING` | Text input; can also become multiline, a password, file picker, or folder picker. |
| `TEXT` | Accepted as a multiline string alias. New commands are saved as `STRING` with `--multiline`. |
| `BOOLEAN` | `true` or `false`. |
| `SELECTABLE` | One value from a label-to-value map. |
| `SELECTABLE_FLAT` | One value from an always-visible vertical list. |
| `BUTTON` | One value from a responsive grid of buttons. Useful with `--realtime` for remote controls. |
| `MULTI_SELECTABLE` | Multiple values joined with newlines. |
| `MULTI_SELECTABLE_FLAT` | Multiple values from an always-visible vertical list, joined with newlines. |
| `FLAG` | Exports its `default` value when checked, otherwise an empty string. |
| `SLIDER` | Numeric value. Configure `default` as `minimum,initial,maximum`. |

Useful extra fields:

| Field | Meaning |
| --- | --- |
| `id` | Stable identifier used by visibility rules and saved values. |
| `name` | Environment-variable name. Uppercase shell names are recommended. |
| `default` | Initial/exported value. |
| `defaultBoolean` | Initial value for a boolean extra. |
| `required` | Makes an empty string extra open the input sheet instead of being skipped by a quick run. |
| `description` | Help text shown below the input. |
| `selectableOptions` | Object of display labels to exported values. A legacy string array is also accepted. |
| `flags` | Input behavior such as secrets, pickers, layout, integer sliders, or realtime runs. |
| `visibleWhen` | Condition that controls whether the input is shown. |

Extra flags:

| Flag | Behavior |
| --- | --- |
| `--password` / `--secret` | Masks the input and stores its value in AutoPie's private encrypted preferences instead of writing it into `commands.json`. |
| `--internal-config` | Treats the value as persistent setup rather than an input that must be shown on every run. |
| `--hidden` | Hides an extra when the sheet opens. Tap the arrow beside the command title to reveal hidden and internal configuration extras. Shell-backed values resolve when revealed. |
| `--file-picker` | Adds a single-file picker to a string input. Names ending in `FILE` also get this behavior. |
| `--multi-file-picker` | Adds a multi-file picker. Names ending in `FILES` also get this behavior. |
| `--folder-picker` | Adds a folder picker that exports an absolute path. Names ending in `FOLDER` also get this behavior. |
| `--mime-type=audio/*` | Restricts a file picker; the default is `*/*`. |
| `--int` | Makes a slider use integer values. |
| `--large` | Forces the input to use the full available row width. |
| `--multiline` | Renders a `STRING` as a full-width multiline text field. Older clients ignore it and fall back to a single-line field. |
| `--read-only` | Lets users view a `STRING` or `TEXT` extra without editing it. Shell-backed values still refresh. |
| `--copy-button` | Adds a button that copies the current value of a regular `STRING` or `TEXT` extra to the clipboard. |
| `--realtime` | Re-runs the current command when this extra changes. |

For a remote control, combine `BUTTON` with `--realtime`. Every press is dispatched,
including repeated presses of the same button:

```json
{
  "id": "remote_action",
  "name": "REMOTE_ACTION",
  "type": "BUTTON",
  "default": "volume_up",
  "flags": ["--realtime"],
  "selectableOptions": {
    "Power": "power",
    "Vol −": "volume_down",
    "Vol +": "volume_up",
    "Mute": "mute"
  }
}
```

`STRING` and `TEXT` extras ending in `FILE`, `FILES`, or `FOLDER` are resolved to usable paths when relative values are supplied.

### Conditional extras

Use `visibleWhen` to build dependent forms. A simple rule references another extra by `extraId`:

```json
{
  "id": "custom_path",
  "name": "CUSTOM_PATH",
  "type": "STRING",
  "default": "",
  "required": false,
  "visibleWhen": {
    "extraId": "destination",
    "equals": "custom"
  }
}
```

Supported conditions are `equals`, `notEquals`, `startsWith`, `endsWith`, `contains`, `matches` (regex), `gt`, `gte`, `lt`, `lte`, `oneOf`, `exists`, and `isEmpty`. Compose rules with `all`, `or`/`any`, and `not`.

### Values generated by an earlier step

For `STRING`, `TEXT`, `BOOLEAN`, `SELECTABLE`, `SELECTABLE_FLAT`, `BUTTON`, `MULTI_SELECTABLE`, `MULTI_SELECTABLE_FLAT`, and `SLIDER` inputs, a default or sole selectable value in the form `$$VARIABLE_NAME` is read from the workflow's live shell. This is useful when an earlier step discovers the valid choices or slider range.

For example, a preparation step can run:

```sh
export AUDIO_FORMATS='MP3=mp3,Opus=opus,FLAC=flac'
export VOLUME_RANGE='0,50,100'
```

Then a later selectable can use `{"From previous step": "$$AUDIO_FORMATS"}`, or a slider can set `"default": "$$VOLUME_RANGE"`.

### Realtime commands

Add `--realtime` to a command's top-level `flags` to open its extras sheet on tap from the share sheet, even if all required inputs are already set. The command runs when the sheet opens and reruns when inputs change. The sheet hides **RUN**. To make only selected fields realtime, put the flag on those extras and open the sheet. **RUN** remains available, and a realtime `BUTTON` runs on each press. AutoPie briefly debounces ordinary input changes, suppresses run notifications, and reuses the live shell while the sheet stays open.

For a multistage workflow, put `--realtime` in the relevant step's `flags` to enable automatic runs and hide **RUN** for that step. A top-level flag applies to the first step. Step flags also apply when using `commandId`, alongside the referenced command's flags:

```json
"steps": [
  { "commandId": "namespace.prepare" },
  { "commandId": "namespace.controls", "flags": ["--realtime"] }
]
```

Realtime fields are reactive within the current step. Editing one runs the step's script, which can recalculate shell variables used by other realtime fields. After each run, AutoPie rereads their `$$VARIABLE_NAME` defaults and shell-backed choices. A command-level or step-level flag enables this refresh for all shell-backed extras in that sheet. With extra-level flags, mark both the editable input and any dependent fields you want to refresh.

This recipe updates a read-only total as you change the quantity:

```json
{
  "Calculate total": {
    "type": "SHARE",
    "flags": ["--realtime"],
    "command": "export CALCULATED_TOTAL=$((QUANTITY * 5))",
    "extras": [
      {
        "id": "quantity",
        "name": "QUANTITY",
        "type": "SLIDER",
        "default": "1,2,10",
        "flags": ["--int"]
      },
      {
        "id": "total",
        "name": "TOTAL",
        "type": "STRING",
        "default": "$$CALCULATED_TOTAL",
        "flags": ["--read-only", "--copy-button"]
      }
    ]
  }
}
```

When you edit a field with a `$$VARIABLE_NAME` default, AutoPie writes the edit to that shell variable before the next realtime run. For sliders, this updates the selected value within the range. Newer edits take priority over earlier runs, and refreshing the fields does not trigger another run.

## Command and script flags

Command-level flags:

| Flag | Behavior |
| --- | --- |
| `--show-loading-screen` | Opens AutoPie's loading screen while the command runs. |
| `--show-loading-screen-small` | Opens a compact loading bottom sheet while the command runs. |
| `--realtime` | Re-runs as inputs change in the extras sheet. |

### Launch activities from a command

Android can block activity launches from background apps. A script can use `am start` to open a browser, another app, or AutoPie's output viewer while AutoPie has a visible window. If a foreground command would otherwise close its UI before the launch, add `"flags": ["--show-loading-screen-small"]` to show a compact loading sheet, or use `--show-loading-screen` for a full-screen loading view. [Android activity launch restrictions](https://developer.android.com/guide/components/activities/secure-bal)

A visible multistage wizard already provides the window for the launch. Steps that run automatically can run with the input sheet closed, so visibility depends on what AutoPie is showing when the script calls `am start`.

For a background trigger such as a cron job or file observer, use a [notification action](#notifications) if you want the user to open a result or URL by tapping the notification.

### Script headers

Script headers must appear at the beginning of `command`; multiple headers can be combined:

| Header | Behavior |
| --- | --- |
| `#@PYTHON` | Treats the remaining command body as inline Python. |
| `#@INTERACTIVE` | Opens a regular single-stage command in the interactive Termux shell. This is also available as **Debug Mode** in command details. |
| `#@OPEN_LOGS` | Opens the live output viewer when execution starts. |
| `#@SHELL` | Explicitly labels the command as shell code for command grouping and display. |
| `//@BROWSER` | Makes the command available in AutoPie's browser and runs the remaining body as JavaScript in the current page. |

Example:

```python
#@PYTHON
#@OPEN_LOGS
import os

print(f"Received: {os.environ.get('INPUT', '')}")
```

Interactive mode is for single-stage commands; multistage workflows use their own persistent background shell.

## Browser commands and cookies

Open **Settings → Browser** to use `BrowserActivity`, AutoPie's built-in browser. Commands whose script begins with `//@BROWSER` appear in the browser's command menu. Their Greasemonkey-style JavaScript runs in the context of the currently loaded page, so it can read and modify the DOM:

```js
//@BROWSER
document.querySelectorAll("video").length
```

Logging in to a service through the AutoPie browser synchronizes its cookies to `COOKIE_JAR`, a Netscape-format cookie file. URL-based shell commands can reuse the authenticated browser session with tools that accept this format, for example:

```sh
curl --cookie "$COOKIE_JAR" "$INPUT_URL"
```

Treat the cookie jar as sensitive because it may contain active login sessions.

## Command catalog and packages

The **Commands** catalog is backed by [autopie-commands](https://github.com/cryptrr/autopie-commands). You can search by name, ID, summary, or tag; read a command's README and changelog; install it; and update it when a newer catalog version is available. A catalog command can declare Termux and Python dependencies and may also include a custom install script:

```yaml
install:
  installerVersion: "2.1.0"
  dependencies:
    pkg: [ffmpeg]
    pip: [yt-dlp]
  script: install.sh
```

AutoPie checks the embedded Termux environment before installation and installs only missing `pkg` dependencies, followed by missing `pip` dependencies. The current client accepts `script` for manifest compatibility and retains `installerVersion`, but does not download or execute `install.script`. If no dependencies are missing, AutoPie does not open a Termux installation session.

A manifest can declare inclusive AutoPie version bounds. Set `autopieMaxVersion: null` to allow any version at or above the minimum, with no upper bound:

```yaml
compatibility:
  autopieMinVersion: "0.19.0-beta"
  autopieMaxVersion: null
```

The catalog command's details show a warning if your installed AutoPie version falls outside the declared bounds.

The embedded terminal is still the fastest way to install arbitrary tools:

```sh
pkg update
pkg install ffmpeg imagemagick
pip install yt-dlp
```

The bootstrap already contains Python, pip, binutils, OpenSSH, and sshpass.

## Run AutoPie commands from another app

Other apps can open AutoPie's command dialog with an explicit intent. The user is always shown AutoPie's UI before an external app can run a command.

```kt
@Composable
fun RunAutoPieCommandButton() {
    val context = LocalContext.current

    val intent = Intent(Intent.ACTION_MAIN).apply {
        component = ComponentName(
            "com.autopi",
            "com.autopi.DirectCommandActivity"
        )
        putExtra("commandId", "autopie.yt-dlp-downloader")
        putExtra("input", "https://example.com/video")
        putExtra("async", true)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    Button(onClick = {
        runCatching { context.startActivity(intent) }
            .onFailure { Log.e("AutoPie", "Unable to open AutoPie", it) }
    }) {
        Text("Run with AutoPie")
    }
}
```

Intent extras:

| Extra | Meaning |
| --- | --- |
| `commandId` | Required command ID or display name. |
| `input` | Optional text or URL input. |
| `async` | Defaults to `true`. A regular command can return as soon as it starts; `false` waits for completion. Multistage workflows return after their final step. |
| `processId` | Optional non-negative process ID supplied by the caller. |

When launched for a result, AutoPie returns `status` (`running`, `ok`, or `failed`), `processId`, and a `logFile` content URI. Use Android's Activity Result API and grant/read URI access as appropriate for your app.

You can also open a command's details in AutoPie and choose **Add to Home Screen** to create a launcher shortcut without writing any Android code.

## File observer example

The following kind of observer can automatically convert every new screenshot to WebP. Set the observer directory to your screenshots folder and use a selector such as `^.*\.png$`.

<div style="display:flex; flex-direction:row; width:100%; justify-content:center; align-items:center">
<img src="https://github.com/user-attachments/assets/af5a7cb2-0953-4886-97fb-d64a06289677" alt="AutoPie file observer example command" style="width:55%; height:auto">
</div>

## Configuration, logs, and troubleshooting

Settings → Restore From Backup restores `commands.json` and checks the current catalog
for dependencies of restored command IDs and workflow references. Review the missing
Termux and Python packages, then choose **Install missing packages**. Installation
opens a Termux foreground-service session with live output and a final summary.
You can leave Settings while it runs and fix failures in the terminal or check again
afterward. Only one restore installation can run at a time. Matching catalog commands
are fully replaced with the latest YAML definitions, including inputs and defaults.
Dependencies come from those same recipes. Local commands and commands whose recipes
cannot be fetched retain their restored definitions. Recipe installation scripts are not executed.
Custom or unknown commands and unavailable recipes are listed for follow-up. Offline
checks and partial installations can be retried from **Update commands / retry packages**
in Settings. Dependency repair uses current recipes and does not restore secrets,
custom executables, or missing referenced command definitions.

AutoPie can store `AutoSec` in either shared external storage or its private app-data home. Change the location in **Settings → AutoPie Config Path**; AutoPie moves the directory when possible. External storage survives an uninstall but is less private. App-data storage is more private but is normally removed with the app.

Important files and directories inside `AutoSec` include:

- `commands.json` — all share, observer, cron, and multistage command definitions.
- `bin/` — packaged command executables.
- `logs/autopie.log` — optional application file log.

Useful Settings actions include opening the Termux terminal, editing `commands.json` in `nano`, enabling file logging, opening logs with `less`, turning file observers on or off, and clearing the packaged-command cache.

Enable **Show only my tags** in Settings to hide automatic tags in the command list and share picker.

Troubleshooting:

- If the command list is empty, open Settings and verify the active config path and `commands.json`.
- If `commands.json` is missing or the initial config is unusable, move the current `AutoSec` directory somewhere safe and reopen AutoPie so it can initialize a fresh one. Restore custom entries after comparing the files.
- AutoPie does not overwrite an existing `AutoSec` directory during app updates, which protects custom commands but can leave bundled package data behind. See [README-updates.md](README-updates.md) before replacing package data.
- Enable **File Logger** and inspect `AutoSec/logs/autopie.log` when a service, observer, or scheduled command does not start.
- Each command also has a **History** view, and process notifications link to command output logs.
- Android battery restrictions can delay cron commands and stop long-running background work; disable battery optimization if necessary.

## Build from source

AutoPie requires JDK 17–23 (JDK 21 recommended) and an Android SDK.
Select a compatible Gradle JDK in Android Studio; Gradle 8.13 cannot run on JDK 25. Open the project in Android Studio for normal development builds, or use the included scripts to prepare the patched Termux modules and bootstrap.

To clone the pinned official Termux source, apply AutoPie's patches, prepare the embedded bootstrap, and build a debug APK:

```sh
./build_with_termux.sh
```

Pass Gradle tasks to make another build, for example:

```sh
./build_with_termux.sh :app:assembleRelease
```

Local preparation and release CI use Termux commit
`401bbe54b8f4e68302b1ff70678015a24628fb1d`. Set `TERMUX_REF` to override it
with another upstream tag or commit. See [README-dependencies.md](README-dependencies.md)
for the toolchain baseline and dependency validation commands.

The build script downloads Termux's pinned bootstrap, injects AutoPie's required packages from the Termux repository, rewrites package paths for `com.autopi`, and writes `app/src/main/assets/bootstrap-aarch64.zip`.

For individual preparation stages:

```sh
./scripts/prepare-termux-app.sh
./scripts/prepare-termux-bootstrap.sh
```

To build the bootstrap entirely from source with the native `termux-generator` pipeline, run the following on a compatible Ubuntu x86_64 host:

```sh
./build_from_source.sh
```

It installs the generated archive at `app/src/main/assets/bootstrap-aarch64.zip`; afterward, build normally in Android Studio or with Gradle.

## Support

- [GitHub issues](https://github.com/cryptrr/AutoPie/issues)
- [Discord](https://discord.gg/BamSSN3TP)

## Thanks

- [Jared Rummler](https://github.com/jaredrummler)
- [Termux](https://github.com/termux)

AutoPie is licensed under the [Apache License 2.0](LICENSE).

## Git hooks

Enable the repository's Git hooks once after cloning:

```shell
git config core.hooksPath .githooks
```

The pre-push hook cancels a push when the release build type in
`app/build.gradle.kts` explicitly uses the debug signing configuration.

### Output viewer

Command history includes **OPEN OUTPUT** beside the existing log action. The viewer
presents the command's captured `OUTPUT` value independently from stdout/stderr.
Text and JSON strings appear as selectable text, numbers as large values, arrays
as lists, and other JSON as formatted text. HTTP(S) URLs in text are clickable.

Use typed JSON objects for richer output (objects can be nested in arrays or lists):

```sh
OUTPUT='{"type":"list","title":"Results","items":[
  "Completed 3 tasks",
  42,
  {"type":"image","path":"/sdcard/Pictures/result.png","caption":"Result preview"},
  {"type":"link","text":"View details","url":"https://example.com/results"}
]}'
```

Supported objects:

- `{"type":"text","text":"Hello"}`
- `{"type":"image","src":"https://example.com/image.png","alt":"Preview"}`
  (`path` is an alias for `src`; `caption` is an alias for `alt`). Sources may be
  absolute file paths, `file://`, readable `content://` URIs, or image URLs.
- `{"type":"link","text":"Open","url":"https://example.com"}`
- `{"type":"list","title":"Results","items":[...]}` (`column` is also accepted).

Unknown or incomplete typed objects fall back to formatted JSON. Local images
must be readable by AutoPie; a path alone does not grant access to another app's
private files. Missing output files and image loading failures display a message.

From Android code, launch `OutputPresentationActivity.createIntent(context,
output, title)` or `OutputPresentationActivity.fileIntent(context, file, title)`.
The activity also accepts string extras `output`, `outputFile`, and `commandName`,
or `Intent.EXTRA_TEXT`. Direct text takes precedence over a file. For example:

```sh
am start -n "$OUTPUT_ACTIVITY" \
  --es output "$OUTPUT" --es commandName "QR Code Generator"
```

For commands that launch the viewer directly, see [when a loading screen is useful](#launch-activities-from-a-command).

AutoPie supplies `OUTPUT_ACTIVITY` alongside `LOADING_ACTIVITY` in
command environments. It contains the full component name for the current app
package, so commands do not need to derive or hardcode it. For large output, pass
`--es outputFile /absolute/path/to/output.json` to avoid Intent size limits.

Structured notification events can open the output viewer directly when tapped:

```text
#@AUTOPIE {"type":"notification","title":"Results","body":"Tap to view","action":{"type":"open_output","value":{"type":"list","items":[42,{"type":"link","text":"Details","url":"https://example.com"}]}}}
```

`action.value` accepts the same values as an `output` event, including image and
list presentation objects. Omit `value` to use the latest preceding structured
`output` event; if none exists, the viewer reads the run's captured OUTPUT file.
The action changes the notification's main tap destination; it does not add a
button. When event output is available, each notification saves a snapshot in the
app cache so later output events do not change its content. Cache cleanup can
remove these snapshots, just as it can remove command logs.
