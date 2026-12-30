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
