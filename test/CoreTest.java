import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.bouncycastle.openpgp.PGPEncryptedDataList;
import org.bouncycastle.openpgp.PGPObjectFactory;
import org.bouncycastle.openpgp.PGPPublicKeyEncryptedData;
import org.bouncycastle.openpgp.PGPUtil;

/**
 * Plain-Java checks for Core (no test framework). Run by build.sh against the assembled app.
 * Set ENVIOCNSF_TEST_PRIVATE_KEY to a private key path to also run the real encryption check.
 */
public class CoreTest {
    /** Encryption subkey of the CNSF public key (CNSF.asc). */
    private static final long CNSF_ENCRYPTION_KEY_ID = 0xc02c55a380fcac0cL;
    private static int failures = 0;

    private static void check(String what, Object expected, Object actual) {
        boolean ok = Objects.equals(expected, actual);
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + (ok ? "" : "  expected=" + expected + " actual=" + actual));
    }

    public static void main(String[] args) throws Exception {
        Core.Filing a = Core.Filing.A_10_6, b = Core.Filing.A_11_1;
        check("pdf name 10.6", "A32_10_6POLIZBAS121220IW120261222.pdf", Core.pdfName(a, "BAS121220IW1", "20261222"));
        check("zip name drops POLIZ", "A32_10_6BAS121220IW120261222.zip", Core.zipName(a, "BAS121220IW1", "20261222"));
        check("pgp name 11.1", "A32_11_1BAS121220IW120261222.zip.pgp", Core.pgpName(b, "BAS121220IW1", "20261222"));

        Core.ParsedName parsed = Core.parseFileName("A32_11_1AVISOBAS121220IW120261222.pdf");
        check("parse filing", b, parsed.filing);
        check("parse rfc", "BAS121220IW1", parsed.rfc);
        check("parse date", "20261222", parsed.date);
        check("parse rejects other names", null, Core.parseFileName("factura.pdf"));
        check("parse rejects mismatched word", null, Core.parseFileName("A32_10_6AVISOBAS121220IW120261222.pdf"));

        check("parse rejects impossible date", null, Core.parseFileName("A32_10_6POLIZBAS121220IW120261399.pdf"));

        // the date picker (java.util.Date) must round-trip every day of 2026 to the same YYYYMMDD
        boolean allDaysRoundTrip = true;
        for (java.time.LocalDate d = java.time.LocalDate.of(2026, 1, 1); d.getYear() == 2026; d = d.plusDays(1)) {
            String ymd = d.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
            if (!ymd.equals(Core.toYyyymmdd(Core.toDate(ymd)))) allDaysRoundTrip = false;
        }
        check("date picker round-trips every day of 2026", true, allDaysRoundTrip);

        Path someFile = Paths.get("/x/A32_10_6BAS121220IW120261222.zip.pgp");
        check("reveal command on macOS", java.util.Arrays.asList("open", "-R", someFile.toString()), Core.revealCommand("Mac OS X", someFile));
        check("reveal command on Windows", java.util.Arrays.asList("explorer.exe", "/select,", someFile.toString()), Core.revealCommand("Windows 11", someFile));
        check("no reveal command elsewhere", null, Core.revealCommand("Linux", someFile));

        check("valid rfc+date", null, Core.validate("BAS121220IW1", "20261222"));
        check("short rfc rejected", true, Core.validate("BAS12", "20261222") != null);
        check("impossible date rejected", true, Core.validate("BAS121220IW1", "20261399") != null);

        check("logo bundled", true, EnvioCNSF.class.getResource("/logo.png") != null);
        check("icon bundled", true, EnvioCNSF.class.getResource("/icon.png") != null);
        check("version bundled matches VERSION", new String(Files.readAllBytes(Paths.get("VERSION")), "UTF-8").trim(), EnvioCNSF.version());
        check("public key bundled", true, Files.isRegularFile(Core.publicKey()));

        Path tmp = Files.createTempDirectory("enviocnsf-test");
        Path pdf = tmp.resolve("whatever.pdf");
        Files.write(pdf, "%PDF-1.4\n% test\n".getBytes("US-ASCII"));
        Path zip = tmp.resolve("t.zip");
        Core.createZip(pdf, a, "BAS121220IW1", "20261222", zip);
        List<String> entries = new ArrayList<>();
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            for (Enumeration<? extends ZipEntry> e = zf.entries(); e.hasMoreElements();) entries.add(e.nextElement().getName());
        }
        check("zip has only the PDF, no __MACOSX", Collections.singletonList("A32_10_6POLIZBAS121220IW120261222.pdf"), entries);

        // user.home must point to a temp dir (build.sh sets it) so the real user data is never touched
        check("user data is under the temp home", true, Core.userDir().startsWith(Paths.get(System.getProperty("user.home"))));
        check("no private key at start", null, Core.privateKey());

        // leftovers from earlier runs are purged by age; fresh files are left alone
        Path tempDir = Core.userTempDir();
        Files.createDirectories(tempDir);
        Path stale = tempDir.resolve("cnsf-stale.zip"), fresh = tempDir.resolve("cnsf-fresh.zip");
        Files.write(stale, new byte[1]);
        Files.write(fresh, new byte[1]);
        Files.setLastModifiedTime(stale, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 2 * 3600 * 1000L));
        Core.purgeStaleTemp(tempDir, 3600 * 1000L);
        check("stale temp file purged", false, Files.exists(stale));
        check("fresh temp file kept", true, Files.exists(fresh));
        Files.delete(fresh);

        Path log = Core.writeErrorLog("9.9.9", new IllegalStateException("boom for test"));
        check("error log written", true, log != null && Files.isRegularFile(log));
        Core.writeErrorLog("9.9.9", new IllegalStateException("second entry"));
        String logText = new String(Files.readAllBytes(log), "UTF-8");
        check("error log has version, message and is appended", true,
                logText.contains("EnvioCNSF 9.9.9") && logText.contains("boom for test") && logText.contains("second entry"));
        check("environment describes the machine", true, Core.environment().contains("Java"));

        String keyPath = System.getenv("ENVIOCNSF_TEST_PRIVATE_KEY");
        if (keyPath == null) {
            System.out.println("skip real encryption check (set ENVIOCNSF_TEST_PRIVATE_KEY to run it)");
        } else {
            Core.importPrivateKey(Paths.get(keyPath));
            check("private key imported", true, Core.privateKey() != null);
            Path out = Core.generate(pdf, a, "BAS121220IW1", "20261222", tmp);
            check("output name", "A32_10_6BAS121220IW120261222.zip.pgp", out.getFileName().toString());
            Object first = new PGPObjectFactory(PGPUtil.getDecoderStream(Files.newInputStream(out))).nextObject();
            long recipient = ((PGPPublicKeyEncryptedData) ((PGPEncryptedDataList) first).getEncryptedDataObjects().next()).getKeyID();
            check("encrypted for the CNSF key", CNSF_ENCRYPTION_KEY_ID, recipient);
            try (java.util.stream.Stream<Path> left = Files.list(tempDir)) {
                check("no temp zip left after generate", 0L, left.count());
            }
            check("private keys deleted", 1, Core.deletePrivateKeys());
            check("no private key after delete", null, Core.privateKey());
        }
        if (failures > 0) {
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("all checks passed");
    }
}
