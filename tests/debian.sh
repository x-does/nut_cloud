#!/usr/bin/env bash
# Optional networked smoke test of the guest payload, without Android or PRoot.
set -euo pipefail
cd "$(dirname "$0")/.."
worker=app/src/main/assets/worker.sh
root='export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y --no-install-recommends ca-certificates git openssh-client curl ripgrep less nodejs npm passwd procps docker-cli python3
useradd -m -s /bin/bash worker'
guest=$(cat "$worker")
[[ -n $root && -n $guest ]]
docker run --rm debian:trixie-slim bash -ec '
  root=$1 guest=$2 native=$3
  shift 3
  bash -ec "$root" nut "$@"
  runuser -u worker -- bash -c "$guest" nut install "$@"
  for agent in opencode claude; do
    runuser -u worker -- bash -c "$native" nut "$agent"
  done
' nut "$root" "$guest" "$(cat app/src/main/assets/native-agent.sh)" codex t3 docker
