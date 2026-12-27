#!/bin/bash
set -eu
cd "$(dirname "$0")"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
args=()
if [[ -x /codex/sdk/aapt2 ]]; then
    args+=("-Pandroid.aapt2FromMavenOverride=/codex/sdk/aapt2")
fi
bash gradlew "${args[@]}" --max-workers=2 --console=plain "$@"
