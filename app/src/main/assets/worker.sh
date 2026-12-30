# Invoked with bash -c from a foreground Termux session.
set -Eeuo pipefail
trap 'rc=$?; echo "Nut Cloud stopped (exit $rc). Check the output above, then retry." >&2; exit "$rc"' ERR
name=nut-cloud
action=${1:?Missing action}
shift
case "$action" in
  install|shell|check|opencode|codex|claude|serve|lan|pair) ;;
  *) echo 'Unknown action' >&2; exit 64 ;;
esac

if [[ $action == install ]]; then
  echo '[1/4] Preparing Termux'
  pkg update -y
  pkg install -y proot-distro util-linux
  exec 9>"$HOME/.nut-cloud.lock"
  flock -n 9 || { echo 'A setup is already running.'; exit 1; }
  echo '[2/4] Checking Debian 13'
  installed=$(proot-distro list --quiet)
  if ! grep -Fxq "$name" <<<"$installed"; then
    proot-distro install debian:trixie-slim --name "$name"
  fi
fi

guest=(proot-distro login "$name" --isolated)
if [[ $action == install ]]; then
  echo '[3/4] Installing Linux packages'
  "${guest[@]}" -- /bin/bash -ec '
    export DEBIAN_FRONTEND=noninteractive
    apt-get update
    apt-get install -y --no-install-recommends ca-certificates git openssh-client curl ripgrep less nodejs npm passwd procps
    if [[ " $* " == *" docker "* ]]; then
      apt-get install -y --no-install-recommends docker-cli
    fi
    id worker >/dev/null 2>&1 || useradd -m -s /bin/bash worker
    apt-get clean
  ' nut "$@"
fi

program=$(cat <<'GUEST'
set -eu
export HOME=/home/worker
export PATH="$HOME/.local/bin:$PATH"
export npm_config_prefix="$HOME/.local"
mkdir -p "$HOME/workspace"
cd "$HOME/workspace"
action=$1
shift
case "$action" in
  install)
    echo '[4/4] Installing selected tools'
    failed=0
    for tool in "$@"; do
      case "$tool" in
        opencode) package=@opencode/cli@2.7.0 ;;
        codex) package=@openai/codex@0.180.0 ;;
        claude) package=@anthropic-ai/claude-code@2.1.358 ;;
        t3) package=t3@0.1.18 ;;
        docker) docker --version; continue ;;
        *) exit 64 ;;
      esac
      if npm install -g --include=optional --no-fund --no-audit "$package" && "$tool" --version; then
        echo "$tool verified"
      else
        echo "$tool failed; retry setup with this tool selected." >&2
        failed=1
      fi
    done
    (( failed == 0 )) || exit 1
    echo 'Setup complete. Open an agent in Nut Cloud to sign in.' ;;
  check)
    cat /etc/debian_version
    df -h .
    for cmd in git node npm opencode codex claude t3 docker; do
      echo "--- $cmd"
      if command -v "$cmd" >/dev/null; then
        timeout 60 "$cmd" --version || echo 'Version check failed'
      else
        echo 'Missing'
      fi
    done ;;
  shell) exec /bin/bash -i ;;
  opencode|codex|claude) exec "$action" ;;
  serve) exec t3 serve --host 127.0.0.1 ;;
  lan) exec t3 serve --lan ;;
  pair) exec t3 pair ;;
esac
GUEST
)
"${guest[@]}" --user worker -- /bin/bash -c "$program" nut "$action" "$@"
