# Run directly in Termux, never inside the agent's Debian guest.
set -euo pipefail
action=${1:-}
image=${2:-}
case "$action" in
  web|lan-web|stop-web|edit-web)
    image=busybox:1.37.0-musl
    name=nut-web ;;
  start|stop)
    # Explicit tag, lowercase repository, no local paths, digests or shell text.
    [[ ${#image} -le 180 && $image =~ ^[a-z0-9]+([._-][a-z0-9]+)*(/[a-z0-9]+([._-][a-z0-9]+)*)*:[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$ ]] || {
      echo 'Expected a tagged image such as redis:7-alpine.' >&2; exit 64;
    }
    hash=$(printf '%s' "$image" | sha256sum)
    name=nut-oci-${hash:0:16} ;;
  status) ;;
  *) exit 64 ;;
esac

options=()
if [[ -n ${TERMUX_VERSION:-} || -n ${TERMUX_APP__APP_VERSION_NAME:-} || ${PREFIX:-} == /data/data/com.termux/* ]]; then
  options+=(--isolated)
  if ! command -v proot-distro >/dev/null || ! proot-distro run --help >/dev/null 2>&1; then
    pkg update -y
    pkg install -y proot-distro
  fi
fi

case "$action" in
  status)
    proot-distro list
    proot-distro ps
    exit ;;
  stop|stop-web)
    echo "Stopping $image ($name)"
    exec proot-distro kill "$name" ;;
esac
echo "$image → $name"
installed=$(proot-distro list --quiet)
if ! grep -Fxq "$name" <<<"$installed"; then
  proot-distro install "$image" --name "$name"
fi
if [[ $action == edit-web ]]; then
  exec proot-distro login "$name" "${options[@]}" -- /bin/sh -c 'mkdir -p /www && cd /www && exec /bin/sh -i'
fi
# PRoot-Distro prints the human-readable session table to stderr.
sessions=$(PD_FORCE_NO_COLORS=1 proot-distro ps 2>&1) || { echo "$sessions" >&2; exit 1; }
if awk -v n="$name" '$2==n && $3~/^run/ {active=1} END {exit !active}' <<<"$sessions"; then
  echo 'Already running. Stop the container first.' >&2
  exit 1
fi
echo 'Keep this Termux session open. Stop with Ctrl+C or Nut Cloud.'
if [[ $action == start ]]; then
  exec proot-distro run "$name" "${options[@]}"
fi
addr=127.0.0.1
if [[ $action == lan-web ]]; then addr=0.0.0.0; fi
echo "Serving /www on $addr:8080"
exec proot-distro run "$name" "${options[@]}" -- /bin/sh -ec '
  mkdir -p /www
  if [ ! -e /www/index.html ]; then
    echo "<!doctype html><meta name=viewport content=width=device-width><title>Nut Cloud</title><h1>Nut Cloud is online</h1><p>Served by BusyBox on port 8080.</p>" > /www/index.html
  fi
  exec /bin/busybox httpd -f -p "$1:8080" -h /www
' nut "$addr"
