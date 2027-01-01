# Nut Cloud guide

[Home](https://x-does.github.io/nut_cloud/) · [Download APK](https://github.com/x-does/nut_cloud/releases/latest/download/nut-cloud.apk)

## Start a worker

1. Install the APK, connect to Wi-Fi, allow several GB of storage and tap **Set up & start worker**. Keep the phone powered. The first run unpacks Debian in app-private storage, downloads packages, installs T3 Code, OpenCode, Codex and Claude Code, then launches T3 on loopback. **Show setup details** displays progress and errors. Retry after network interruptions. Later starts reuse the workspace.
2. With Nut Cloud in the foreground, local setup copies the one-time token to the Android clipboard (marked sensitive) and opens T3’s automatic pairing link in the default browser. If you see a blank pairing form, paste and tap **Continue**. **Open T3 Code** gets another token on subsequent opens. **Copy new pairing token** generates a fresh five-minute token without leaving Nut Cloud or restarting the worker. Treat clipboard contents as private; Android may retain or sync them. In T3, sign in under **Settings → Providers**. Account authorization is yours to approve. The APK includes no accounts, tokens or inference subscription.
3. For a remote client, choose **Start with LAN pairing** instead of local setup on a trusted network. Open **Show pairing code** and scan it on the target device before it expires. This is plain HTTP and grants control of the worker. Never publish it. The startup grant can only be used once; restart the server to issue another. Avoid public Wi-Fi and port forwarding.

**Stop worker** stops the foreground service. Android may also terminate it. This version does not auto-start on reboot. Clearing Nut Cloud data or uninstalling it removes its private workspace. Back up work to a trusted remote before removing the app. A GitHub Actions debug APK may be signed with a different key from an earlier build; Android may reject an in-place update.

**Testing an upgrade:** GitHub Actions also publishes `nut-cloud-preview` (Nut Cloud Preview). This is a separate app with empty storage so you can keep a previously signed Nut Cloud installed. Stop the old worker before using port 3773 in Preview. It will need its own setup for agents. The bundled web server can be tested immediately. Preview builds may also change signing keys between runs.

## Local OCI containers

Tap **Local containers** to expand the controls. The box is checked while a container process is running. The summary shows uptime, approximate resident memory when Android allows it, and the BusyBox bind address or ports declared by an image. Declared ports may differ from actual listeners. The check does not test server health.

- **Start web** serves the included `busybox:1.37.0-musl` site on `http://127.0.0.1:8080/` without worker setup or a network download. **Edit /www/index.html** saves the page across restarts. **Stop web** leaves the worker alone. **Serve on LAN** listens on all interfaces over unencrypted HTTP without authentication; share only public content on a trusted network. Local apps can also reach loopback.
- Under **Docker Hub images**, enter a tagged public reference like `hello-world:latest`. **Pull** installs it without starting it. **Run** downloads if needed and launches its default command after confirmation. The example prints a message and exits. Long-running servers should stay in the foreground. **Choose installed image** selects an existing filesystem for **Run** or **Stop**. **Containers & output** shows status and recent process output while Nut Cloud is open. Logs are held in memory.
- First pull prepares Debian and downloads Python, curl and certificates if needed. Fresh worker setup requires 3 GiB free (4 GiB recommended). Image-only setup checks for 768 MiB before unpacking Debian; additional storage depends on the image. Restarts reuse each tag’s writable files, even if a tag changes upstream. There is no refresh or delete control yet. Use short Docker Hub names like `owner/repo:tag`. Linux images must match the phone CPU, use gzip or plain tar, numeric or root users, and an available unprivileged port. Limits: 1 GiB per compressed blob, 2 GiB and 150,000 entries across unpacked layers. Private registries, Compose, port remapping and privileged kernel features are unsupported.
- **Only use trusted images and code.** PRoot shares Nut Cloud’s Android identity, credentials and network. A custom image can expose ports on Wi-Fi. Stopping a process may interrupt writes. Android can terminate background work.

## Workspace info

Expand **Workspace info** to see available device storage, total usage and the size of files in `~/workspace`. After setup, use **Check tools** to see installed versions or **Run command** to run a command in a fresh shell in `~/workspace`. Use T3 for interactive sessions.

## Remote access

1. Start the worker locally. Setup installs Linux Tailscale in the workspace. Tap **Open Tailscale** and approve the browser sign-in. Return to Nut Cloud to see the workspace’s Tailscale IP. If installation fails, T3 still starts and the next worker start retries the download.
2. Tap **Share T3 on Tailscale** to forward port 3773 to T3. On another device signed in to the same tailnet, open the displayed address. Use **Copy new pairing token** and transfer it privately within five minutes. Tailnet rules must allow access to this port.
3. **Stop sharing T3** ends the forward. **Disconnect Tailscale** or **Stop worker** stops the Linux node and preserves its sign-in for next time. This uses userspace networking and leaves Android’s VPN settings alone. The node only starts when you tap **Open Tailscale**.

**LAN mode also listens on Wi-Fi.** Tailscale protects traffic routed through the tailnet, but does not restrict T3 to it. Never forward port 3773 to the public internet. Use local setup if you only need the phone.

## Troubleshooting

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
