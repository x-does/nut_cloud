# Nut Cloud

Experimental Android launcher for a persistent Debian 13 coding workspace on a spare phone. The APK contains the dashboard and setup script. Termux runs the terminal sessions and downloads Linux; Tailscale runs as an Android VPN. No root required. Unofficial project, independent of DroidDeck, Termux and the tool vendors.

## First run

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

Use a full JDK 17 or 21, Android SDK platform 36 and build tools 35.0.0. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`.

```sh
./gradlew assembleDebug lintDebug
bash tests/worker.sh    # simulated Termux commands and guest dispatch
bash tests/debian.sh    # optional: Docker, network and several GB of temporary space
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. The network test executes the installer payload in a disposable Debian container. It cannot verify Android permissions, PRoot, ARM-specific binaries or device sleep. On a real phone, test a second install, workspace survival, a signed-in agent turn, remote pairing, disconnection and restart before relying on it unattended.

See [runtime research](docs/runtime.md) for the architecture and limitations.
