set -euo pipefail
export PATH="$HOME/.local/bin:$PATH"
umask 077
version=1.106.6
case "$1" in
  install)
    arch=$(dpkg --print-architecture)
    case "$arch" in
      amd64) sum=c5913f5e0ffe507759df6bdc318c6668b808dd798dd48ccdb085403c3b702eb7 ;;
      arm64) sum=76acc25127c51ea02241030e996e986144d8b9e1097140bba84bd37853ed0c28 ;;
      *) exit 64 ;;
    esac
    mkdir -p "$HOME/.local/bin"
    cd "$HOME/.local/bin"
    if [[ -x tailscaled && -x tailscale && $(./tailscale version | head -1) == "$version" ]]; then exit 0; fi
    tmp=$(mktemp -d)
    trap 'rm -rf -- "$tmp"' EXIT
    pkg=tailscale_${version}_${arch}
    curl -fsS --connect-timeout 15 --max-time 180 "https://pkgs.tailscale.com/stable/$pkg.tgz" -o "$tmp/archive"
    printf '%s  %s\n' "$sum" "$tmp/archive" | sha256sum -c -
    tar -C "$tmp" -xzf "$tmp/archive" "$pkg/tailscale" "$pkg/tailscaled"
    "$tmp/$pkg/tailscale" version
    mv -f "$tmp/$pkg/tailscaled" "$tmp/$pkg/tailscale" .
    ;;
  connect)
    dir="$HOME/.local/state/tailscale"
    mkdir -p "$dir"
    socket="$dir/ts.sock"
    rm -f "$socket"
    tailscaled --tun=userspace-networking --state="$dir/state" --socket="$socket" --no-logs-no-support >/dev/null 2>&1 &
    daemon=$!
    trap 'kill "$daemon" 2>/dev/null || true' EXIT
    for i in {1..100}; do
      [[ -S $socket ]] && break
      kill -0 "$daemon"
      sleep 0.1
    done
    ts() { tailscale --socket="$socket" "$@"; }
    ts up --accept-dns=false --netfilter-mode=off --hostname=nut-cloud --timeout=5m
    address=$(ts ip -4)
    [[ -n $address ]]
    echo "Connected $address"
    wait "$daemon"
    ;;
  share)
    exec tailscale --socket="$HOME/.local/state/tailscale/ts.sock" serve --yes --tcp=3773 tcp://127.0.0.1:3773
    ;;
  *) exit 64 ;;
esac
