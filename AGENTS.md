# AGENTS.md

Context for an agent (or person) picking this repo up cold. `README.md` explains what the tool is and how to
build and release it; this file holds the rules, gotchas and decisions that are not obvious from the code.

Owner: Santiago Orozco (GitHub `asogbu`). Internal Bienseguro tool, not an official CNSF tool.

## Commands

```sh
ENVIOCNSF_TEST_PRIVATE_KEY=$(test/make-test-key.sh) ./build.sh   # tests + both zips in dist/
python3 docs/make_docs.py      # regenerate guides (needs Google Chrome); commit the PDFs
python3 assets/make_icon.py    # regenerate assets/icon.png (needs Google Chrome)
vendor/verify-vendor.sh        # manual: compare vendor/ with the files the CNSF publishes today
```

`build.sh` needs Temurin JDK **17.0.17** active (exact version, for `jlink`) and macOS (`sips`, `iconutil`).

## Hard rules

- **Never commit, print, or upload a real private key.** `.gitignore` blocks `*.asc` except `vendor/CNSF.asc`
  (the CNSF *public* key). Use a throwaway key (`test/make-test-key.sh`) for tests, and on any cloud or shared machine.
- **No GitHub write action** (push, tag, release, repo changes) without the owner's explicit OK in the conversation.
- **Language:** code, comments, file names, README, commit messages in English. Everything the user sees
  (app text, guides, error messages) in Spanish.
- **`vendor/` is immutable.** The CNSF's own files plus the pinned LGoodDatePicker jar; the build fails if they differ
  from `vendor/SHA256SUMS`. Do not "upgrade" BouncyCastle: the CNSF jar is built against 1.40 and the tool depends on
  its exact behavior. The MIT notices for LGoodDatePicker (`vendor/`) and BouncyCastle (`licenses/`) must keep shipping in the zips.
- **The version lives only in `VERSION`.** `build.sh` propagates it (zip names, `Info.plist`, `version.txt`, guide footer).
- **Do not commit `dist/` or `build/`.** Releases carry the zips (`gh release create`). Zips are not byte-reproducible
  (timestamps), so the release assets, not a local rebuild, are the source of truth for a shipped version.
- The repo is **public** (our code is MIT, see `LICENSE`; `vendor/` keeps its own terms). Accepted risk: the CNSF jar has no
  license text we could find. If the CNSF asks for removal, delete `PGPUIv3.jar` from `vendor/` and the git history, and make
  `build.sh` download it (`vendor/verify-vendor.sh` already knows the URL). Users still receive the zip by link.

## Gotchas already paid for

- **The CNSF jar leaks the input file handle.** `EncryptTest.myEncrypt` opens the zip and never closes it. On Windows
  that blocks deleting the intermediate zip. `Core.deleteWithRetries` (GC + retries) and `Core.purgeStaleTemp`
  (reconciles leftovers older than 1 hour) exist for this. Do not replace them with a plain `Files.delete`.
  This only shows on Windows; the test that checks `tmp/` is empty passes trivially on macOS.
- **User data lives outside the app** (`~/Library/Application Support/EnvioCNSF`, `%APPDATA%\EnvioCNSF`): macOS runs
  downloaded apps from a read-only translocated path, and the private key must not travel inside the shared package.
- **`EncryptTest` is called with an empty passphrase**, exactly as the CNSF GUI does; the company key has none.
- **Update check (`Core.checkForUpdate`) only notifies; it never installs** (unsigned apps, locked files on Windows, quarantine on macOS). It
  reads `releases/latest` on GitHub and opens the zip whose name ends in `-Windows.zip` or `-Mac.zip`, so **release asset names are a
  contract**: keep `EnvioCNSF-<version>-<OS>.zip` (otherwise it falls back to the release page). It needs the repo public and the
  `jdk.crypto.ec` module in the runtime (without it HTTPS fails in the packaged app but not in tests on the full JDK). The network
  call is not in `build.sh`; check by hand by running `Core.checkForUpdate("1.0.0", "Mac OS X")` with the packaged runtime.
- **The `jlink` runtime must include `jdk.localedata`** (with `--include-locales=en,es`), or Java only knows English month and day names and the Spanish calendar silently shows English. Check the packaged runtime, not the full JDK: tests that use the full JDK hide this.
- Code compiles to **Java 8 bytecode** (`--release 8`) but ships a **Java 17** runtime trimmed with `jlink` to
  `java.base,java.desktop,java.naming,java.sql` (found with `jdeps`), plus `jdk.localedata` and `jdk.crypto.ec`. If you add a
  dependency, recompute the module list.
- Classes are in the default package and package-private; tests live in the same (default) package and run against the
  assembled `build/app/EnvioCNSF.jar`, with a temp `user.home` so real user data is never touched.
- `~/.Trash` is not readable from the agent shell on macOS; moving files into it with `mv` works.

## What was verified, and what was not

- Verified: automated checks in `build.sh` (names, zip has only the PDF, output is encrypted for the CNSF key
  `c02c55a380fcac0c`); Windows Server 2025 (build 26100, x64, English locale; NOT a Windows 11 desktop) with no Java (launch, drag and drop, key import/delete, generate/replace,
  temp cleanup, security warning on a downloaded `.bat`); macOS Apple Silicon (quarantined download); Intel runtime
  only under Rosetta.
- **Not verified:** the update check on Windows (verified on macOS only: live GitHub API with the packaged runtime, dialog on screen); a real upload to SEIVE (planned for 2027); a real Windows 10/11 desktop; Spanish-language Windows (the guide's Spanish
  wording of the security warning is the usual translation, not observed); macOS Intel natively.
- SEIVE facts: login `https://seive.cnsf.gob.mx/Account/Login`; username is the company RFC; verification codes and
  CNSF replies go to the company mailbox shown in the app and guides. The CNSF agents manual (March 2025) is partly
  outdated (its URLs 404, the portal is now "SEIVE.NET v2"); the in-app steps were confirmed by the owner.

## When changing things

- Changing user-facing text: update the app strings **and** `docs/make_docs.py`, regenerate the PDFs, rebuild.
- New release: bump `VERSION`, `./build.sh`, tag `v<version>`, `gh release create` (with the owner's OK), record the
  SHA-256 of each zip in the notes.
