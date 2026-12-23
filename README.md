# bsg-cnsf-envio

Internal Bienseguro tool that turns the PDF of a CNSF annex (A32.10.6 or A32.11.1) into the
encrypted `.zip.pgp` file that is uploaded to SEIVE. It replaces the manual steps of the CNSF
agents manual: rename the PDF, zip it (without macOS `__MACOSX` junk), rename the zip, and
encrypt it with the CNSF's PGP tool.

Not an official CNSF tool. It wraps the CNSF's own PGP jar (see [`vendor/`](vendor/README.md)).

- **Users** get a zip per OS (Windows, macOS) that bundles its own Java runtime and a Spanish PDF guide.
- **Language convention:** everything a user sees (app text, guides) is Spanish; code, comments,
  file names and this README are English.

## How it works

```
PDF ──► zip with one entry (official PDF name) ──► CNSF PGPUIv3.jar EncryptTest.myEncrypt ──► <name>.zip.pgp
                                                    signs with the company private key,
                                                    encrypts for the CNSF public key
```

File names (positions per the CNSF manual):

| Step | Name |
|---|---|
| PDF | `A32_10_6POLIZ<RFC><YYYYMMDD>.pdf` (or `A32_11_1AVISO…`) |
| Zip | `A32_10_6<RFC><YYYYMMDD>.zip` (POLIZ/AVISO removed) |
| Upload | `A32_10_6<RFC><YYYYMMDD>.zip.pgp` |

## Layout

```
src/Core.java        file names, zip, key handling, calls the CNSF encryption (no GUI)
src/EnvioCNSF.java   Swing window (drag and drop, next-steps dialog, key menu)
test/CoreTest.java   plain-Java checks; run by build.sh against the assembled app
test/make-test-key.sh  throwaway signing key for the encryption check
AGENTS.md            rules, gotchas and verification status for agents picking the repo up
vendor/              pinned third-party files, unchanged, with SHA256SUMS: CNSF jars + public key, LGoodDatePicker (MIT)
assets/              logo, emblem, app icon (+ make_icon.py)
docs/                user guides (+ make_docs.py); the generated PDFs are committed
VERSION              single source of the version number
build.sh             tests + builds both distributable zips
```

User data lives outside the app: `~/Library/Application Support/EnvioCNSF` (macOS) or
`%APPDATA%\EnvioCNSF` (Windows) holds the imported private key, the remembered RFC and a `tmp/` folder for the intermediate zip. This keeps
the key out of the shared package, and works when macOS runs a downloaded app from a read-only path.

## Build

Requirements: macOS, Temurin JDK **17.0.17** active (`build.sh` checks it), network on the first
run (it downloads the Windows and macOS-x64 JDKs from Adoptium, verifies their SHA-256 and caches
them in `build/cache`, about 350 MB).

```sh
./build.sh
# also run the real encryption test, with a throwaway key (never use the company key here)
ENVIOCNSF_TEST_PRIVATE_KEY=$(test/make-test-key.sh) ./build.sh
```

Output: `dist/EnvioCNSF-<version>-Windows.zip` (~30 MB) and `dist/EnvioCNSF-<version>-Mac.zip`
(~60 MB; two runtimes, Apple Silicon and Intel). The app is compiled for Java 8; the runtimes are
Java 17 trimmed with `jlink` to `java.base,java.desktop,java.naming,java.sql,jdk.localedata,jdk.crypto.ec`.

To change guide text or the icon: edit `docs/make_docs.py` / `assets/make_icon.py` and run it
(needs Google Chrome), then commit the regenerated files.

## Release

1. Change `VERSION`, commit.
2. `./build.sh`
3. `git tag v<version> && git push --tags`
4. `gh release create v<version> dist/*.zip --title v<version> --notes "..."`
5. Share the zip with the user by link (users do not need a GitHub account).

## Security

- The company **private key is never in this repo or in the zips**. `.gitignore` blocks `*.asc`
  except `vendor/CNSF.asc` (public). Users import their key the first time they generate a file.
- The key has no passphrase (as issued by the CNSF); the app stores it unencrypted in the user's
  data directory. The menu **Llave > Borrar llave privada** removes it.

## Known limits

- Windows: tested on Windows Server 2025 (build 10.0.26100, x64, English locale; same codebase as Windows 11 24H2) without Java installed. Intended for Windows 10/11 64-bit (Java 17); not tested on a real Windows 10/11 desktop or on a Spanish-language Windows.
- The apps are unsigned. macOS Gatekeeper warns on first launch. On Windows, a `.bat` from a downloaded zip triggers "Open File - Security Warning" (Unknown Publisher; Run / Cancel), verified on Windows Server 2025; no SmartScreen was seen with the `.bat`. Both are explained in the guides.
- SEIVE steps in the dialog and guides come from the CNSF manual (March 2025) and were confirmed by the owner; update them if the portal changes.
- BouncyCastle 1.40 (2008) is required by the CNSF jar. LGoodDatePicker 11.2.1 (calendar) has had no release since 2021; it is pinned in `vendor/` and the MIT notices of both ship in each zip under `licenses/`.
- The CNSF jar never closes the input file it opens. On Windows that blocks deleting the intermediate zip, so `Core` retries after a GC and purges leftovers older than 1 hour on the next run.

## License

The code in this repository is MIT licensed (see `LICENSE`). That covers our own code only. `vendor/` keeps the terms of its original authors: the CNSF files have no license text, BouncyCastle and LGoodDatePicker are MIT-style.
