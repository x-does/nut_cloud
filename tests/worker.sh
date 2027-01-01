#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
worker=app/src/main/assets/worker.sh
bash -n "$worker"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export HOME=$tmp LOG=$tmp/log
sed "s|/home/worker|$tmp|g" "$worker" > "$tmp/guest"
worker=$tmp/guest
npm() {
  [[ $npm_config_cache == "$HOME/.nut-install-cache" ]] || return 1
  mkdir -p "$npm_config_cache"
  touch "$npm_config_cache/download"
  echo "npm $*" >> "$LOG"
  [[ $* != *"${FAIL:-never}"* ]]
}
export -f npm
mkdir -p "$HOME/.local/bin"
for tool in t3 opencode codex claude docker; do
  cat > "$HOME/.local/bin/$tool" <<'EOF'
#!/bin/bash
echo "${0##*/} $*" >> "$LOG"
EOF
  chmod +x "$HOME/.local/bin/$tool"
done
mkdir -p "$HOME/.npm"
touch "$HOME/.npm/keep"
bash "$worker" install opencode docker
[[ ! -e $HOME/.nut-install-cache && -f $HOME/.npm/keep ]]
grep -Fxq 'docker --version' "$LOG"
grep -q '@opencode/cli@' "$LOG"
! grep -q codex "$LOG" || exit 1
INSTALLED=nut-cloud bash "$worker" install codex claude t3
if FAIL=codex bash "$worker" install codex t3; then exit 1; fi
[[ ! -e $HOME/.nut-install-cache && -f $HOME/.npm/keep ]]
[[ $(grep -c '^t3 --version' "$LOG") == 2 ]]
if bash "$worker" invalid; then exit 1; fi
for action in serve lan pair; do bash "$worker" "$action"; done
grep -Fxq 't3 serve --host 127.0.0.1' "$LOG"
grep -Fxq 't3 serve --lan' "$LOG"
grep -Fxq 't3 pair' "$LOG"
echo 'Worker dispatch tests passed.'

# Exercise the Linux node without a real tailnet or a privileged network device.
: > "$LOG"
ts=app/src/main/assets/tailscale.sh
bash -n "$ts"
cat > "$HOME/.local/bin/tailscaled" <<'EOF_DAEMON'
#!/bin/bash
echo "$*" >> "$LOG"
for arg; do
  if [[ $arg == --socket=* ]]; then
    exec python3 -c 'import socket,sys,time; s=socket.socket(socket.AF_UNIX); s.bind(sys.argv[1]); time.sleep(0.6)' "${arg#*=}"
  fi
done
EOF_DAEMON
cat > "$HOME/.local/bin/tailscale" <<'EOF_CLI'
#!/bin/bash
echo "$*" >> "$LOG"
case "$2" in
  up) echo 'https://login.tailscale.com/a/example' >&2 ;;
  ip) echo '100.64.1.2' ;;
  serve) exit 0 ;;
  *) exit 1 ;;
esac
EOF_CLI
chmod +x "$HOME/.local/bin/"tailscale*
bash "$ts" connect > "$tmp/result" 2>&1
grep -Fxq 'Connected 100.64.1.2' "$tmp/result"
grep -q -- '--tun=userspace-networking' "$LOG"
! grep -q ' serve ' "$LOG" || exit 1
bash "$ts" share
grep -q ' serve --yes --tcp=3773 tcp://127.0.0.1:3773' "$LOG"
echo 'Tailscale dispatch tests passed.'
