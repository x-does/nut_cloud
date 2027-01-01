[![Nut Cloud — Your spare Android. Your agentic device.](docs/media/cover.png)](https://x-does.github.io/nut_cloud/)

<div align="center">

**[↓ Download Android APK](https://github.com/x-does/nut_cloud/releases/latest/download/nut-cloud.apk)** · [Website](https://x-does.github.io/nut_cloud/) · [Setup guide](docs/guide.md) · [Release notes & checksum](https://github.com/x-does/nut_cloud/releases/latest)

Android 8+ · ARM64 or x86-64 · 3 GiB free (4 recommended) · Experimental

</div>

## Nut Cloud

Turn a spare Android phone into your own agentic device. Run AI coding agents with T3 Code, and start building directly on your old Android.

The phone runs a Linux workspace, stores your projects and opens T3 Code in your browser. You can start with just the phone, Wi-Fi and a charger. No root, Termux app or separate computer required. Your model provider may receive your prompts and code, require sign-in or charge for usage.

## From APK to first prompt

1. **[Install the APK](docs/guide.md#install-the-apk).** Open `nut-cloud.apk` from Downloads. If Android asks, temporarily allow installs from that browser. Tap **Install → Open**.
2. **[Start the worker](docs/guide.md#start-a-worker).** Tap **Set up & start worker**. Keep the phone powered while Nut Cloud installs Debian, T3 Code, OpenCode, Codex and Claude Code. T3 opens in your browser.
3. **[Enable OpenCode](docs/guide.md#send-your-first-prompt).** In T3, tap **Add more agents → OpenCode → Turn on**. Once it says **Ready**, tap **Start → Start without a project**. Pick a model and send a prompt.

| Install on Android | Set up T3 Code | Start with OpenCode |
| :---: | :---: | :---: |
| [![Download the APK, allow the browser to install it and open Nut Cloud](docs/media/install.gif)](docs/media/install.gif) | [![Start setup and follow the Linux and agent installation log](docs/media/setup.gif)](docs/media/setup.gif) | [![Turn on OpenCode in T3, select a model and send a prompt](docs/media/opencode.gif)](docs/media/opencode.gif) |

Tap a GIF to enlarge it, or follow the [written installation guide](docs/guide.md). The slides show v0.4.0 on an Android 15 emulator with waits shortened.

**Try this first:** “Create a one-page habit tracker in `index.html`. Use plain HTML, CSS and JavaScript. Show me how to preview it on this phone.”

### Keep building

- [Restart your workspace and back up projects](docs/guide.md#restart-and-update)
- [Serve a local website](docs/guide.md#local-oci-containers) or [connect another device](docs/guide.md#remote-access)
- [Fix installation and pairing problems](docs/guide.md#troubleshooting)

**Before you install:** Back up projects before replacing a debug build. Android may require uninstalling it, which deletes local data. Only run trusted code and images: PRoot shares the app’s permissions and network. Android can stop background work.

[Build from source](docs/guide.md#build-and-verify) · [Docker Hub images](docs/guide.md#local-oci-containers) · [Runtime & licenses](docs/runtime.md) · [Report a problem](https://github.com/x-does/nut_cloud/issues)
