# Verify the vendor's Linux tarball, then replace only the requested executable.
set -euo pipefail
tool=$1
case "$tool:$(dpkg --print-architecture)" in
  opencode:amd64) pkg=cli-linux-x64-baseline; sum='Vi+6EOFf8LebkZHOwf1GyW4FEDFq9HJ/+Bn9gnY9me6EqVT7X1UKHEW76O3h7+UigfTpxlf83r0HwdHPcEaKQw==' ;;
  opencode:arm64) pkg=cli-linux-arm64; sum='eBvKcAnEAWRGr+ZSanx7tPklWrtmvP5qjhWLMGrUeLm3uh11WUHJyjyXf7m2CU2VS4WwH9zIRpyzyU46khqnJw==' ;;
  claude:amd64) pkg=claude-code-linux-x64; sum='hJzq7K+oWwLZAe6VlpCAvk2WE3ZQKybzSveBE3a+9VD5ICQHkoc+J5wu1aiabJuTafMImHES9i9CQYI6LfF1KA==' ;;
  claude:arm64) pkg=claude-code-linux-arm64; sum='Ygp6cwBQruDgABJMGuNqU9vzBke06TY2XnS6TWr+7LgQfiKSBwqrrTFmKCICdVQRZIw1+Z8OToxAMqvUq+caEg==' ;;
  *) exit 64 ;;
esac
if [[ $tool == opencode ]]; then
  scope=opencode version=2.7.0 member=package/bin/opencode
else
  scope=anthropic-ai version=2.1.358 member=package/claude
fi
mkdir -p "$HOME/.local/bin"
cd "$HOME/.local/bin"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
echo "Downloading $tool $version"
curl --fail --silent --show-error --retry 3 --connect-timeout 30 --max-time 900 \
  "https://registry.npmjs.org/@$scope/$pkg/-/$pkg-$version.tgz" -o "$tmp/archive"
printf '%s  %s\n' "$(printf %s "$sum" | base64 -d | od -An -v -tx1 | tr -d ' \n')" "$tmp/archive" | sha512sum -c -
tar -xOzf "$tmp/archive" "$member" > "$tmp/$tool"
chmod 755 "$tmp/$tool"
"$tmp/$tool" --version
mv -f "$tmp/$tool" "./$tool"
echo "$tool verified"
