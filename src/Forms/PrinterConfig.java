package Forms;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;

/**
 * Configuración persistente de la impresora térmica POS (optimizada por defecto
 * para LOPEN LN-POS80-CX: papel 80mm, ancho imprimible 72mm / 576 dots, 48
 * columnas en Fuente A, ESC/POS con cortador automático).
 */
public class PrinterConfig {

    public static final String SETTINGS_FILE = "printer_settings.properties";

    public enum PrintMode {
        /** Envía comandos ESC/POS crudos al spooler de Windows (USB o driver LAN). */
        ESCPOS_USB("ESC/POS Directo (USB / Spooler Windows)"),
        /** Envía comandos ESC/POS crudos por TCP/IP directo al puerto 9100 (Ethernet). */
        ESCPOS_NET("ESC/POS Red (Ethernet IP:9100)"),
        /** Impresión gráfica 80mm vía driver Windows con formato exacto de ticket. */
        GRAPHICS_80MM("Gráfico 80mm (Driver Windows)");

        private final String displayName;

        PrintMode(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }

        public static PrintMode fromString(String value) {
            if (value == null || value.isBlank()) {
                return ESCPOS_USB;
            }
            try {
                return PrintMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return ESCPOS_USB;
            }
        }
    }

    public enum CodePage {
        /** CP850 (Multilingual Latin-1) - ESC t 2. Máxima compatibilidad en LN-POS80-CX. */
        CP850("CP850 - Español / Latin-1 (Recomendado)", 2, "IBM850"),
        /** WPC1252 (Windows-1252) - ESC t 16. */
        WPC1252("WPC1252 - Windows Español", 16, "windows-1252"),
        /** CP858 (Multilingual + Euro) - ESC t 19. */
        CP858("CP858 - Multilingual + Euro", 19, "IBM00858"),
        /** ASCII puro (reemplaza tildes y ñ por letras sin acento). */
        ASCII("ASCII puro (sin tildes, máxima compatibilidad)", 0, "US-ASCII");

        private final String displayName;
        private final int escPosCodeTable;
        private final String javaCharset;

        CodePage(String displayName, int escPosCodeTable, String javaCharset) {
            this.displayName = displayName;
            this.escPosCodeTable = escPosCodeTable;
            this.javaCharset = javaCharset;
        }

        public String getDisplayName() {
            return displayName;
        }

        public int getEscPosCodeTable() {
            return escPosCodeTable;
        }

        public String getJavaCharset() {
            return javaCharset;
        }

        @Override
        public String toString() {
            return displayName;
        }

        public static CodePage fromString(String value) {
            if (value == null || value.isBlank()) {
                return CP850;
            }
            try {
                return CodePage.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return CP850;
            }
        }
    }

    public enum CutMode {
        PARTIAL("Corte parcial (Recomendado)"),
        FULL("Corte completo"),
        NONE("Sin corte automático");

        private final String displayName;

        CutMode(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }

        public static CutMode fromString(String value) {
            if (value == null || value.isBlank()) {
                return PARTIAL;
            }
            try {
                return CutMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return PARTIAL;
            }
        }
    }

    // Valores por defecto optimizados para LOPEN LN-POS80-CX
    private PrintMode mode = PrintMode.ESCPOS_USB;
    private String printerName = "";
    private String networkHost = "192.168.1.100";
    private int networkPort = 9100;
    private int columns = 48; // 72mm / 576 dots -> 48 cols en Fuente A (12x24)
    private CodePage codePage = CodePage.CP850;
    private CutMode cutMode = CutMode.PARTIAL;
    private int feedLinesBeforeCut = 4; // Avance para despejar cuchilla de LN-POS80-CX
    private boolean openCashDrawer = false;
    private boolean printLogo = true;
    private int defaultCopies = 1;

    public PrintMode getMode() {
        return mode;
    }

    public void setMode(PrintMode mode) {
        this.mode = mode == null ? PrintMode.ESCPOS_USB : mode;
    }

    public String getPrinterName() {
        return printerName == null ? "" : printerName;
    }

    public void setPrinterName(String printerName) {
        this.printerName = printerName == null ? "" : printerName.trim();
    }

    public String getNetworkHost() {
        return networkHost == null ? "" : networkHost;
    }

    public void setNetworkHost(String networkHost) {
        this.networkHost = networkHost == null ? "" : networkHost.trim();
    }

    public int getNetworkPort() {
        return networkPort;
    }

    public void setNetworkPort(int networkPort) {
        this.networkPort = (networkPort > 0 && networkPort <= 65535) ? networkPort : 9100;
    }

    public int getColumns() {
        return columns;
    }

    public void setColumns(int columns) {
        if (columns == 32 || columns == 42 || columns == 48) {
            this.columns = columns;
        } else if (columns >= 32 && columns <= 64) {
            this.columns = columns;
        } else {
            this.columns = 48;
        }
    }

    public CodePage getCodePage() {
        return codePage;
    }

    public void setCodePage(CodePage codePage) {
        this.codePage = codePage == null ? CodePage.CP850 : codePage;
    }

    public CutMode getCutMode() {
        return cutMode;
    }

    public void setCutMode(CutMode cutMode) {
        this.cutMode = cutMode == null ? CutMode.PARTIAL : cutMode;
    }

    public int getFeedLinesBeforeCut() {
        return feedLinesBeforeCut;
    }

    public void setFeedLinesBeforeCut(int feedLinesBeforeCut) {
        this.feedLinesBeforeCut = Math.max(0, Math.min(10, feedLinesBeforeCut));
    }

    public boolean isOpenCashDrawer() {
        return openCashDrawer;
    }

