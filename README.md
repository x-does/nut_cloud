# Nut Cloud

Experimental Android app for a persistent Debian 13 coding workspace on a spare phone. The APK includes Debian and PRoot for ARM64 and x86-64. No root or separate terminal app is needed for the default worker. Unofficial project, independent of DroidDeck, Termux and the tool vendors.

## Start a worker

1. Install the APK, connect to Wi-Fi, allow several GB of storage and tap **Set up & start worker**. Keep the phone powered. The first run unpacks Debian in app-private storage, downloads packages, installs T3 Code, OpenCode, Codex and Claude Code, then launches T3 on loopback. **Show setup details** displays progress and errors. Retry after network interruptions. Later starts reuse the workspace.
2. With Nut Cloud in the foreground, local setup copies the one-time token to the Android clipboard (marked sensitive) and opens T3’s automatic pairing link in the default browser. If you see a blank pairing form, paste and tap **Continue**. **Open T3 Code** gets another token on subsequent opens. **Copy new pairing token** generates a fresh five-minute token without leaving Nut Cloud or restarting the worker. Treat clipboard contents as private; Android may retain or sync them. In T3, sign in under **Settings → Providers**. Account authorization is yours to approve. The APK includes no accounts, tokens or inference subscription.
3. For a remote client, choose **Start with LAN pairing** instead of local setup on a trusted network. Open **Show pairing code** and scan it on the target device before it expires. This is plain HTTP and grants control of the worker. Never publish it. The startup grant can only be used once; restart the server to issue another. Avoid public Wi-Fi and port forwarding.

**Stop worker** stops the foreground service. Android may also terminate it. This version does not auto-start on reboot. Clearing Nut Cloud data or uninstalling it removes its private workspace. Back up work to a trusted remote before removing the app. A GitHub Actions debug APK may be signed with a different key from an earlier build; Android may reject an in-place update.

**Advanced** retains the separate Termux workspace for existing users and OCI containers. It has independent data, accounts and processes. The instructions below apply only to that optional path.

## Local OCI containers

