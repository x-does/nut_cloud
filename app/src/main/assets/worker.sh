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
    # Keep provisioning downloads separate from the user's npm cache.
    export npm_config_cache="$HOME/.nut-install-cache"
    trap 'rm -rf -- "$npm_config_cache"' EXIT
    echo 'Installing selected tools'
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
    echo 'Selected tools verified.' ;;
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
  *) exit 64 ;;
esac
