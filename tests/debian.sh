#!/usr/bin/env bash
# Optional networked smoke test of the guest payload, without Android or PRoot.
set -euo pipefail
cd "$(dirname "$0")/.."
worker=app/src/main/assets/worker.sh
root=$(sed -n "/-- \/bin\/bash -ec '/,/^  ' nut /p" "$worker" | sed '1d;$d')
guest=$(sed -n "/^program=.*'GUEST'/,/^GUEST$/p" "$worker" | sed '1d;$d')
[[ -n $root && -n $guest ]]
docker run --rm debian:trixie-slim bash -ec '
  root=$1 guest=$2
  shift 2
  bash -ec "$root" nut "$@"
  runuser -u worker -- bash -c "$guest" nut install "$@"
' nut "$root" "$guest" opencode codex claude t3 docker
