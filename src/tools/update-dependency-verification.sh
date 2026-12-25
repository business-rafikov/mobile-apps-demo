#!/usr/bin/env bash
# Regenerates gradle/verification-metadata.xml and gradle/verification-keyring.keys after an approved dependency or
# Gradle change. Gradle trusts every key it meets, so the reviewed key lists are put back afterwards: only keys named
# with --trust are added. Anything else that is new is left out, listed, and ends the script with exit code 1.
# Procedure and review rules: claude/main/architecture.md, *Dependency policy* → *Dependency verification*.
#
# Usage: tools/update-dependency-verification.sh [--trust <40-digit fingerprint>=<group>]...
set -euo pipefail

cd "$(dirname "$0")/.."
metadata=gradle/verification-metadata.xml
keyring=gradle/verification-keyring.keys
key_lists=tools/verification/key-lists.awk
quick_check=(ktlintCheck detekt lintDebug testDebugUnitTest)

approved=""
while [ $# -gt 0 ]; do
    if [ "$1" != --trust ] || ! [[ "${2:-}" =~ ^[0-9A-F]{40}=[A-Za-z0-9._-]+$ ]]; then
        echo "Usage: $0 [--trust <40-digit fingerprint>=<group>]..." >&2
        exit 2
    fi
    approved+="$2 "
    shift 2
done

before=$(mktemp -d)
cp "$metadata" "$keyring" "$before/"
finished=false
# An interrupted or failed run leaves both files as they were.
cleanup() {
    [ "$finished" = true ] || cp "$before/verification-metadata.xml" "$before/verification-keyring.keys" gradle/
    rm -f gradle/verification-keyring.gpg
    rm -rf "$before"
}
trap cleanup EXIT

# Key servers are enabled only for this run; the reviewed configuration put back below disables them. The repository
# gate rejects enabled key servers, so it is left out here and runs at the end, on the final files.
sed 's|<key-servers enabled="false"/>|<key-servers enabled="true"/>|' "$before/verification-metadata.xml" > "$metadata"

write=(--no-configuration-cache --write-verification-metadata pgp,sha256 --export-keys)
./gradlew "${write[@]}" -I tools/verification/gradle-bundled-metadata.init.gradle.kts \
    "${quick_check[@]}" -x checkSourceCompliance assembleDebug assembleDebugAndroidTest koverHtmlReport resolveGradleBundledMetadata
./gradlew "${write[@]}" :app:lintVitalAnalyzeRelease :app:minifyReleaseWithR8 :app:cyclonedxDirectBom \
    :app:assembleNonMinifiedRelease :baselineprofile:assembleNonMinifiedRelease

awk -v approved="$approved" -v unapproved="$before/unapproved" -f "$key_lists" \
    "$before/verification-metadata.xml" "$metadata" > "$before/result.xml"
cp "$before/result.xml" "$metadata"
finished=true

echo
echo "== Review before committing (claude/main/architecture.md, *Dependency verification*) =="
echo "Trusted as approved: ${approved:-none}"
git --no-pager diff --stat -- "$metadata" "$keyring"
if [ -s "$before/unapproved" ]; then
    echo
    echo "NOT trusted, because not approved (owner check and the user's decision needed, then run again with --trust):"
    sort -u "$before/unapproved"
    exit 1
fi

echo
./gradlew checkSourceCompliance
