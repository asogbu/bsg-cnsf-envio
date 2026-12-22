#!/bin/bash
# Creates a throwaway key pair for tests and prints the path of the private key.
# Usage: ENVIOCNSF_TEST_PRIVATE_KEY=$(test/make-test-key.sh) ./build.sh
set -euo pipefail
cd "$(dirname "$0")/.."
DIR=${1:-$(mktemp -d)}
mkdir -p "$DIR"
java -cp "vendor/PGPUIv3.jar:vendor/bcprov-jdk16-140.jar:vendor/bcpg-jdk14-140.jar" test/MakeTestKey.java "$DIR" >/dev/null
echo "$DIR/test-private.asc"
