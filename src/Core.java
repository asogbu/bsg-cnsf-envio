import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * CNSF filing logic: file names, zip and encryption. No GUI code.
 *
 * <p>User-facing messages returned from here are in Spanish on purpose.
 */
final class Core {
    /** The two annexes agents can file. {@code word} is the 5-letter token of the PDF name. */
    enum Filing {
        A_10_6("A32_10_6", "POLIZ", "A32.10.6 - Póliza de seguro de RC por errores y omisiones"),
        A_11_1("A32_11_1", "AVISO", "A32.11.1 - Aviso de establecimiento, cambio de ubicación o clausura");

        final String id, word, title;

        Filing(String id, String word, String title) {
            this.id = id;
            this.word = word;
            this.title = title;
        }

        @Override public String toString() { return title; }
    }

    /** Parts of an already-correct PDF name. */
    static final class ParsedName {
        final Filing filing;
        final String rfc, date;

        ParsedName(Filing filing, String rfc, String date) {
            this.filing = filing;
            this.rfc = rfc;
            this.date = date;
        }
    }

    static final String RFC_REGEX = "[A-Z&Ñ0-9]{12}";
    private static final Pattern PDF_NAME =
            Pattern.compile("^A32_(10_6POLIZ|11_1AVISO)(" + RFC_REGEX + ")(\\d{8})\\.pdf$");

    /** Returns the parts of a PDF name that already follows the CNSF format, or null. */
    static ParsedName parseFileName(String name) {
        Matcher m = PDF_NAME.matcher(name);
        if (!m.matches() || validate(m.group(2), m.group(3)) != null) return null;
        Filing f = m.group(1).startsWith("10_6") ? Filing.A_10_6 : Filing.A_11_1;
        return new ParsedName(f, m.group(2), m.group(3));
    }

    static String pdfName(Filing f, String rfc, String date) { return f.id + f.word + rfc + date + ".pdf"; }
    static String zipName(Filing f, String rfc, String date) { return f.id + rfc + date + ".zip"; }
    static String pgpName(Filing f, String rfc, String date) { return zipName(f, rfc, date) + ".pgp"; }

