# vendor/

Third-party files, committed unchanged so the build does not depend on any website. The CNSF files have not
changed since 2013/2015.

| File | Source | Notes |
|---|---|---|
| `PGPUIv3.jar`, `bcprov-jdk16-140.jar`, `bcpg-jdk14-140.jar` | `Ejecutable PGP.zip` from <https://www.cnsf.gob.mx/Sistemas/Paginas/SEIVE.aspx> (direct: `https://www.cnsf.gob.mx/Sistemas/SEIVE/Ejecutable%20PGP.zip`) | The CNSF's PGP tool (uses BouncyCastle 1.40). The app calls `EncryptTest.myEncrypt` from `PGPUIv3.jar`. |
| `CNSF.asc` | `CNSF.zip` from the same page (the file inside is named `CNSF`, no extension) | The CNSF public key. Encryption subkey id: `c02c55a380fcac0c`. |

| `LGoodDatePicker-11.2.1.jar` | Maven Central `com.github.lgooddatepicker:LGoodDatePicker:11.2.1` (SHA-1 `d4fe83557d1e38cb0f1ec29b867c3a59fc0dfc1d`, matches Maven's `.sha1`) | Calendar date picker (MIT, see `LGoodDatePicker-LICENSE.txt`). Java 8, no dependencies, last release March 2021, so it is pinned here. Needs `java.base,java.desktop,java.logging` (already in the runtime). Not from the CNSF. |

`SHA256SUMS` records the hashes; `build.sh` refuses to build if they do not match.
`./verify-vendor.sh` re-downloads the official files and compares them (manual check, not part of the build).

No license text was found on the CNSF page for the CNSF files. The repository is public anyway; the risk is a takedown request, see `AGENTS.md`.
