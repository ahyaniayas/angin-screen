#!/usr/bin/env bash
set -euo pipefail

project="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
output="${1:?Usage: scripts/package-source.sh /absolute/path/angin-screen-source.tar.gz}"
case "$output" in
    /*) ;;
    *) output="$PWD/$output" ;;
esac

stage="$(mktemp -d)"
trap 'rm -rf "$stage"' EXIT
source_dir="$stage/angin-screen"
mkdir -p "$source_dir"

git -C "$project" archive HEAD | tar -xf - -C "$source_dir"
git -C "$project" ls-tree -r HEAD | while read -r mode type commit path; do
    if [[ "$type" == commit ]]; then
        mkdir -p "$source_dir/$path"
        git -C "$project/$path" archive "$commit" | tar -xf - -C "$source_dir/$path"
    fi
done

openssl_archive="$source_dir/app/src/main/cpp/third_party/openssl-3.4.4.tar.gz"
if [[ -n "${ANGIN_OPENSSL_ARCHIVE:-}" ]]; then
    cp "$ANGIN_OPENSSL_ARCHIVE" "$openssl_archive"
else
    curl --fail --location --silent --show-error \
        https://github.com/openssl/openssl/releases/download/openssl-3.4.4/openssl-3.4.4.tar.gz \
        -o "$openssl_archive"
fi
printf '%s  %s\n' 7bdf55ac20f2779e99e5eca306f824fad2b37dee5a06cc35ed5a8b85a6060010 "$openssl_archive" |
    shasum -a 256 -c

tar -czf "$output" -C "$stage" angin-screen