    /** Returns a (Spanish) error message, or null when RFC and date are valid. */
    static String validate(String rfc, String date) {
        if (!rfc.matches(RFC_REGEX)) return "El RFC debe tener 12 caracteres (letras y números, sin espacios).";
        try {
            LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE);
        } catch (DateTimeParseException e) {
            return "La fecha debe tener formato AAAAMMDD y ser una fecha real (ej. 20261222).";
        }
        return null;
    }

    /** Command that opens the file manager with the file selected, or null when the OS has no such command. */
    static List<String> revealCommand(String osName, Path file) {
        String os = osName.toLowerCase();
        if (os.contains("mac")) return Arrays.asList("open", "-R", file.toString());
        if (os.contains("win")) return Arrays.asList("explorer.exe", "/select,", file.toString());
        return null;
    }

    /** One line describing the machine, for support: OS, architecture and Java version. */
    static String environment() {
        return System.getProperty("os.name", "?") + " " + System.getProperty("os.version", "") + " "
                + System.getProperty("os.arch", "") + " · Java " + System.getProperty("java.version", "?");
    }

    /** Appends the error to logs/error.log in the user data directory (capped at ~100 KB). Returns the file, or null. */
    static Path writeErrorLog(String version, Throwable error) {
        try {
            Path dir = userDir().resolve("logs");
            Files.createDirectories(dir);
            Path log = dir.resolve("error.log");
            if (Files.exists(log) && Files.size(log) > 100_000) Files.delete(log);
            StringWriter trace = new StringWriter();
            error.printStackTrace(new PrintWriter(trace));
            String entry = "=== " + LocalDateTime.now() + " | EnvioCNSF " + version + " | " + environment() + "\n" + trace + "\n";
            Files.write(log, entry.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return log;
        } catch (Exception e) {
            return null;
        }
    }

    /** Directory holding the app jar (read-only when macOS translocates a downloaded app). */
    static Path appDir() {
        try {
            Path p = Paths.get(Core.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isDirectory(p) ? p : p.getParent();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Per-user data (private key, remembered RFC). Kept outside the app, which may be read-only. */
    static Path userDir() {
        String os = System.getProperty("os.name", "").toLowerCase();
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String appdata = System.getenv("APPDATA");
            return Paths.get(appdata != null ? appdata : home).resolve("EnvioCNSF");
        }
        if (os.contains("mac")) return Paths.get(home, "Library", "Application Support", "EnvioCNSF");
        return Paths.get(home, ".EnvioCNSF");
    }

    static Path userKeysDir() { return userDir().resolve("keys"); }
    static Path userTempDir() { return userDir().resolve("tmp"); }
    static Path publicKey() { return appDir().resolve("keys").resolve("CNSF.asc"); }

    /** First private key stored for this user, or null if none has been imported yet. */
    static Path privateKey() throws IOException {
        if (!Files.isDirectory(userKeysDir())) return null;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(userKeysDir(), "*.asc")) {
            for (Path p : ds) if (isPrivateKey(p)) return p;
        }
        return null;
    }

    /** Deletes the stored private keys. Returns how many were deleted. */
    static int deletePrivateKeys() throws IOException {
        int n = 0;
        if (!Files.isDirectory(userKeysDir())) return 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(userKeysDir(), "*.asc")) {
            for (Path p : ds) if (isPrivateKey(p)) { Files.delete(p); n++; }
        }
        return n;
    }

    static boolean isPrivateKey(Path p) throws IOException {
        return new String(Files.readAllBytes(p), StandardCharsets.ISO_8859_1).contains("BEGIN PGP PRIVATE KEY BLOCK");
    }

    static Path importPrivateKey(Path source) throws IOException {
        Files.createDirectories(userKeysDir());
        Path target = userKeysDir().resolve(source.getFileName().toString());
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /** Writes a zip with a single entry: the PDF under its official name (no __MACOSX). */
    static void createZip(Path pdf, Filing f, String rfc, String date, Path zip) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            z.putNextEntry(new ZipEntry(pdfName(f, rfc, date)));
            Files.copy(pdf, z);
            z.closeEntry();
        }
    }

    /** Zips and encrypts the PDF; returns the resulting .zip.pgp inside {@code outDir}. */
    static Path generate(Path pdf, Filing f, String rfc, String date, Path outDir) throws Exception {
        Path priv = privateKey();
        if (priv == null) throw new IllegalStateException("Falta la llave privada en " + userKeysDir());
        if (!Files.isRegularFile(publicKey())) throw new IllegalStateException("Falta " + publicKey());

        Path target = outDir.resolve(pgpName(f, rfc, date));
        Files.createDirectories(userTempDir());
        purgeStaleTemp(userTempDir(), 60 * 60 * 1000L);
        Path zip = Files.createTempFile(userTempDir(), "cnsf", ".zip");
        try {
            createZip(pdf, f, rfc, date, zip);
            Files.deleteIfExists(target);
            // EncryptTest comes from the CNSF's own PGPUIv3.jar; the GUI calls it with an empty passphrase.
            boolean ok = new EncryptTest().myEncrypt(zip.toString(), target.toString(),
                    new String[] {publicKey().toString()}, priv.toString(), "");
            if (!ok || !Files.isRegularFile(target) || Files.size(target) == 0) {
                Files.deleteIfExists(target);
                throw new IllegalStateException("El cifrado no produjo el archivo.");
            }
            return target;
        } catch (Exception e) {
            Files.deleteIfExists(target);
            throw e;
        } finally {
            deleteWithRetries(zip);
        }
    }

    /**
     * Deletes a file that the CNSF jar may still hold open. EncryptTest opens its input zip and never
     * closes it; on Windows that blocks deletion until the stream is garbage collected, so ask for a GC
     * and retry. If it still fails, purgeStaleTemp removes the file on a later run.
     */
    static void deleteWithRetries(Path file) {
        for (int attempt = 0; attempt < 10; attempt++) {
            try {
                Files.deleteIfExists(file);
                return;
            } catch (IOException e) {
                System.gc();
                try { Thread.sleep(100); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
            }
        }
    }

    /** Reconciles leftovers of earlier runs (crash, kill, locked file): deletes files older than maxAgeMillis. */
    static void purgeStaleTemp(Path dir, long maxAgeMillis) {
        if (!Files.isDirectory(dir)) return;
        long cutoff = System.currentTimeMillis() - maxAgeMillis;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                try {
                    if (Files.isRegularFile(p) && Files.getLastModifiedTime(p).toMillis() < cutoff) Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // still locked: it will be retried on the next run
                }
            }
        } catch (IOException ignored) {
            // nothing to purge
        }
    }

    // --- update check: tells the user a newer release exists; it never installs anything.

    static final String RELEASES_API = "https://api.github.com/repos/asogbu/bsg-cnsf-envio/releases/latest";
    static final String RELEASES_PAGE = "https://github.com/asogbu/bsg-cnsf-envio/releases/latest";
    /** Only download links under this prefix are ever opened. */
    static final String DOWNLOAD_PREFIX = "https://github.com/asogbu/bsg-cnsf-envio/releases/download/";

    /** A newer release. {@code direct} is true when {@code url} is the zip for this OS, false for the release page. */
    static final class Update {
        final String version;
        final String url;
        final boolean direct;
        Update(String version, String url, boolean direct) { this.version = version; this.url = url; this.direct = direct; }
    }

    /** Dotted numeric version ("1.0.10") as numbers, or null for anything else (e.g. "dev"). */
    private static int[] versionParts(String v) {
        if (v == null || !v.matches("\\d{1,6}(\\.\\d{1,6})*")) return null;
        String[] parts = v.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = Integer.parseInt(parts[i]);
        return out;
    }

    /** True when {@code latest} is a higher version than {@code current}; false if either is not a plain number version. */
    static boolean isNewer(String current, String latest) {
        int[] a = versionParts(current), b = versionParts(latest);
        if (a == null || b == null) return false;
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) return y > x;
        }
        return false;
    }

    /** Reads the GitHub "latest release" JSON; returns the update for this OS, or null when there is none. */
    static Update findUpdate(String json, String current, String osName) {
        Matcher tag = Pattern.compile("\"tag_name\"\\s*:\\s*\"v?([^\"]+)\"").matcher(json);
        if (!tag.find() || !isNewer(current, tag.group(1))) return null;
        String version = tag.group(1);
        String os = osName.toLowerCase();
        String word = os.contains("win") ? "Windows" : os.contains("mac") ? "Mac" : null;
        if (word == null) return null;
        Matcher asset = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        while (asset.find()) {
            String url = asset.group(1);
            if (url.startsWith(DOWNLOAD_PREFIX) && url.endsWith("-" + word + ".zip")) return new Update(version, url, true);
        }
        return new Update(version, RELEASES_PAGE, false);
    }

    /** Asks GitHub for the latest release. Returns null on any failure or when this build is up to date or "dev". */
    static Update checkForUpdate(String current, String osName) {
        if (versionParts(current) == null) return null;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(RELEASES_API).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "EnvioCNSF/" + current);
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                for (int n; (n = in.read(chunk)) > 0 && buf.size() < (1 << 20);) buf.write(chunk, 0, n);
                return findUpdate(buf.toString("UTF-8"), current, osName);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static Path updateDismissedFile() { return userDir().resolve("update-dismissed.txt"); }

    /** True if the user chose "Más tarde" today, so the notice is not repeated on every launch. */
    static boolean updateDismissedToday() {
        try {
            return new String(Files.readAllBytes(updateDismissedFile()), StandardCharsets.UTF_8).trim().equals(LocalDate.now().toString());
        } catch (Exception e) {
            return false;
        }
    }

    static void dismissUpdateToday() {
        try {
            Files.createDirectories(userDir());
            Files.write(updateDismissedFile(), LocalDate.now().toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // Not writable: the notice simply shows again next launch.
        }
    }
}
