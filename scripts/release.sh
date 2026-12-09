#!/usr/bin/env bash
# Builds a signed release APK, publishes it as a GitHub release and copies it to ~/Downloads.
# Installed apps find it through Réglages > Rechercher une mise à jour (and on launch, every 6 h).
#
#   scripts/release.sh 1.2.0 "Ce qui change"        # notes optional
#
# Needs: release keystore in local.properties (FINORA_KEYSTORE_*), gh logged in, clean tree.
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:?usage: scripts/release.sh X.Y.Z [notes]}"
NOTES="${2:-Finora $VERSION}"
[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Version must look like 1.2.0"; exit 1; }
grep -q '^FINORA_KEYSTORE_PASSWORD=' local.properties || { echo "Release keystore not configured in local.properties"; exit 1; }
[[ -z "$(git status --porcelain)" ]] || { echo "Commit or stash your changes first"; exit 1; }
if gh release view "v$VERSION" >/dev/null 2>&1; then echo "v$VERSION already exists"; exit 1; fi

CODE=$(( $(grep '^VERSION_CODE=' version.properties | cut -d= -f2) + 1 ))
sed -i "s/^VERSION_NAME=.*/VERSION_NAME=$VERSION/; s/^VERSION_CODE=.*/VERSION_CODE=$CODE/" version.properties

export JAVA_HOME="${JAVA_HOME:-$HOME/.jdks/jdk-21.0.13.1+2}"
./gradlew testDebugUnitTest assembleRelease -q

APK_SRC=app/build/outputs/apk/release/app-release.apk
APK="app/build/outputs/apk/release/finora-v$VERSION.apk"
cp "$APK_SRC" "$APK"
"$(ls -d "${ANDROID_HOME:-$(grep '^sdk.dir=' local.properties | cut -d= -f2)}"/build-tools/* | sort -V | tail -1)/apksigner" verify "$APK"

git add version.properties
# Reuse the last commit's identity when git has none configured.
GIT_ID=()
git config user.name >/dev/null || GIT_ID=(-c "user.name=$(git log -1 --format=%an)" -c "user.email=$(git log -1 --format=%ae)")
git "${GIT_ID[@]}" commit -q -m "release: v$VERSION"
git tag "v$VERSION"
git push -q origin HEAD "v$VERSION"
gh release create "v$VERSION" "$APK" --title "Finora $VERSION" --notes "$NOTES"

mkdir -p "$HOME/Downloads"
cp "$APK" "$HOME/Downloads/"
echo "Published v$VERSION (code $CODE) -> ~/Downloads/$(basename "$APK")"
