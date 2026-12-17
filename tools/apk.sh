#!/usr/bin/env bash
# Build a signed APK from source. Keep signing credentials outside the checkout.
set -euo pipefail
cd "$(dirname "$0")/.."
mode=${1:-release}
case "$mode" in
    debug|release) ;;
    *) echo "Usage: tools/apk.sh [debug|release]" >&2; exit 2 ;;
esac
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z "$sdk" && -f local.properties ]]; then
    sdk=$(sed -n 's/^sdk.dir=//p' local.properties)
fi
signer="$sdk/build-tools/35.0.0/apksigner"
if [[ ! -x "$signer" ]]; then
    echo "Set ANDROID_HOME and install Android SDK Build Tools 35.0.0." >&2
    exit 1
fi

if [[ $mode == debug ]]; then
    ./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
    file=app/build/outputs/apk/debug/app-debug.apk
else
    keys=${JFM_KEYS:-${VIS_KEYS:-$HOME/.local/share/just-five-more}}
    # Keep the original Android signing identity for upgrades from Vis.
    if [[ -z ${JFM_KEYS:-} && -z ${VIS_KEYS:-} && -d $HOME/.local/share/vis-android ]]; then
        keys="$HOME/.local/share/vis-android"
    fi
    if [[ "$keys" != /* ]]; then
        echo 'Use an absolute JFM_KEYS path outside the project.' >&2
        exit 1
    fi
    (umask 077; mkdir -p "$keys")
    keys=$(cd "$keys" && pwd -P)
    case "$keys/" in
        "$(pwd -P)/"*) echo 'Keep signing credentials outside the project.' >&2; exit 1 ;;
    esac
    store="$keys/vis.p12"
    pass="$keys/pass"
    if [[ ! -e "$store" && ! -e "$pass" ]]; then
        (
            umask 077
            set -o noclobber
            openssl rand -hex 32 > "$pass"
            keytool -genkeypair -keystore "$store" -storetype PKCS12 \
                -storepass:file "$pass" -alias vis -dname "CN=Just Five More" \
                -keyalg RSA -keysize 3072 -validity 12000
        )
    elif [[ ! -s "$store" || ! -s "$pass" ]]; then
        echo 'Incomplete signing credentials. Restore both vis.p12 and pass from backup.' >&2
        exit 1
    fi
    ./gradlew clean :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
    mkdir -p dist
    file=dist/JustFiveMore.apk
    "$signer" sign --ks "$store" --ks-pass "file:$pass" --v4-signing-enabled false \
        --out "$file" app/build/outputs/apk/release/app-release-unsigned.apk
fi
"$signer" verify --verbose "$file"
printf 'APK: %s\n' "$file"
