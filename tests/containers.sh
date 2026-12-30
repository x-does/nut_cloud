#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
script=app/src/main/assets/containers.sh
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export PATH="$tmp:$PATH" LOG="$tmp/log" TERMUX_VERSION=mock
cat > "$tmp/proot-distro" <<'EOF'
#!/bin/bash
echo "$*" >> "$LOG"
case "$1" in
  list) echo "${INSTALLED:-}" ;;
  ps) echo "${SESSIONS:-}" >&2 ;;
esac
EOF
chmod +x "$tmp/proot-distro"
bash "$script" web
grep -Fxq 'install busybox:1.37.0-musl --name nut-web' "$LOG"
grep -q '^run nut-web --isolated -- /bin/sh' "$LOG"
grep -q 'nut 127.0.0.1' "$LOG"
INSTALLED=nut-web bash "$script" lan-web
grep -q 'nut 0.0.0.0' "$LOG"
[[ $(grep -c '^install ' "$LOG") == 1 ]]
if INSTALLED=nut-web SESSIONS='42 nut-web run root' bash "$script" web; then exit 1; fi
bash "$script" stop-web
grep -Fxq 'kill nut-web' "$LOG"
bash "$script" start ghcr.io/example/service:1.0
name=$(awk '/^install ghcr/ {print $4}' "$LOG")
[[ $name =~ ^nut-oci-[a-f0-9]{16}$ ]]
grep -Fxq "run $name --isolated" "$LOG"
bash "$script" stop ghcr.io/example/service:1.0
grep -Fxq "kill $name" "$LOG"
for bad in '--all' '../local:tag' 'invalid' 'foo:bar;id' 'foo:bar --bind' 'foo:$(whoami)'; do
  if bash "$script" start "$bad"; then exit 1; fi
done
echo 'Container dispatch tests passed.'
