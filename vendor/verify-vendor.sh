#!/bin/bash
# Compares vendor/ with the files currently published by the CNSF. Manual check; the build does not run it.
set -euo pipefail
cd "$(dirname "$0")"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
BASE="https://www.cnsf.gob.mx/Sistemas/SEIVE"
curl -fsSL -o "$T/pgp.zip" "$BASE/Ejecutable%20PGP.zip"
curl -fsSL -o "$T/key.zip" "$BASE/CNSF.zip"
unzip -q "$T/pgp.zip" -d "$T/pgp"; unzip -q "$T/key.zip" -d "$T/key"
status=0
for f in PGPUIv3.jar bcprov-jdk16-140.jar bcpg-jdk14-140.jar; do
  if [ "$(shasum -a 256 < "$T/pgp/$f")" = "$(shasum -a 256 < "$f")" ]; then echo "same      $f"; else echo "DIFFERENT $f"; status=1; fi
done
if [ "$(shasum -a 256 < "$T/key/CNSF")" = "$(shasum -a 256 < CNSF.asc)" ]; then echo "same      CNSF.asc"; else echo "DIFFERENT CNSF.asc"; status=1; fi
exit $status
