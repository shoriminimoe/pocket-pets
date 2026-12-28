#!/usr/bin/env bash
# Signs a release APK with the private key, and checks the result.
#
#   tools/sign_release.sh unsigned.apk signed.apk
#
# The key comes from RELEASE_KEYSTORE_BASE64 and RELEASE_KEYSTORE_PASSWORD. There
# is no fallback: without them, or if anything looks wrong, no signed APK is left.
#
# Releases up to 0.11.0 were signed with the public debug key. Android only installs
# an update over them if it proves that its key follows that one: the lineage. It
# understands that from version 9 (SDK 28). Older versions go on checking the debug
# key, so every release has to be signed with both.
set -euo pipefail

in=$1
out=$2
: "${RELEASE_KEYSTORE_BASE64:?is missing: releases are never signed without the private key}"
: "${RELEASE_KEYSTORE_PASSWORD:?is missing: releases are never signed without the private key}"
export RELEASE_KEYSTORE_PASSWORD

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:?needs the Android SDK}}
tools=$sdk/build-tools/36.0.0
debug_keystore=$(dirname "$0")/../app/debug.keystore

umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
base64 -d <<<"$RELEASE_KEYSTORE_BASE64" >"$work/release.keystore"

old=(--ks "$debug_keystore" --ks-key-alias androiddebugkey --ks-pass pass:android)
new=(--ks "$work/release.keystore" --ks-key-alias pocket-pets --ks-pass env:RELEASE_KEYSTORE_PASSWORD)

"$tools/apksigner" rotate --out "$work/lineage" --old-signer "${old[@]}" --new-signer "${new[@]}"
"$tools/apksigner" sign "${old[@]}" --next-signer "${new[@]}" \
    --lineage "$work/lineage" --rotation-min-sdk-version 28 --out "$work/signed.apk" "$in"

fingerprint() { keytool -exportcert "$@" 2>/dev/null | sha256sum | cut -d' ' -f1; }
debug=$(fingerprint -keystore "$debug_keystore" -storepass android -alias androiddebugkey)
release=$(fingerprint -keystore "$work/release.keystore" -storepass:env RELEASE_KEYSTORE_PASSWORD -alias pocket-pets)
signers=$("$tools/apksigner" verify --min-sdk-version 28 --print-certs "$work/signed.apk" |
    sed -n 's/^Signer .*certificate SHA-256 digest: //p')

fail() {
    echo "error: $1" >&2
    exit 1
}
[[ $release != "$debug" ]] || fail "the release key is the public debug key"
[[ $signers == "$release" ]] || fail "Android 9 and later would see another signer: $signers"
badging=$("$tools/aapt2" dump badging "$work/signed.apk")
[[ $badging != *application-debuggable* ]] || fail "this is a debug build"

install -m 644 "$work/signed.apk" "$out"
echo "Signed $out with $release"
