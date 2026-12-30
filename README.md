[![Nut Cloud — Your spare phone. Your coding cloud.](docs/media/cover.png)](https://x-does.github.io/nut_cloud/)

<div align="center">

**[↓ Download Android APK](https://github.com/x-does/nut_cloud/releases/latest/download/nut-cloud.apk)** · [Website](https://x-does.github.io/nut_cloud/) · [Setup guide](docs/guide.md) · [Release notes & checksum](https://github.com/x-does/nut_cloud/releases/latest)

Android 8+ · ARM64 or x86-64 · 3 GiB free (4 recommended) · Experimental

</div>

## Build your own coding cloud

No spare computer or budget for a server? Put an Android phone you already own to work. **Nut Cloud** runs a Linux workspace and coding agents on the phone. Manage them in **T3 Code** from a browser and use **Tailscale** to reach the phone from your other devices.

The phone runs the tools and holds your projects. Bring your own AI provider account; model usage may cost money.

### From APK to first project

1. **Install** the [APK](https://github.com/x-does/nut_cloud/releases/latest/download/nut-cloud.apk), connect to Wi-Fi and plug in the phone. No root or Termux setup required.
2. **Tap Set up & start worker.** Nut Cloud installs Debian, T3 Code, OpenCode, Codex and Claude Code. T3 opens in your browser and pairs automatically.
3. **Sign in** to a supported agent in T3 and open a project. For another device, follow [remote setup](docs/guide.md#remote-access).

| Start an installed worker | Serve a website from the phone |
| :---: | :---: |
| ![Start worker, wait for T3, then choose an agent in the browser](docs/media/worker.gif) | ![Start BusyBox, open the local address and view the page](docs/media/server.gif) |

[Worker screenshot](docs/media/ready.png) · [T3 onboarding](docs/media/t3.png) · [Container controls](docs/media/containers.png)

**Before you install:** Back up projects before replacing a debug build. Android may require uninstalling it, which deletes local data. Only run trusted code and images: PRoot shares the app’s permissions and network. Android can stop background work.

[Build from source](docs/guide.md#build-and-verify) · [Docker Hub images](docs/guide.md#local-oci-containers) · [Runtime & licenses](docs/runtime.md) · [Report a problem](https://github.com/x-does/nut_cloud/issues)
