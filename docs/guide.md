# Nut Cloud installation and setup guide

[Home](https://x-does.github.io/nut_cloud/) · [Download APK](https://github.com/x-does/nut_cloud/releases/latest/download/nut-cloud.apk)

Turn a spare Android phone into your own agentic device. Run AI coding agents with T3 Code, and start building directly on your old Android.

[Install](#install-the-apk) · [Start the worker](#start-a-worker) · [Send a prompt](#send-your-first-prompt) · [Update](#restart-and-update) · [Troubleshooting](#troubleshooting)

## Install the APK

Use a **64-bit ARM64 or x86-64 Android 8+** device with at least **3 GiB free** (4 GiB or more recommended). Connect to Wi-Fi and plug in the phone. The slides show v0.4.0 on an Android 15 emulator. Button names can vary by Android version and browser.

1. Open the [official GitHub release](https://github.com/x-does/nut_cloud/releases/latest) on your phone. Under **Assets**, tap **nut-cloud.apk**. The `.sha256` file is the checksum. If your browser flags the download, check the repository and filename before continuing.
2. Open the downloaded APK from the notification or **Downloads**. If prompted, tap **Settings → Allow from this source** for the browser or file manager that opened it. Return to the installer.
3. Confirm the app is **Nut Cloud**, then tap **Install → Open**. If you enabled the permission, search Android Settings for **Install unknown apps**, select that same browser or file manager and switch it off again.

![Download Nut Cloud, allow the installer temporarily and open the app](media/install.gif)

## Start a worker

1. In Nut Cloud, tap **Set up & start worker** for local use. The worker runs your Linux workspace and T3 Code on the phone.
2. Select **Show setup details**. Debian unpacks first, followed by Linux packages, T3 Code, Codex, OpenCode and Claude Code. First setup can take tens of minutes. The GIF skips the waits.
3. Keep Nut Cloud in the foreground until **T3 ready**. T3 opens in the default browser and pairs automatically. If it stays in Nut Cloud, tap **Open T3 Code**.

![Follow the setup log from preparing Debian to T3 ready](media/setup.gif)

**If you see a pairing form:** Paste the one-time token Nut Cloud copied and tap **Continue**. **Copy new pairing token** issues another token valid for five minutes. Keep links, clipboard contents and QR codes private. They grant access to your worker.

## Send your first prompt

1. On T3’s agent setup screen, expand **Add more agents**. Tap **Turn on** next to **OpenCode** and wait for **Ready**. If you already finished onboarding, check **Settings → Providers**.
2. Tap **Start**, then **Start without a project** to try a new thread. Choose **Add project** instead to work in an existing folder. Review the agent’s file and command permissions before sending anything.
3. Tap the model name below the message box. Choose an available model. Some OpenCode models are marked **Free**; availability and quotas change. Other providers may need sign-in and charge for usage. Nut Cloud includes no subscription. The model service may receive your prompts and code.
4. Enter a prompt and tap the send arrow. Try the example below. Check the reply and review any files the agent changed.

> Create a one-page habit tracker in `index.html` using plain HTML, CSS and JavaScript. Save entries in local storage. Tell me the file path and how to preview it on this phone.

![Enable OpenCode, wait for Ready, open a thread and choose a model](media/opencode.gif)

**Preview your work:** In the T3 terminal, change to the directory containing only the files you want to serve. Run `python3 -m http.server 8091 --bind 127.0.0.1`, leave it running and open `http://127.0.0.1:8091/` in another browser tab. Press Ctrl+C in the terminal to stop it. Other apps on the phone may reach this address.

## Restart and update

Tap **Start worker** on later launches to reuse the workspace. Tap **Open T3 Code** to reconnect. Before updating, back up your projects outside Nut Cloud, stop the worker and install the new signed APK over the existing app. If Android rejects the update, check the signing guidance below before removing anything.

**Stop worker** stops the foreground service. Android may also terminate it. This version does not auto-start on reboot. Clearing Nut Cloud data or uninstalling it removes its private workspace. Back up work to a trusted remote before removing the app. A GitHub Actions debug APK may be signed with a different key from an earlier build; Android may reject an in-place update.

**Testing an upgrade:** GitHub Actions also publishes `nut-cloud-preview` (Nut Cloud Preview). This is a separate app with empty storage so you can keep a previously signed Nut Cloud installed. Stop the old worker before using port 3773 in Preview. It will need its own setup for agents. The bundled web server can be tested immediately. Preview builds may also change signing keys between runs.

## Local OCI containers

![Start the bundled web server and open the default page on port 8080](media/server.gif)

On v0.4.0 the controls are already visible. The following expandable summary is available on `main`.

Tap **Local containers** to expand the controls. The box is checked while a container process is running. The summary shows uptime, approximate resident memory when Android allows it, and the BusyBox bind address or ports declared by an image. Declared ports may differ from actual listeners. The check does not test server health.

- **Start web** serves the included `busybox:1.37.0-musl` site on `http://127.0.0.1:8080/` without worker setup or a network download. **Edit /www/index.html** saves the page across restarts. **Stop web** leaves the worker alone. **Serve on LAN** listens on all interfaces over unencrypted HTTP without authentication; share only public content on a trusted network. Local apps can also reach loopback.
- Under **Docker Hub images**, enter a tagged public reference like `hello-world:latest`. **Pull** installs it without starting it. **Run** downloads if needed and launches its default command after confirmation. The example prints a message and exits. Long-running servers should stay in the foreground. **Choose installed image** selects an existing filesystem for **Run** or **Stop**. **Containers & output** shows status and recent process output while Nut Cloud is open. Logs are held in memory.
- First pull prepares Debian and downloads Python, curl and certificates if needed. Fresh worker setup requires 3 GiB free (4 GiB recommended). Image-only setup checks for 768 MiB before unpacking Debian; additional storage depends on the image. Restarts reuse each tag’s writable files, even if a tag changes upstream. There is no refresh or delete control yet. Use short Docker Hub names like `owner/repo:tag`. Linux images must match the phone CPU, use gzip or plain tar, numeric or root users, and an available unprivileged port. Limits: 1 GiB per compressed blob, 2 GiB and 150,000 entries across unpacked layers. Private registries, Compose, port remapping and privileged kernel features are unsupported.
- **Only use trusted images and code.** PRoot shares Nut Cloud’s Android identity, credentials and network. A custom image can expose ports on Wi-Fi. Stopping a process may interrupt writes. Android can terminate background work.

## Workspace info

In v0.4.0, look for **Debian workspace** for commands and tool checks. The storage panel below is on `main`.

Expand **Workspace info** to see available device storage, total usage and the size of files in `~/workspace`. After setup, use **Check tools** to see installed versions or **Run command** to run a command in a fresh shell in `~/workspace`. Use T3 for interactive sessions.

## Remote access

**Phone only:** Skip this section. Local setup listens on the phone at `127.0.0.1:3773`.

**Trusted LAN:** Stop the local worker and select **Start with LAN pairing → Show pairing code**. Scan the single-use QR code on the other device. Restart LAN mode for another code. LAN pairing uses plain HTTP.

### GitHub release v0.4.0

Install [Tailscale](https://tailscale.com/download) on both devices, sign in to the same tailnet and approve Android’s VPN prompt. Use LAN mode on a trusted network. Try `http://PHONE_TAILSCALE_IP:3773` in the other browser and transfer a fresh pairing token privately if prompted. This path still needs verification on a physical phone.

### Linux Tailscale on main

1. Start the worker locally. Setup installs Linux Tailscale in the workspace. Tap **Open Tailscale** and approve the browser sign-in. Return to Nut Cloud to see the workspace’s Tailscale IP. If installation fails, T3 still starts and the next worker start retries the download.
2. Tap **Share T3 on Tailscale** to forward port 3773 to T3. On another device signed in to the same tailnet, open the displayed address. Use **Copy new pairing token** and transfer it privately within five minutes. Tailnet rules must allow access to this port.
3. **Stop sharing T3** ends the forward. **Disconnect Tailscale** or **Stop worker** stops the Linux node and preserves its sign-in for next time. This uses userspace networking and leaves Android’s VPN settings alone. The node only starts when you tap **Open Tailscale**.

**LAN mode also listens on Wi-Fi.** Tailscale protects traffic routed through the tailnet, but does not restrict T3 to it. Never forward port 3773 to the public internet. Use local setup if you only need the phone.

## Troubleshooting

- **Setup stopped:** Check **Show setup details**, reconnect to Wi-Fi and tap **Retry setup**. Completed installation stages are reused.
- **No models listed:** Allow OpenCode time to start. Check connectivity and **Settings → Providers**. If a free model reaches its limit, wait for the quota to reset or select another available model after checking its price.

- **Low storage:** 3 GiB free is required for a fresh worker, 4 GiB recommended. Setup rechecks space during installation. Free space and retry to reuse completed stages.
- **Pairing expired:** return to Nut Cloud and use **Open T3 Code** to issue a fresh local link. Restart LAN mode to replace its QR code.
- **APK update rejected:** the signed release uses a different key from debug builds. Save your projects outside the app before uninstalling. Removing the app deletes its private data.

**Docker:** the optional CLI needs a separate Linux host with Docker Engine and SSH access. After configuring SSH in the Debian shell and verifying the host key, run `docker context create worker-host --docker host=ssh://USER@HOST`, `docker context use worker-host`, then `docker info`. Builds and bind mounts use the remote host. Access to a Docker daemon can grant control over that machine; use a dedicated host. PRoot cannot supply the kernel privileges for a normal local daemon.

## Build and verify

Use Linux, Python 3.11+, curl, dpkg-deb, a full JDK 17 or 21, Android SDK platform 36 and build tools 35.0.0. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`. Gradle runs `tools/runtime.py` to fetch and verify pinned Debian and Termux inputs before packaging. See [runtime provenance](runtime.md).

```sh
./gradlew assembleDebug lintDebug
bash tests/worker.sh    # guest installer dispatch
python3 -B tests/oci.py # layer handling and validation
bash tests/debian.sh    # optional: Docker, network and several GB of temporary space
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. The network test executes the installer payload in a disposable Debian container. It cannot verify Android permissions, PRoot, ARM-specific binaries or device sleep. On a real phone, test a second install, workspace survival, a signed-in agent turn, remote pairing, disconnection and restart before relying on it unattended.

See [runtime research](runtime.md) for the architecture and limitations.
