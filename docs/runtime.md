# Runtime research

Reviewed DroidDeck at [b34d01d3](https://gitlab.com/droiddeck/DroidDeck/-/tree/b34d01d3c733b56301c5be05ea1115949da28975). Its desktop and gaming stack would add substantial downloads to a headless worker. Nut Cloud uses an independent implementation and includes no DroidDeck source or binaries.

| DroidDeck source | Finding | Nut Cloud decision |
| --- | --- | --- |
| [LinuxRuntimeInstaller.java](https://gitlab.com/droiddeck/DroidDeck/-/blob/b34d01d3c733b56301c5be05ea1115949da28975/app/src/main/java/com/droiddeck/launcher/runtime/LinuxRuntimeInstaller.java#L459) | Verifies SHA-256, extracts into `linuxfs.new`, retains `linuxfs.old`, carries selected home paths and recovers interrupted swaps. | Delegate initial OCI image staging to [PRoot-Distro 5](https://github.com/termux/proot-distro/tree/v5.12.0). Reuse the named filesystem. Package updates are in-place and lack rollback. The Debian tag can change; the four npm entry points are version-pinned. |
| [LinuxRuntime.java](https://gitlab.com/droiddeck/DroidDeck/-/blob/b34d01d3c733b56301c5be05ea1115949da28975/app/src/main/java/com/droiddeck/launcher/runtime/LinuxRuntime.java#L84) | Uses a matching PRoot loader, accounting for Android 10+ executable restrictions. Binds devices, proc, sys and selected session directories. | Use the maintained Termux host and `--isolated` to omit shared storage and Termux home binds. No custom native loader, FEX, GPU, desktop or emulated x86 stack. Debian slim provides glibc for native ARM64 tools. |
| [AgentHost.kt](https://gitlab.com/droiddeck/DroidDeck/-/blob/b34d01d3c733b56301c5be05ea1115949da28975/app/src/main/java/com/droiddeck/launcher/agent/AgentHost.kt) | Maintains CLI sessions and saves conversations separately from processes. | Run foreground sessions as `worker`, keep source and provider state in the guest home, and rely on the CLIs for conversation recovery. The Android app only tracks tool selection and permission status. |

An OCI image supplies a filesystem. PRoot translates system calls and emulates identity while sharing Android's kernel and the Termux app UID. Running package setup as guest root does not give host root, a private kernel, independent cgroups or a complete namespace sandbox. Docker Engine, systemd services, nested tracing, agent sandboxing and VPN tunnel devices may fail. Using Android's VPN and Docker over SSH avoids two of those dependencies. A local Docker engine would require a separately validated VM or a compatible privileged device.

The main trade-off is onboarding: the user must install Termux and enable its command interface. A self-contained edition would need a maintained Android loader and PRoot build, signed runtime distribution, recovery and migration logic, a terminal, foreground lifecycle management, and license review for redistributed components. The companion approach makes the first prototype smaller and keeps terminal prompts visible.

## Known compatibility risks

- [PRoot issue 326](https://github.com/termux/proot/issues/326) reports npm cache rename errors and stalls. If this happens, end the failed session, then retry with one tool selected. A successful native Debian test does not rule this out.
- [Codex issue 47402](https://github.com/openai/codex/issues/47402) discusses sandbox failures. [Issue 55181](https://github.com/openai/codex/issues/55181) covers the managed daemon. Use the foreground CLI and verify a real task on your device.
- T3 runs in the foreground because its [Linux background service](https://github.com/pingdotgg/t3code/blob/main/docs/user/background-service.md) assumes systemd. Pair only on a trusted network; direct HTTP traffic may be unencrypted.