After connecting Termux (steps 1–3 below), you can run a server without installing Debian or the agents. Nut Cloud uses [PRoot-Distro 5.12](https://github.com/termux/proot-distro/tree/v5.12.0) directly in Termux. If an older version lacks `run`, `ps` or `kill`, upgrade Termux packages first.

1. Tap **Start web**. On first use it installs `busybox:1.37.0-musl` into `nut-web`. Keep its foreground Termux session alive. Return to Nut Cloud and open `http://127.0.0.1:8080/`.
2. **Edit /www in shell** opens a second session. Try `echo 'Hello from my phone' > index.html`, then `exit` and reload the page. The files persist across restarts. BusyBox httpd supports CGI; serve only trusted content.
3. **Stop web** closes every session in `nut-web`. To share the site, choose **Serve on LAN** and visit `http://PHONE_IP:8080/` from a trusted device. This listens on all interfaces with no authentication or encryption. Loopback mode is also reachable by other local apps.
4. For another public image enter a tagged reference such as `hello-world:latest` and choose **Pull & run**. This example prints a message and exits. Long-running servers should stay in the foreground. **List containers & sessions** shows installed filesystems and active processes in Termux. **Stop image** uses the exact same reference. Each reference maps to `nut-oci-` plus the first 16 hex characters of its SHA-256. The Debian agent workspace is separate.

Images are downloaded once; restarting reuses the writable filesystem even if the registry tag changes. Reserve the `nut-web` and `nut-oci-` names. To delete a stopped container and its data, back it up and use `proot-distro remove NAME` in Termux. Registry ports, private credentials, arbitrary launch arguments, Docker Compose, port publishing and automatic startup are outside this version. Use images for the phone's CPU that listen on free unprivileged ports. Services share the phone's network, and PRoot cannot securely sandbox an untrusted image. Only run trusted software. Some images require capabilities, mounts or kernel features Android does not provide.

## Optional Termux workspace setup

1. Use 64-bit ARM Android 8+ (x86-64 also supported by the installer). Start with several GB free, power and Wi-Fi. Older kernels, 32-bit Android builds, limited RAM and vendor process limits may prevent individual agents from working. The Android version alone does not guarantee compatibility.
2. Install Nut Cloud. Tap **Get Termux** and install a current [F-Droid Termux](https://f-droid.org/packages/com.termux/) in the primary Android profile. Start it once to finish bootstrapping. Use a fresh Termux environment if possible.
3. In **Termux setup & permissions**, copy the command, paste it once in Termux and press Enter. Return to grant Nut Cloud the [Run commands in Termux](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent) permission. This allows apps with that permission to execute commands as Termux. Grant it only to trusted apps. To disconnect, revoke the permission and remove `allow-external-apps=true` from `~/.termux/termux.properties`, then run `termux-reload-settings`.
4. Choose tools and tap **Install Linux & selected tools**. Watch the terminal for errors. Debian uses the `nut-cloud` container name; reserve it for this app. If Termux packages are stale, update them in Termux before retrying. Re-running setup reuses Debian and reinstalls selected versions. It does not erase the workspace or remove unchecked tools.
5. Use **Check tools**, then **Linux shell** to clone a trusted repo into `~/workspace`. Open the desired agent to sign in interactively. Login credentials and project files live inside Termux. Nut Cloud does not receive terminal output. A version check alone cannot verify authentication, command sandbox support or model access.
6. For T3 Code, sign into at least one provider, then tap **Local T3** for loopback or **Start T3 for remote access** on a trusted network. Keep it running. Tap **Pair with running T3** from Nut Cloud to start a second terminal and follow the pairing instructions. Treat the URL as a secret. Stop the server with Ctrl+C in the original session. See [T3 remote access](https://github.com/pingdotgg/t3code/blob/main/docs/user/remote-access.md).

**Network:** **Get Tailscale** opens the vendor download page. Install, sign in and approve VPN access in Android. LAN mode also listens on Wi-Fi; Tailscale alone does not restrict it to your tailnet. For a specific address, use `t3 serve --host <phone-tailnet-IP>` in the Linux shell and verify reachability from a trusted peer. No public port forwarding is required.

**Docker:** the optional CLI needs a separate Linux host with Docker Engine and SSH access. After configuring SSH in the Debian shell and verifying the host key, run `docker context create worker-host --docker host=ssh://USER@HOST`, `docker context use worker-host`, then `docker info`. Builds and bind mounts use the remote host. Access to a Docker daemon can grant control over that machine; use a dedicated host. PRoot cannot supply the kernel privileges for a normal local daemon.

**Persistence:** Android can kill Termux at any time. There is no boot service or automatic restart. Keep Termux active, use its wake lock if needed, and monitor battery and temperature. Back up work before clearing Termux data or uninstalling it. With sessions stopped, `proot-distro backup nut-cloud --output ~/nut-cloud.tar.xz` in Termux creates a sensitive archive; store an encrypted copy off-device. PRoot and the `worker` identity do not securely isolate untrusted projects or agents. Do not disable agent safeguards to work around missing kernel features.

## Build and verify

Use Linux, Python 3.11+, curl, dpkg-deb, a full JDK 17 or 21, Android SDK platform 36 and build tools 35.0.0. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`. Gradle runs `tools/runtime.py` to fetch and verify pinned Debian and Termux inputs before packaging. See [runtime provenance](docs/runtime.md).

```sh
./gradlew assembleDebug lintDebug
bash tests/worker.sh    # simulated Termux commands and guest dispatch
bash tests/containers.sh # simulated OCI lifecycle, input and isolation checks
bash tests/debian.sh    # optional: Docker, network and several GB of temporary space
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. The network test executes the installer payload in a disposable Debian container. It cannot verify Android permissions, PRoot, ARM-specific binaries or device sleep. On a real phone, test a second install, workspace survival, a signed-in agent turn, remote pairing, disconnection and restart before relying on it unattended.

See [runtime research](docs/runtime.md) for the architecture and limitations.
