#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
worker=app/src/main/assets/worker.sh
bash -n "$worker"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export HOME=$tmp LOG=$tmp/log
pkg() { echo "pkg $*" >> "$LOG"; }
proot-distro() {
  case $1 in
    list) echo "${INSTALLED:-}" ;;
    install) echo "$*" >> "$LOG" ;;
    login)
      [[ $2 == nut-cloud && $3 == --isolated ]] || return 2
      shift 3
      if [[ $1 == --user ]]; then
        [[ $2 == worker ]] || return 2
        shift 2
        # Execute the real guest dispatch in a temporary home using exported fakes.
        local program=${4//\/home\/worker/$HOME}
        shift 4
        bash -c "$program" "$@"
      else
        bash -n -c "$4"
        echo "root ${*:6}" >> "$LOG"
      fi ;;
    *) return 2 ;;
  esac
}
npm() { echo "npm $*" >> "$LOG"; [[ $* != *"${FAIL:-never}"* ]]; }
export -f pkg proot-distro npm
mkdir -p "$HOME/.local/bin"
for tool in t3 opencode codex claude docker; do
  cat > "$HOME/.local/bin/$tool" <<'EOF'
#!/bin/bash
echo "${0##*/} $*" >> "$LOG"
EOF
  chmod +x "$HOME/.local/bin/$tool"
done
bash "$worker" install opencode docker
grep -Fxq 'install debian:trixie-slim --name nut-cloud' "$LOG"
grep -Fxq 'root opencode docker' "$LOG"
grep -Fxq 'docker --version' "$LOG"
grep -q '@opencode/cli@' "$LOG"
! grep -q codex "$LOG" || exit 1
INSTALLED=nut-cloud bash "$worker" install codex claude t3
[[ $(grep -c '^install ' "$LOG") == 1 ]]
if FAIL=codex bash "$worker" install codex t3; then exit 1; fi
[[ $(grep -c '^t3 --version' "$LOG") == 2 ]]
if bash "$worker" invalid; then exit 1; fi
for action in serve lan pair; do bash "$worker" "$action"; done
grep -Fxq 't3 serve --host 127.0.0.1' "$LOG"
grep -Fxq 't3 serve --lan' "$LOG"
grep -Fxq 't3 pair' "$LOG"
echo 'Worker dispatch tests passed.'