    public void setOpenCashDrawer(boolean openCashDrawer) {
        this.openCashDrawer = openCashDrawer;
    }

    public boolean isPrintLogo() {
        return printLogo;
    }

    public void setPrintLogo(boolean printLogo) {
        this.printLogo = printLogo;
    }

    public int getDefaultCopies() {
        return defaultCopies;
    }

    public void setDefaultCopies(int defaultCopies) {
        this.defaultCopies = Math.max(1, Math.min(5, defaultCopies));
    }

    public boolean is80mm() {
        return columns >= 42;
    }

    public String getPaperLabel() {
        return is80mm() ? "80mm" : "58mm";
    }

    public static PrinterConfig load() {
        return load(Paths.get(SETTINGS_FILE));
    }

    public static PrinterConfig load(Path path) {
        PrinterConfig cfg = new PrinterConfig();
        if (path != null && Files.exists(path)) {
            Properties props = new Properties();
            try (FileInputStream fis = new FileInputStream(path.toFile())) {
                props.load(fis);
                cfg.setMode(PrintMode.fromString(props.getProperty("printer.mode")));
                cfg.setPrinterName(props.getProperty("printer.name", ""));
                cfg.setNetworkHost(props.getProperty("printer.host", "192.168.1.100"));
                cfg.setNetworkPort(parseIntOrDefault(props.getProperty("printer.port"), 9100));
                cfg.setColumns(parseIntOrDefault(props.getProperty("printer.columns"), 48));
                cfg.setCodePage(CodePage.fromString(props.getProperty("printer.codepage")));
                cfg.setCutMode(CutMode.fromString(props.getProperty("printer.cut_mode")));
                cfg.setFeedLinesBeforeCut(parseIntOrDefault(props.getProperty("printer.feed_lines"), 4));
                cfg.setOpenCashDrawer(Boolean.parseBoolean(props.getProperty("printer.open_drawer", "false")));
                cfg.setPrintLogo(Boolean.parseBoolean(props.getProperty("printer.print_logo", "true")));
                cfg.setDefaultCopies(parseIntOrDefault(props.getProperty("printer.copies"), 1));
            } catch (Exception ex) {
                DebugLogger.log("PrinterConfig", "No se pudo leer " + path + ": " + ex.getMessage());
            }
        }
        return cfg;
    }

    public void save() throws java.io.IOException {
        save(Paths.get(SETTINGS_FILE));
    }

    public void save(Path path) throws java.io.IOException {
        Properties props = new Properties();
        props.setProperty("printer.mode", mode.name());
        props.setProperty("printer.name", getPrinterName());
        props.setProperty("printer.host", getNetworkHost());
        props.setProperty("printer.port", Integer.toString(networkPort));
        props.setProperty("printer.columns", Integer.toString(columns));
        props.setProperty("printer.codepage", codePage.name());
        props.setProperty("printer.cut_mode", cutMode.name());
        props.setProperty("printer.feed_lines", Integer.toString(feedLinesBeforeCut));
        props.setProperty("printer.open_drawer", Boolean.toString(openCashDrawer));
        props.setProperty("printer.print_logo", Boolean.toString(printLogo));
        props.setProperty("printer.copies", Integer.toString(defaultCopies));
        try (FileOutputStream fos = new FileOutputStream(path.toFile())) {
            props.store(fos, "Sepriet Thermal Printer Settings (LN-POS80-CX)");
        }
    }

    /**
     * Lista los nombres de todas las impresoras instaladas en el sistema operativo.
     */
    public static List<String> listInstalledPrinterNames() {
        List<String> names = new ArrayList<>();
        try {
            PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
            if (services != null) {
                for (PrintService ps : services) {
                    if (ps != null && ps.getName() != null) {
                        names.add(ps.getName());
                    }
                }
            }
        } catch (Exception ex) {
            DebugLogger.log("PrinterConfig", "Error listando impresoras: " + ex.getMessage());
        }
        return names;
    }

    /**
     * Resuelve el {@link PrintService} a utilizar:
     * 1) Impresora configurada explícitamente por nombre (coincidencia exacta o sin mayúsculas).
     * 2) Autodetección prioritaria para LOPEN LN-POS80-CX / POS-80 / POS80 / 80mm / Thermal.
     * 3) Impresora predeterminada del sistema operativo.
     */
    public PrintService resolvePrintService() {
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        if (services == null || services.length == 0) {
            return PrintServiceLookup.lookupDefaultPrintService();
        }

        String target = getPrinterName();
        if (!target.isEmpty()) {
            for (PrintService ps : services) {
                if (ps.getName().equalsIgnoreCase(target)) {
                    return ps;
                }
            }
            for (PrintService ps : services) {
                if (ps.getName().toLowerCase(Locale.ROOT).contains(target.toLowerCase(Locale.ROOT))) {
                    return ps;
                }
            }
        }

        // Autodetección para LOPEN LN-POS80-CX y ticketeras 80mm
        String[] keywords = {
            "ln-pos80-cx", "ln-pos80", "pos80-cx", "lopen",
            "pos-80", "pos80", "80mm", "thermal", "receipt", "ticketera", "xp-80"
        };
        for (String kw : keywords) {
            for (PrintService ps : services) {
                String n = ps.getName().toLowerCase(Locale.ROOT);
                if (n.contains(kw)) {
                    return ps;
                }
            }
        }

        PrintService def = PrintServiceLookup.lookupDefaultPrintService();
        return def != null ? def : services[0];
    }

    private static int parseIntOrDefault(String s, int def) {
        if (s == null || s.isBlank()) {
            return def;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }
}
