#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
tag=${1:?Pass a unique preview tag such as v0.2.0-preview.1}
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+-preview\.[0-9]+$ ]] || exit 2
[[ $(git branch --show-current) == main && -z $(git status --porcelain) ]] || {
    echo "Commit reviewed changes on main first." >&2
    exit 1
}
repo=$(gh repo view --json nameWithOwner --jq .nameWithOwner)
[[ "$repo" == "$(gh api user --jq .login)/numa" ]] || exit 1
./build-local.sh --offline testDebugUnitTest assembleDebug
apk=app/build/outputs/apk/debug/app-debug.apk
cert=$(apksigner verify --print-certs "$apk" | awk '/certificate SHA-256 digest:/ { print $NF }')
[[ -n "$cert" && "$cert" == "$(git config --local numa.previewCertificate)" ]] || {
    echo "Preview signing certificate has changed." >&2
    exit 1
}
[[ -z $(git status --porcelain) ]] || exit 1
git push origin HEAD:main
commit=$(git rev-parse HEAD)
gh release create "$tag" "$apk#nuumma Android preview APK" --repo "$repo" --target "$commit" --prerelease --title "nuumma $tag" --notes "$(git log -1 --format=%s)"
