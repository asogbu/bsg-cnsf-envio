import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Main window: drop the PDF, check the data, and produce the .zip.pgp to upload to SEIVE.
 *
 * <p>All text shown to the user is in Spanish on purpose; code and comments are in English.
 */
public class EnvioCNSF extends JFrame {
    private static final Color BRAND_RED = new Color(0x94, 0x1E, 0x16);  // Bienseguro brand color
    private static final String DEFAULT_RFC = "BAS121220IW1";
    private static final String SUPPORT = "Santiago Orozco - santiago.orozco@bienseguro.net";
    private static final String SEIVE_MAILBOX = "contacto@bienseguro.net";
    private static final String SEIVE_URL = "https://seive.cnsf.gob.mx/Account/Login";

    private final JLabel dropZone = new JLabel("", SwingConstants.CENTER);
    private final JComboBox<Core.Filing> filing = new JComboBox<>(Core.Filing.values());
    private final JTextField rfcField = new JTextField(14);
    private final DatePicker datePicker = newDatePicker();
    private final JLabel status = new JLabel(" ");
    private final JButton generateButton = new JButton("Generar archivo cifrado");
    private Path pdf;

    EnvioCNSF() {
        super("Envío CNSF - Generador de archivo cifrado");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        dropZone.setPreferredSize(new Dimension(460, 110));
        dropZone.setBorder(BorderFactory.createDashedBorder(BRAND_RED, 2, 4, 3, true));
        dropZone.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        dropZone.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { choosePdf(); }
        });

        rfcField.setText(loadRfc());
        status.setFont(status.getFont().deriveFont(Font.PLAIN, 12f));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, 0, "Trámite:", filing);
        addRow(form, c, 1, "RFC:", rfcField);
        addRow(form, c, 2, "Fecha del aviso:", datePicker);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        center.add(dropZone, BorderLayout.NORTH);
        center.add(form, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.add(status, BorderLayout.NORTH);
        bottom.add(generateButton, BorderLayout.CENTER);
        JLabel footer = new JLabel("<html><div style='text-align:center;font-size:9px;color:#777777'>"
                + "Herramienta interna de Bienseguro. No es una herramienta oficial de la CNSF.<br>"
                + "Soporte: " + SUPPORT + "</div></html>", SwingConstants.CENTER);
        bottom.add(footer, BorderLayout.SOUTH);
        center.add(bottom, BorderLayout.SOUTH);

        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(Color.WHITE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 3, 0, BRAND_RED),
                BorderFactory.createEmptyBorder(10, 14, 8, 14)));
        ImageIcon logo = loadIcon("/logo.png", 190);
        if (logo != null) header.add(new JLabel(logo), BorderLayout.WEST);
        JLabel title = new JLabel("Envío CNSF", SwingConstants.RIGHT);
        title.setForeground(BRAND_RED);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        header.add(title, BorderLayout.EAST);
        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        setContentPane(root);
        ImageIcon windowIcon = loadIcon("/icon.png", 128);
        if (windowIcon != null) setIconImage(windowIcon.getImage());

        TransferHandler dropHandler = new TransferHandler() {
            @Override public boolean canImport(TransferSupport s) {
                return s.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }
            @SuppressWarnings("unchecked")
            @Override public boolean importData(TransferSupport s) {
                try {
                    List<File> files = (List<File>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (files.isEmpty()) return false;
                    setPdf(files.get(0).toPath());
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        };
        root.setTransferHandler(dropHandler);
        dropZone.setTransferHandler(dropHandler);

        DocumentListener refreshOnEdit = new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refresh(); }
            public void removeUpdate(DocumentEvent e) { refresh(); }
            public void changedUpdate(DocumentEvent e) { refresh(); }
        };
        rfcField.getDocument().addDocumentListener(refreshOnEdit);
        datePicker.addDateChangeListener(e -> refresh());
        filing.addActionListener(e -> refresh());
        generateButton.addActionListener(e -> generate());

        JMenuItem deleteKey = new JMenuItem("Borrar llave privada de esta computadora...");
        deleteKey.addActionListener(e -> deletePrivateKey());
        JMenu keyMenu = new JMenu("Llave");
        keyMenu.add(deleteKey);
        JMenuBar menuBar = new JMenuBar();
        menuBar.add(keyMenu);
        JMenuItem about = new JMenuItem("Acerca de / Contacto");
        about.addActionListener(e -> JOptionPane.showMessageDialog(this,
                "Envío CNSF " + version() + "\n\n"
                + "Herramienta interna de uso exclusivo autorizado por\n"
                + "Bienseguro, Agente de Seguros y de Fianzas, S.A. de C.V.\n"
                + "No es una herramienta oficial de la CNSF ni está afiliada a ella.\n"
                + "Usa componentes de la herramienta PGP de la CNSF y la librería BouncyCastle.\n\n"
                + "Dudas, errores o sugerencias:\n" + SUPPORT,
                "Acerca de", JOptionPane.INFORMATION_MESSAGE));
        JMenu helpMenu = new JMenu("Ayuda");
        helpMenu.add(about);
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);

        getRootPane().setDefaultButton(generateButton);
        refresh();
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    /** Version from the version.txt resource that build.sh writes from VERSION; "dev" when run from classes. */
    static String version() {
        try (InputStream in = EnvioCNSF.class.getResourceAsStream("/version.txt")) {
            if (in == null) return "dev";
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[64];
            for (int n; (n = in.read(chunk)) > 0;) buf.write(chunk, 0, n);
            return buf.toString("UTF-8").trim();
        } catch (Exception e) {
            return "dev";
        }
    }

    /** Loads a classpath resource scaled to the given width, or null if it does not exist. */
    private static ImageIcon loadIcon(String resource, int width) {
        URL u = EnvioCNSF.class.getResource(resource);
        if (u == null) return null;
        Image img = new ImageIcon(u).getImage();
        int height = Math.max(1, img.getHeight(null) * width / img.getWidth(null));
        return new ImageIcon(img.getScaledInstance(width, height, Image.SCALE_SMOOTH));
    }

    /** Calendar picker showing dd/MM/yyyy in Spanish; the file name still uses YYYYMMDD (see date()). */
    private static DatePicker newDatePicker() {
        DatePickerSettings settings = new DatePickerSettings(new Locale("es", "MX"));
        settings.setFormatForDatesCommonEra("dd/MM/yyyy");
        settings.setAllowEmptyDates(false);   // the file name always needs a date
        settings.setVisibleClearButton(false);
        DatePicker picker = new DatePicker(settings);
        picker.setDate(LocalDate.now());
        // The default button reads "..." on some looks; use the library's calendar icon so it is obvious.
        URL icon = DatePicker.class.getResource("/images/datepickerbutton1.png");
        if (icon != null) {
            picker.getComponentToggleCalendarButton().setText("");
            picker.getComponentToggleCalendarButton().setIcon(new ImageIcon(icon));
        }
        picker.getComponentToggleCalendarButton().setToolTipText("Abrir calendario");
        return picker;
    }

    private static void addRow(JPanel p, GridBagConstraints c, int y, String label, JComponent field) {
        c.gridy = y;
        c.gridx = 0;
        c.weightx = 0;
        p.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        p.add(field, c);
    }

    private void choosePdf() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("PDF", "pdf"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) setPdf(fc.getSelectedFile().toPath());
    }

    private void setPdf(Path p) {
        if (!Files.isRegularFile(p) || !p.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            JOptionPane.showMessageDialog(this, "Selecciona un archivo PDF.", "Archivo no válido", JOptionPane.WARNING_MESSAGE);
            return;
        }
        pdf = p;
        Core.ParsedName parsed = Core.parseFileName(p.getFileName().toString());
        if (parsed != null) {  // the PDF already has the right name: take the fields from it
            filing.setSelectedItem(parsed.filing);
            rfcField.setText(parsed.rfc);
            datePicker.setDate(LocalDate.parse(parsed.date, DateTimeFormatter.BASIC_ISO_DATE));
        }
        refresh();
    }

    private String rfc() { return rfcField.getText().trim().toUpperCase(); }
    private String date() {
        LocalDate d = datePicker.getDate();
        return d == null ? "" : d.format(DateTimeFormatter.BASIC_ISO_DATE);
    }
    private Core.Filing selectedFiling() { return (Core.Filing) filing.getSelectedItem(); }

    private void refresh() {
        if (pdf == null) {
            dropZone.setText("<html><div style='text-align:center'>Arrastra aquí el PDF<br>o haz clic para seleccionarlo</div></html>");
        } else {
            dropZone.setText("<html><div style='text-align:center'>PDF seleccionado:<br><b>" + pdf.getFileName() + "</b></div></html>");
        }
        String error = Core.validate(rfc(), date());
        generateButton.setEnabled(pdf != null && error == null);
        if (pdf == null) {
            status.setText(" ");
        } else if (error != null) {
            status.setText("<html><font color='#b00020'>" + error + "</font></html>");
        } else {
            status.setText("<html>Se generará: <b>" + Core.pgpName(selectedFiling(), rfc(), date()) + "</b></html>");
        }
    }

    private void generate() {
        try {
            if (Core.privateKey() == null && !askForPrivateKey()) return;
        } catch (Exception e) {
            showError(e);
            return;
        }
        Core.Filing f = selectedFiling();
        String r = rfc();
        String d = date();
        Path outDir = pdf.toAbsolutePath().getParent();
        String outName = Core.pgpName(f, r, d);
        if (Files.exists(outDir.resolve(outName))) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Ya existe " + outName + " en esa carpeta.\n¿Deseas reemplazarlo?",
                    "Archivo existente", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) return;
        }
        generateButton.setEnabled(false);
        status.setText("Generando...");
        final Path source = pdf;
        new SwingWorker<Path, Void>() {
            @Override protected Path doInBackground() throws Exception {
                return Core.generate(source, f, r, d, outDir);
            }
            @Override protected void done() {
                try {
                    Path out = get();
                    saveRfc(r);
                    status.setText("<html><font color='#1b7f2a'>Listo:</font> <b>" + out.getFileName() + "</b></html>");
                    showNextSteps(out, f, r, d);
                } catch (Exception e) {
                    showError(e.getCause() != null ? e.getCause() : e);
                }
                refresh();
            }
        }.execute();
    }

    /** Dialog with the SEIVE steps (from the CNSF agents manual) and shortcuts to open SEIVE / the folder. */
    private void showNextSteps(Path out, Core.Filing f, String rfc, String date) {
        String cutoff = date.substring(6, 8) + "/" + date.substring(4, 6) + "/" + date.substring(0, 4);
        int answer = JOptionPane.showOptionDialog(this,
                "Archivo listo: " + out.getFileName() + "\n\n"
                + "En el SEIVE:\n"
                + "1. Inicia sesión (usuario: " + rfc + "; la contraseña pídela a Bienseguro).\n"
                + "    Si pide un código de verificación, llega a " + SEIVE_MAILBOX + ".\n"
                + "    Después entra a Publicaciones > Crear Publicación.\n"
                + "2. Elige el anexo " + f.id.replace('_', '.') + ".\n"
                + "3. Fecha de corte: " + cutoff + " (igual a la del nombre; no puede ser posterior al día del envío).\n"
                + "    Clic en Asignar.\n"
                + "4. Verifica que el nombre esperado por el SEIVE sea el del archivo de arriba.\n"
                + "5. Seleccionar archivo > Abrir > Cerrar > Enviar a CNSF. Guarda el acuse de envío.\n\n"
                + "Después llegan dos correos (al correo registrado en el SEIVE, " + SEIVE_MAILBOX + "):\n"
                + "confirmación de recepción y resultado de validación.\n"
                + "El resultado viene como .zip.apr (aprobado) o .zip.rec (rechazado, con las causas).\n"
                + "Para abrirlo, quítale la última extensión (.apr o .rec) al nombre.",
                "Listo", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
                new Object[] {"Abrir SEIVE", "Mostrar archivo", "Cerrar"}, "Abrir SEIVE");
        try {
            if (answer == 0) Desktop.getDesktop().browse(URI.create(SEIVE_URL));
            if (answer == 1) reveal(out);
        } catch (Exception e) {
            showError(e);
        }
    }

    private boolean askForPrivateKey() throws Exception {
        JOptionPane.showMessageDialog(this,
                "Es la primera vez que se usa en esta computadora.\n"
                + "Selecciona el archivo de la llave privada (.asc) de la empresa.\n"
                + "Si no la tienes, se descarga en el SEIVE: Perfil > Llave.\n"
                + "Se guarda en esta computadora (no dentro de la aplicación) y no se vuelve a pedir.",
                "Llave privada", JOptionPane.INFORMATION_MESSAGE);
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Llave PGP (.asc)", "asc"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return false;
        Path p = fc.getSelectedFile().toPath();
        if (!Core.isPrivateKey(p)) {
            JOptionPane.showMessageDialog(this, "Ese archivo no es una llave PRIVADA (debe decir BEGIN PGP PRIVATE KEY BLOCK).",
                    "Llave no válida", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        Core.importPrivateKey(p);
        return true;
    }

    private void deletePrivateKey() {
        int answer = JOptionPane.showConfirmDialog(this,
                "Se borrará de esta computadora la llave privada guardada.\n"
                + "Para volver a generar archivos tendrás que importarla otra vez.\n\n¿Continuar?",
                "Borrar llave privada", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        try {
            int n = Core.deletePrivateKeys();
            JOptionPane.showMessageDialog(this, n == 0 ? "No había ninguna llave privada guardada." : "Llave privada borrada.");
        } catch (Exception e) {
            showError(e);
        }
    }

    /** Opens the file manager with the file selected; falls back to opening its folder. */
    private static void reveal(Path file) {
        try {
            List<String> cmd = Core.revealCommand(System.getProperty("os.name", ""), file);
            if (cmd != null) {
                new ProcessBuilder(cmd).start();
                return;
            }
        } catch (IOException e) {
            // fall through to the generic way
        }
        try {
            Desktop.getDesktop().open(file.getParent().toFile());
        } catch (Exception ignored) {
            // nothing else to try
        }
    }

    private void showError(Throwable e) {
        e.printStackTrace();
        Path log = Core.writeErrorLog(version(), e);
        String message = "No se pudo completar la operación:\n" + e + "\n\n"
                + "Versión " + version() + " · " + Core.environment() + "\n"
                + (log != null
                        ? "El detalle quedó guardado en:\n" + log + "\n\nEnvía ese archivo a " + SUPPORT + "."
                        : "\nAvisa a " + SUPPORT + ".");
        Object[] options = log != null ? new Object[] {"Mostrar registro", "Cerrar"} : new Object[] {"Cerrar"};
        int answer = JOptionPane.showOptionDialog(this, message, "Error", JOptionPane.DEFAULT_OPTION,
                JOptionPane.ERROR_MESSAGE, null, options, options[0]);
        if (log != null && answer == 0) reveal(log);
    }

    // The RFC is remembered between sessions in EnvioCNSF.properties inside the per-user data directory.
    private static Path configPath() { return Core.userDir().resolve("EnvioCNSF.properties"); }

    private static String loadRfc() {
        try (InputStream in = Files.newInputStream(configPath())) {
            Properties p = new Properties();
            p.load(in);
            return p.getProperty("rfc", DEFAULT_RFC);
        } catch (Exception e) {
            return DEFAULT_RFC;
        }
    }

    private static void saveRfc(String rfc) {
        try {
            Files.createDirectories(Core.userDir());
            Properties p = new Properties();
            p.setProperty("rfc", rfc);
            try (OutputStream out = Files.newOutputStream(configPath())) {
                p.store(out, "Envio CNSF");
            }
        } catch (Exception ignored) {
            // If the directory is not writable the RFC is simply not remembered.
        }
    }

    public static void main(String[] args) throws Exception {
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        SwingUtilities.invokeLater(() -> {
            EnvioCNSF window = new EnvioCNSF();
            window.setVisible(true);
            window.checkForUpdateInBackground();
        });
    }

    /** Looks for a newer release off the UI thread; any failure is silent so filing never depends on the network. */
    private void checkForUpdateInBackground() {
        if (Core.updateDismissedToday() || !java.awt.Desktop.isDesktopSupported()
                || !java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) return;
        Thread t = new Thread(() -> {
            Core.Update update = Core.checkForUpdate(version(), System.getProperty("os.name", ""));
            if (update != null) SwingUtilities.invokeLater(() -> offerUpdate(update));
        }, "update-check");
        t.setDaemon(true);
        t.start();
    }

    private void offerUpdate(Core.Update update) {
        String os = System.getProperty("os.name", "").toLowerCase().contains("win") ? "Windows" : "Mac";
        String action = update.direct
                ? "Se descargará el archivo para " + os + ". Descomprímelo y abre la versión nueva."
                : "Se abrirá la página de descarga.";
        Object[] options = {"Descargar", "Más tarde"};
        int answer = JOptionPane.showOptionDialog(this,
                "Hay una versión nueva disponible (" + update.version + ").\nUsas la " + version() + ".\n\n"
                        + action + " Tus llaves y tu RFC se conservan.",
                "Versión nueva", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
        if (answer != 0) {
            Core.dismissUpdateToday();
            return;
        }
        try {
            java.awt.Desktop.getDesktop().browse(java.net.URI.create(update.url));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "No se pudo abrir el navegador. Descarga la versión nueva desde:\n" + Core.RELEASES_PAGE,
                    "Versión nueva", JOptionPane.WARNING_MESSAGE);
        }
    }
}
