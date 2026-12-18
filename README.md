# Whisper AI: Voice to Chatbox for RuneLite

Push-to-talk speech to text for [RuneLite](https://runelite.net). Hold a key, speak, release, and your words appear in the OSRS chatbox. **You press Enter yourself.** The plugin never sends anything on your behalf.

Speech is transcribed locally by [faster-whisper](https://github.com/SYSTRAN/faster-whisper). Audio never leaves your computer, and there are no API keys or fees.

> **Status:** personal, experimental project. Not on the RuneLite Plugin Hub, and not affiliated with or endorsed by Jagex or RuneLite.

> **Tested on:** this has mainly been tested on **Ubuntu Linux with an NVIDIA GPU**. The Windows launcher, CPU-only setups, and macOS are untested or lightly tested and may need adjustments.

## How it works

```
Hold hotkey -> plugin records mic -> release -> WAV sent to local Whisper server
-> text returned -> text placed in chatbox -> you review it and press Enter
```

Two parts run side by side:

1. **Whisper server** (`whisper_server.py`): a small Python HTTP server bound to `127.0.0.1` only. It loads a Whisper model once and transcribes each recording.
2. **RuneLite plugin** (`push-to-talk-trash/`): handles the hotkey, records the microphone, calls the server, and fills the chatbox.

## Repository layout

```
whisper-ai/
├── whisper_server.py          Local Whisper transcription server
├── requirements.txt           Python dependencies (GPU build)
├── start_whisper.sh           One-step launcher for Linux (NVIDIA GPU)
├── start_whisper_win.bat      One-step launcher for Windows (NVIDIA GPU)
└── push-to-talk-trash/        RuneLite plugin (Gradle project)
    └── src/main/java/com/example/
        ├── ExamplePlugin.java Hotkey, recording, chatbox logic
        └── ExampleConfig.java Settings: hotkey and server URL
```

## Features

- Push-to-talk with a configurable hotkey (default `F9`)
- Local, offline transcription with Whisper (`small.en` by default)
- Sound cues: one tone when listening starts, one when recording stops, and one when the text is ready
- Private chat notices only you can see: "Listening...", "Transcribing...", "Transcription ready. Press Enter to send."
- A game-vocabulary hint so Whisper hears terms like "zulrah" or "scimitar" more reliably (edit `PROMPT` in `whisper_server.py`)
- Trailing full stops are stripped, since they look odd in chat
- Never presses Enter, clicks, or performs game actions

## Requirements

> Mainly tested on Ubuntu with an NVIDIA GPU. Other setups may work but are not verified.


- **JDK 11 or newer** and git
- **Python 3.12** (what the Windows launcher requests; newer versions may lack wheels for some packages)
- A working microphone set as the system default input
- **NVIDIA GPU with a current driver** for the provided launch scripts (see the CPU option below if you do not have one)

## Setup

### 1. Start the Whisper server

**Linux (NVIDIA GPU):**

```
chmod +x start_whisper.sh
./start_whisper.sh
```

**Windows (NVIDIA GPU):** double-click `start_whisper_win.bat`.

Both scripts create a virtual environment (`whisper-venv`), install `requirements.txt`, point the loader at the pip-installed CUDA libraries, and start the server with `small.en cuda float32`. The first run downloads the model, which can take a few minutes. Wait for:

```
Ready on http://127.0.0.1:8765/transcribe
```

Leave that window open while you play.

**No NVIDIA GPU? Run on CPU instead.** The pinned CUDA packages in `requirements.txt` are not needed, and may fail to install on macOS:

```
python3 -m venv whisper-venv
source whisper-venv/bin/activate       # Windows: whisper-venv\Scripts\activate
pip install faster-whisper
python whisper_server.py               # small.en on CPU (int8)
python whisper_server.py base.en       # lighter and faster
```

**Server arguments:** `python whisper_server.py [model] [device] [compute_type]`

| Example | Effect |
|---|---|
| `python whisper_server.py` | `small.en`, CPU, `int8` |
| `python whisper_server.py small.en cuda float32` | NVIDIA GPU, safest compute type |
| `python whisper_server.py small.en cuda int8_float16` | GPU, lower memory, if your card supports it |

### 2. Run RuneLite with the plugin

```
cd push-to-talk-trash
./gradlew runClient                    # Windows: gradlew.bat runClient
```

This starts RuneLite in developer mode with the plugin loaded. Open the plugin list (wrench icon), find **Voice to Chatbox (quick trash talk)**, and switch it on.

Other Gradle tasks in the project:

| Task | What it does |
|---|---|
| `runClient` | Runs the dev client with the plugin |
| `run` | Same, with `--developer-mode --debug` |
| `pluginJar` | Builds a plugin-only jar in `build/libs/` |
| `shadowJar` | Builds one runnable jar that bundles the client |

## Logging in with a Jagex Account

The developer client cannot use the Jagex Launcher directly. One-time workaround:

1. Add the launch argument `--insecure-write-credentials` to RuneLite in your launcher.
2. Start RuneLite from the launcher, log in, then close it. This writes `~/.runelite/credentials.properties`.
3. Run `./gradlew runClient`. The dev client reads that file.
4. When you are done, remove the argument and **delete the file**.

`credentials.properties` holds your session token in plain text. Never share it, post it, or commit it to git.

## Usage

1. Make sure the Whisper server is running.
2. Click into the game window, then into the chatbox.
3. Hold the hotkey, wait for the start tone, and speak.
4. Release the key. After a moment the text appears in the chatbox.
5. Read it, fix anything wrong, and press Enter yourself.

OSRS chat holds 80 characters, so longer transcriptions are cut at 80.

## Configuration

Plugin settings (cog icon in the plugin list):

| Setting | Default | Description |
|---|---|---|
| Push-to-talk key | `F9` | Hold to record, release to transcribe. Change it if the game or another plugin uses it. |
| Whisper server URL | `http://127.0.0.1:8765/transcribe` | Address of the local server. |

Server tuning in `whisper_server.py`:

| Setting | Where | Notes |
|---|---|---|
| Vocabulary hint | `PROMPT` | Add words you use often, such as boss or item names. |
| Speed vs accuracy | `beam_size` | `1` is fastest. `3` is a bit more accurate and slower. |
| Port | `PORT` | If you change it, update the URL in the plugin settings. |

## Troubleshooting

| Problem | Likely cause and fix |
|---|---|
| "Voice failed. Is the Whisper server running?" | The server is not running, or the URL setting does not match. |
| Nothing happens on key press | The key may be taken by the game or another plugin. Choose another in the settings. |
| `float16` is not supported | Start with `float32` or `int8_float16`, or use the CPU option. |
| `libcublas` / `cudnn` errors on Linux | The launcher sets `LD_LIBRARY_PATH` for the pip-installed CUDA libraries. Run via `start_whisper.sh`, not `python whisper_server.py` directly. |
| `pip install` fails on the NVIDIA packages | You are likely on macOS or a machine without CUDA support. Use the CPU setup above. |
| Download seems stuck on first start | Model downloads can take minutes. Check that `~/.cache/huggingface` keeps growing. |
| Wrong or missing words | Use a close mic or a headset, avoid speakers (they leak into the mic), and try `beam_size = 3`. |
| `cannot find symbol` when building | Your RuneLite API version may name things differently (`setVarcStrValue`, `ScriptID.CHAT_PROMPT_INIT`, `Keybind`). |
| Login fails in the dev client | The saved session expired. Repeat the credentials steps above. |

## Rules and safety
- Plugins loaded in the developer client are not reviewed by anyone. **Use at your own risk**, preferably on an alt account first. This project cannot promise your account is safe.
- Not exactly sure if its rule breaking :(


## Credits

- [RuneLite](https://github.com/runelite/runelite) and its [example plugin template](https://github.com/runelite/example-plugin)
- [faster-whisper](https://github.com/SYSTRAN/faster-whisper) and OpenAI's [Whisper](https://github.com/openai/whisper)
