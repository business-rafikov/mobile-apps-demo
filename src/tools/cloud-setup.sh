#!/usr/bin/env bash
# Prepares a Claude Code cloud container for building this project. Safe to run again: finished steps are skipped.
# Specification: claude/dev/local-environment.md, *Cloud sessions*.
set -euo pipefail

if [[ "${CLAUDE_CODE_REMOTE:-}" != true ]]; then
    echo "cloud-setup: only for Claude Code cloud containers (CLAUDE_CODE_REMOTE is not 'true')." >&2
    exit 1
fi

step="start"
trap 'echo "cloud-setup: FAILED at step: $step" >&2' ERR

cd "$(dirname "${BASH_SOURCE[0]}")/.."
sdk="${ANDROID_HOME:-/opt/android-sdk}"
tools_zip=commandlinetools-linux-17093898_latest.zip
tools_sha256=c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3
build_tools=36.0.0 # The default of the Android Gradle plugin in gradle/libs.versions.toml.

value() { sed -n "s/^$1 *= *\"\{0,1\}\([^\"]*\)\"\{0,1\} *$/\1/p" "$2"; }
jdk=$(value toolchainVersion gradle/gradle-daemon-jvm.properties)
platform="android-$(value compileSdk gradle/libs.versions.toml).0"

step="JDK $jdk"
if ! compgen -G "/usr/lib/jvm/java-$jdk-openjdk-*/bin/javac" >/dev/null; then
    apt-get update -qq || true # An unreachable extra package source must not stop the installation.
    DEBIAN_FRONTEND=noninteractive apt-get install -y -qq "openjdk-$jdk-jdk-headless" >/dev/null
fi

step="Maven Central mirror"
mkdir -p "$HOME/.gradle/init.d"
cp tools/maven-central-mirror.init.gradle.kts "$HOME/.gradle/init.d/"

step="domain.defaults.properties"
[[ -e domain.defaults.properties ]] || cp domain.defaults.properties.example domain.defaults.properties

step="Android SDK command-line tools"
if [[ ! -x "$sdk/cmdline-tools/latest/bin/sdkmanager" ]]; then
    work=$(mktemp -d)
    curl -fsSL --retry 3 -o "$work/$tools_zip" "https://dl.google.com/android/repository/$tools_zip"
    echo "$tools_sha256  $work/$tools_zip" | sha256sum --check --quiet
    unzip -q "$work/$tools_zip" -d "$work"
    mkdir -p "$sdk/cmdline-tools"
    mv "$work/cmdline-tools" "$sdk/cmdline-tools/latest"
    rm -rf "$work"
fi

step="Android SDK packages"
if [[ ! -d "$sdk/platforms/$platform" || ! -d "$sdk/build-tools/$build_tools" || ! -d "$sdk/platform-tools" ]]; then
    # `yes` ends with SIGPIPE, so only sdkmanager's own result counts.
    (set +o pipefail; yes 2>/dev/null | "$sdk/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$sdk" \
        "platforms;$platform" "build-tools;$build_tools" "platform-tools" >/dev/null)
fi
[[ -d "$sdk/platforms/$platform" && -d "$sdk/build-tools/$build_tools" ]]
[[ -e local.properties ]] || echo "sdk.dir=$sdk" >local.properties

step="pre-commit hook"
git config core.hooksPath src/tools/git-hooks

echo "cloud-setup: ready (JDK $jdk, $platform, build-tools $build_tools, SDK in $sdk)."
