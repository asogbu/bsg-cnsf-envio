# vendor/

Third-party files from the CNSF, committed unchanged so the build does not depend on the CNSF
website. They have not changed since 2013/2015.

| File | Source | Notes |
|---|---|---|
| `PGPUIv3.jar`, `bcprov-jdk16-140.jar`, `bcpg-jdk14-140.jar` | `Ejecutable PGP.zip` from <https://www.cnsf.gob.mx/Sistemas/Paginas/SEIVE.aspx> (direct: `https://www.cnsf.gob.mx/Sistemas/SEIVE/Ejecutable%20PGP.zip`) | The CNSF's PGP tool (uses BouncyCastle 1.40). The app calls `EncryptTest.myEncrypt` from `PGPUIv3.jar`. |
| `CNSF.asc` | `CNSF.zip` from the same page (the file inside is named `CNSF`, no extension) | The CNSF public key. Encryption subkey id: `c02c55a380fcac0c`. |

`SHA256SUMS` records the hashes; `build.sh` refuses to build if they do not match.
`./verify-vendor.sh` re-downloads the official files and compares them (manual check, not part of the build).

No license text was found on the CNSF page for these files. This repository is private for that reason.
