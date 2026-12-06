package Forms;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import javax.print.Doc;
import javax.print.DocFlavor;
import javax.print.DocPrintJob;
import javax.print.PrintException;
import javax.print.PrintService;
import javax.print.SimpleDoc;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.JobName;

/**
 * Motor de impresión térmica optimizado para la impresora LOPEN LN-POS80-CX
 * (papel térmico 80mm, área imprimible 72mm / 576 puntos a 203 DPI, ESC/POS,
 * velocidad 230 mm/s, cortador automático, USB + Ethernet, puerto cajón RJ11).
 *
 * Soporta 3 modos de salida:
 *  1) ESC/POS Directo vía spooler Windows (USB / Driver LAN) - recomendado.
 *  2) ESC/POS Directo vía TCP/IP (puerto 9100 Ethernet).
 *  3) Gráfico 80mm (Java2D Printable sin márgenes A4 y con altura exacta del ticket).
 */
public class ThermalPrinterService {

    // Dimensiones físicas LN-POS80-CX en puntos (1 pulgada = 25.4 mm = 72 pt)
    private static final double MM_TO_PT = 72.0 / 25.4;
    private static final double PAPER_WIDTH_80MM_PT = 80.0 * MM_TO_PT;    // ~226.77 pt
    private static final double PRINTABLE_WIDTH_72MM_PT = 72.0 * MM_TO_PT; // ~204.09 pt
    private static final double PAPER_WIDTH_58MM_PT = 58.0 * MM_TO_PT;    // ~164.41 pt
    private static final double PRINTABLE_WIDTH_48MM_PT = 48.0 * MM_TO_PT; // ~136.06 pt

    private static final int SOCKET_TIMEOUT_MS = 4000;
    private static final int LOGO_MONOCHROME_THRESHOLD = 195;
    private static final Map<Integer, byte[]> ESC_POS_LOGO_CACHE = new ConcurrentHashMap<>();
    private static volatile BufferedImage cachedCroppedLogo;
    private static volatile boolean logoLoadAttempted = false;

    // Comandos ESC/POS estándar (compatibles LOPEN LN-POS80-CX)
    private static final byte[] CMD_INIT = {0x1B, 0x40};                    // ESC @
    private static final byte[] CMD_CHARSET_USA = {0x1B, 0x52, 0x00};       // ESC R 0 (ASCII 7-bit estándar)
    private static final byte[] CMD_LINE_SPACING_DEF = {0x1B, 0x32};        // ESC 2
    private static final byte[] CMD_FONT_A = {0x1B, 0x4D, 0x00};            // ESC M 0 (12x24 -> 48 cols en 72mm)
    private static final byte[] CMD_ALIGN_LEFT = {0x1B, 0x61, 0x00};        // ESC a 0
    private static final byte[] CMD_ALIGN_CENTER = {0x1B, 0x61, 0x01};      // ESC a 1
    private static final byte[] CMD_BOLD_ON = {0x1B, 0x45, 0x01};           // ESC E 1
    private static final byte[] CMD_BOLD_OFF = {0x1B, 0x45, 0x00};          // ESC E 0
    private static final byte[] CMD_SIZE_NORMAL = {0x1D, 0x21, 0x00};       // GS ! 0x00 (1x1)
    private static final byte[] CMD_SIZE_DOUBLE_H = {0x1D, 0x21, 0x01};     // GS ! 0x01 (1x2 alto)
    private static final byte[] CMD_SIZE_DOUBLE_WH = {0x1D, 0x21, 0x11};    // GS ! 0x11 (2x2 ancho y alto)
    private static final byte[] CMD_CUT_PARTIAL = {0x1D, 0x56, 0x42, 0x00}; // GS V 66 0 (feed + corte parcial)
    private static final byte[] CMD_CUT_FULL = {0x1D, 0x56, 0x41, 0x00};    // GS V 65 0 (feed + corte total)
    private static final byte[] CMD_CASH_DRAWER = {0x1B, 0x70, 0x00, 0x19, (byte) 0xFA}; // ESC p 0 25 250

    /**
     * Imprime un comprobante utilizando la configuración guardada de impresora.
     */
    public static void printReceipt(ReceiptData receipt, int copies) throws Exception {
        PrinterConfig cfg = PrinterConfig.load();
        printReceipt(receipt, cfg, copies);
    }

    /**
     * Imprime un comprobante con una configuración específica y número de copias.
     */
    public static void printReceipt(ReceiptData receipt, PrinterConfig cfg, int copies) throws Exception {
        if (receipt == null) {
            throw new IllegalArgumentException("No hay datos del comprobante para imprimir.");
        }
        PrinterConfig effectiveCfg = cfg == null ? PrinterConfig.load() : cfg;
        int numCopies = Math.max(1, Math.min(5, copies));
        String jobName = "Sepriet Ticket " + receipt.codComprobante;

        switch (effectiveCfg.getMode()) {
            case ESCPOS_USB: {
                byte[] payload = buildReceiptEscPos(receipt, effectiveCfg, numCopies);
                PrintService service = effectiveCfg.resolvePrintService();
                if (service == null) {
                    throw new PrintException(
                            "No se encontró ninguna impresora instalada en el sistema. Verifique la conexión de la LN-POS80-CX.");
                }
                sendRawToPrintService(payload, service, jobName);
                break;
            }
            case ESCPOS_NET: {
                byte[] payload = buildReceiptEscPos(receipt, effectiveCfg, numCopies);
                sendRawToNetwork(payload, effectiveCfg.getNetworkHost(), effectiveCfg.getNetworkPort());
                break;
            }
            case GRAPHICS_80MM: {
                for (int i = 0; i < numCopies; i++) {
                    printGraphicsTicket(receipt, effectiveCfg, false, jobName);
                }
                break;
            }
        }
    }

    /**
     * Imprime un comprobante mostrando el diálogo de selección de impresora del SO,
     * pero manteniendo el formato optimizado de 80mm sin márgenes A4.
     */
    public static boolean printReceiptWithDialog(ReceiptData receipt, PrinterConfig cfg) throws PrinterException {
        if (receipt == null) {
            throw new IllegalArgumentException("No hay datos del comprobante para imprimir.");
        }
        PrinterConfig effectiveCfg = cfg == null ? PrinterConfig.load() : cfg;
        return printGraphicsTicket(receipt, effectiveCfg, true, "Sepriet Ticket " + receipt.codComprobante);
    }

    /**
     * Imprime un ticket de prueba y calibración para la LOPEN LN-POS80-CX
     * (regla de columnas, acentos españoles, tabla alineada y prueba de cortador).
     */
    public static void printTestTicket(PrinterConfig cfg) throws Exception {
        PrinterConfig effectiveCfg = cfg == null ? PrinterConfig.load() : cfg;
        String jobName = "Sepriet Prueba LN-POS80-CX";
        switch (effectiveCfg.getMode()) {
            case ESCPOS_USB: {
                byte[] payload = buildTestTicketEscPos(effectiveCfg);
                PrintService service = effectiveCfg.resolvePrintService();
                if (service == null) {
                    throw new PrintException("No se encontró ninguna impresora instalada en el sistema.");
                }
                sendRawToPrintService(payload, service, jobName);
                break;
            }
            case ESCPOS_NET: {
                byte[] payload = buildTestTicketEscPos(effectiveCfg);
                sendRawToNetwork(payload, effectiveCfg.getNetworkHost(), effectiveCfg.getNetworkPort());
                break;
            }
            case GRAPHICS_80MM: {
                List<StyledLine> testLines = buildTestLines(effectiveCfg);
                printGraphicsLines(testLines, effectiveCfg, false, jobName);
                break;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Generador ESC/POS optimizado para LN-POS80-CX
    // -------------------------------------------------------------------------

    /**
     * Genera el flujo de bytes ESC/POS completo para el comprobante (con copias).
     */
    public static byte[] buildReceiptEscPos(ReceiptData r, PrinterConfig cfg, int copies) {
        int numCopies = Math.max(1, Math.min(5, copies));
        int cols = cfg.getColumns();
        PrinterConfig.CodePage cp = cfg.getCodePage();
        ByteArrayOutputStream out = new ByteArrayOutputStream(2048);

        for (int copy = 0; copy < numCopies; copy++) {
            writeBytes(out, CMD_INIT);
            writeBytes(out, CMD_CHARSET_USA);
            writeBytes(out, new byte[]{0x1B, 0x74, (byte) cp.getEscPosCodeTable()});
            writeBytes(out, CMD_LINE_SPACING_DEF);
            writeBytes(out, CMD_FONT_A);

            // Logo gráfico al inicio del comprobante (empaquetado en el JAR)
            writeBytes(out, CMD_ALIGN_CENTER);
            boolean logoPrinted = false;
            if (cfg.isPrintLogo()) {
                byte[] logoCmd = getEscPosLogoBytes(cols);
                if (logoCmd != null && logoCmd.length > 0) {
                    writeBytes(out, logoCmd);
                    // Pequeño avance de 2mm (16 dots a 203 DPI) debajo del logo
                    writeBytes(out, new byte[]{0x1B, 0x4A, 0x10});
                    logoPrinted = true;
                }
            }

            // Encabezado empresa
            writeBytes(out, CMD_BOLD_ON);
            if (!logoPrinted) {
                // Sin logo, mostrar el nombre en 2x2 (48/42 cols) o doble alto (32 cols)
                writeBytes(out, cols >= 42 ? CMD_SIZE_DOUBLE_WH : CMD_SIZE_DOUBLE_H);
            }
            writeLine(out, ReceiptData.COMPANY_NAME, cp);
            writeBytes(out, CMD_SIZE_NORMAL);
            writeBytes(out, CMD_BOLD_OFF);
            for (String addrLine : wrapText(ReceiptData.COMPANY_ADDRESS, cols)) {
                writeLine(out, addrLine, cp);
            }

            // Tipo y código de comprobante
            writeBytes(out, CMD_ALIGN_LEFT);
            writeLine(out, repeat('=', cols), cp);
            writeBytes(out, CMD_ALIGN_CENTER);
            writeBytes(out, CMD_BOLD_ON);
            for (String tipoLine : wrapText(r.getTipoLabel(), cols)) {
                writeLine(out, tipoLine, cp);
            }
            writeBytes(out, CMD_SIZE_DOUBLE_H);
            writeLine(out, r.codComprobante, cp);
            writeBytes(out, CMD_SIZE_NORMAL);
            writeBytes(out, CMD_BOLD_OFF);
            if (numCopies > 1) {
                writeLine(out, copy == 0 ? "*** ORIGINAL ***" : "*** COPIA " + (copy + 1) + " ***", cp);
            }

            // Datos del cliente y estado
            writeBytes(out, CMD_ALIGN_LEFT);
            writeLine(out, repeat('=', cols), cp);
            writeWrappedKeyValue(out, "FECHA Y HORA: ", r.fechaFormatted, cols, cp);
            if (r.isFactura()) {
                writeWrappedKeyValue(out, "N° DE RUC: ", r.numRuc, cols, cp);
                writeWrappedKeyValue(out, "RAZON SOCIAL: ", r.razonSocial, cols, cp);
            }
            writeWrappedKeyValue(out, "CLIENTE: ", r.cliente, cols, cp);
            if (!r.dni.isEmpty()) {
                writeWrappedKeyValue(out, "DNI: ", r.dni, cols, cp);
            }
            if (!r.direccion.isEmpty()) {
                writeWrappedKeyValue(out, "DIRECCIÓN: ", r.direccion, cols, cp);
            }
            writeWrappedKeyValue(out, "ESTADO: ", r.estado, cols, cp);
            if (!r.metodoPago.isEmpty()) {
                writeWrappedKeyValue(out, "PAGO: ", r.metodoPago, cols, cp);
            }
            writeBytes(out, CMD_BOLD_ON);
            writeLine(out, formatTwoColumns("DEUDA:", "S/. " + ReceiptData.formatMoney(r.deuda), cols), cp);
            writeBytes(out, CMD_BOLD_OFF);
            writeLine(out, formatTwoColumns("TOTAL ABONADO:", "S/. " + ReceiptData.formatMoney(r.montoAbonado), cols), cp);

            // Sección detalles
            writeLine(out, repeat('-', cols), cp);
            writeBytes(out, CMD_ALIGN_CENTER);
            writeBytes(out, CMD_BOLD_ON);
            writeLine(out, "DETALLES", cp);
            writeBytes(out, CMD_BOLD_OFF);
            writeBytes(out, CMD_ALIGN_LEFT);
            writeLine(out, repeat('-', cols), cp);

            if (cols >= 42) {
                writeBytes(out, CMD_BOLD_ON);
                writeLine(out, formatDetailHeader(cols), cp);
                writeBytes(out, CMD_BOLD_OFF);
                writeLine(out, repeat('-', cols), cp);

                for (ReceiptData.DetailLine d : r.detalles) {
                    for (String row : formatDetailRowWide(d, cols)) {
                        writeLine(out, row, cp);
                    }
                }
            } else {
                // Diseño compacto para 58mm (32 cols)
                writeBytes(out, CMD_BOLD_ON);
                writeLine(out, formatTwoColumns("SERVICIO", "TOTAL", cols), cp);
                writeBytes(out, CMD_BOLD_OFF);
                writeLine(out, repeat('-', cols), cp);
                for (ReceiptData.DetailLine d : r.detalles) {
                    for (String wrapped : wrapText(d.servicio, cols)) {
                        writeLine(out, wrapped, cp);
                    }
                    String qtyPrice = "  " + ReceiptData.formatMoney(d.pesoKg) + "kg x "
                            + ReceiptData.formatMoney(d.costoKilo);
                    writeLine(out, formatTwoColumns(qtyPrice, ReceiptData.formatMoney(d.total), cols), cp);
                }
            }

            // Totales
            writeLine(out, repeat('-', cols), cp);
            if (r.isFactura()) {
                writeLine(out, formatTwoColumns("SUBTOTAL:", "S/. " + ReceiptData.formatMoney(r.subtotal), cols), cp);
                writeLine(out, formatTwoColumns("IGV 18%:", "S/. " + ReceiptData.formatMoney(r.igv), cols), cp);
            }
            if (r.discountAmount > 0.0) {
                writeLine(out, formatTwoColumns("TOTAL SIN DESCUENTO:",
                        "S/. " + ReceiptData.formatMoney(r.calcTotal), cols), cp);
                writeLine(out, formatTwoColumns(
                        "DESCUENTO (" + ReceiptData.formatMoney(r.descuentoPercent) + "%):",
                        "-S/. " + ReceiptData.formatMoney(r.discountAmount), cols), cp);
                writeLine(out, repeat('=', cols), cp);
                writeBytes(out, CMD_BOLD_ON);
                writeBytes(out, CMD_SIZE_DOUBLE_H);
                writeLine(out, formatTwoColumns("TOTAL CON DSCT.:",
                        "S/. " + ReceiptData.formatMoney(r.totalAfterDiscount), cols), cp);
                writeBytes(out, CMD_SIZE_NORMAL);
                writeBytes(out, CMD_BOLD_OFF);
            } else {
                writeLine(out, repeat('=', cols), cp);
                writeBytes(out, CMD_BOLD_ON);
                writeBytes(out, CMD_SIZE_DOUBLE_H);
                writeLine(out, formatTwoColumns("TOTAL A PAGAR:",
                        "S/. " + ReceiptData.formatMoney(r.totalAfterDiscount), cols), cp);
                writeBytes(out, CMD_SIZE_NORMAL);
                writeBytes(out, CMD_BOLD_OFF);
            }
            writeLine(out, repeat('=', cols), cp);

            // Pie de página y aviso legal
            writeBytes(out, CMD_ALIGN_CENTER);
            writeBytes(out, CMD_BOLD_ON);
            writeLine(out, "¡Gracias por su preferencia!", cp);
            writeLine(out, "", cp);
            for (String noticeLine : buildNoticeLines(r.maxDiasRecojo, cols)) {
                writeLine(out, noticeLine, cp);
            }
            writeBytes(out, CMD_BOLD_OFF);
            writeBytes(out, CMD_ALIGN_LEFT);

            // Pulso de cajón de dinero solo en la primera copia si está habilitado
            if (copy == 0 && cfg.isOpenCashDrawer()) {
                writeBytes(out, CMD_CASH_DRAWER);
            }

            // Avance para despejar la cuchilla y corte automático
            int feed = cfg.getFeedLinesBeforeCut();
            if (feed > 0) {
                writeBytes(out, new byte[]{0x1B, 0x64, (byte) feed});
            }
            if (cfg.getCutMode() == PrinterConfig.CutMode.PARTIAL) {
                writeBytes(out, CMD_CUT_PARTIAL);
            } else if (cfg.getCutMode() == PrinterConfig.CutMode.FULL) {
                writeBytes(out, CMD_CUT_FULL);
            }
        }

        return out.toByteArray();
    }

    /**
     * Genera ticket ESC/POS de prueba y calibración para verificar columnas,
     * codificación en español y cortador automático en LN-POS80-CX.
     */
    public static byte[] buildTestTicketEscPos(PrinterConfig cfg) {
        int cols = cfg.getColumns();
        PrinterConfig.CodePage cp = cfg.getCodePage();
        ByteArrayOutputStream out = new ByteArrayOutputStream(1024);

        writeBytes(out, CMD_INIT);
        writeBytes(out, CMD_CHARSET_USA);
        writeBytes(out, new byte[]{0x1B, 0x74, (byte) cp.getEscPosCodeTable()});
        writeBytes(out, CMD_LINE_SPACING_DEF);
        writeBytes(out, CMD_FONT_A);

        writeBytes(out, CMD_ALIGN_CENTER);
        boolean logoPrinted = false;
        if (cfg.isPrintLogo()) {
            byte[] logoCmd = getEscPosLogoBytes(cols);
            if (logoCmd != null && logoCmd.length > 0) {
                writeBytes(out, logoCmd);
                writeBytes(out, new byte[]{0x1B, 0x4A, 0x10});
                logoPrinted = true;
            }
        }
        writeBytes(out, CMD_BOLD_ON);
        if (!logoPrinted) {
            writeBytes(out, cols >= 42 ? CMD_SIZE_DOUBLE_WH : CMD_SIZE_DOUBLE_H);
        }
        writeLine(out, ReceiptData.COMPANY_NAME, cp);
        writeBytes(out, CMD_SIZE_NORMAL);
        writeLine(out, "PRUEBA DE IMPRESORA LN-POS80-CX", cp);
        writeBytes(out, CMD_BOLD_OFF);

        writeBytes(out, CMD_ALIGN_LEFT);
        writeLine(out, repeat('=', cols), cp);
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
        writeLine(out, formatTwoColumns("FECHA:", now, cols), cp);
        writeLine(out, formatTwoColumns("MODO:", cfg.getMode().name(), cols), cp);
        writeLine(out, formatTwoColumns("ANCHO:", cfg.getPaperLabel() + " (" + cols + " cols)", cols), cp);
        writeLine(out, formatTwoColumns("CODIFICACION:", cp.name(), cols), cp);
        writeLine(out, formatTwoColumns("CORTE AUTO:", cfg.getCutMode().name(), cols), cp);
        writeLine(out, repeat('-', cols), cp);

        // Regla de calibración exacta
        writeBytes(out, CMD_BOLD_ON);
        writeLine(out, "REGLA DE COLUMNAS (" + cols + "):", cp);
        writeBytes(out, CMD_BOLD_OFF);
        writeLine(out, buildRuler(cols), cp);
        writeLine(out, repeat('-', cols), cp);

        // Prueba de caracteres españoles
        writeLine(out, "ESPANOL: áéíóú ÁÉÍÓÚ ñÑ üÜ ¿¡ ° S/.", cp);
        writeLine(out, repeat('-', cols), cp);

        // Prueba de tabla
        if (cols >= 42) {
            writeBytes(out, CMD_BOLD_ON);
            writeLine(out, formatDetailHeader(cols), cp);
            writeBytes(out, CMD_BOLD_OFF);
            ReceiptData.DetailLine sample = new ReceiptData.DetailLine("LAVADO Y PLANCHADO NORMAL", 4.5, 6.0);
            for (String row : formatDetailRowWide(sample, cols)) {
                writeLine(out, row, cp);
            }
        }
        writeLine(out, repeat('=', cols), cp);
        writeBytes(out, CMD_ALIGN_CENTER);
        writeBytes(out, CMD_BOLD_ON);
        writeBytes(out, CMD_SIZE_DOUBLE_H);
        writeLine(out, "IMPRESION OK!", cp);
        writeBytes(out, CMD_SIZE_NORMAL);
        writeBytes(out, CMD_BOLD_OFF);

        int feed = cfg.getFeedLinesBeforeCut();
        if (feed > 0) {
            writeBytes(out, new byte[]{0x1B, 0x64, (byte) feed});
        }
        if (cfg.getCutMode() == PrinterConfig.CutMode.PARTIAL) {
            writeBytes(out, CMD_CUT_PARTIAL);
        } else if (cfg.getCutMode() == PrinterConfig.CutMode.FULL) {
            writeBytes(out, CMD_CUT_FULL);
        }
        return out.toByteArray();
    }

    // -------------------------------------------------------------------------
    // Transporte RAW (USB Spooler Windows / Ethernet Puerto 9100)
    // -------------------------------------------------------------------------

    private static void sendRawToPrintService(byte[] data, PrintService service, String jobName)
            throws PrintException {
        DocFlavor flavor = DocFlavor.BYTE_ARRAY.AUTOSENSE;
        DocPrintJob job = service.createPrintJob();
        Doc doc = new SimpleDoc(data, flavor, null);
        PrintRequestAttributeSet attrs = new HashPrintRequestAttributeSet();
        attrs.add(new JobName(jobName, null));
        job.print(doc, attrs);
    }

    private static void sendRawToNetwork(byte[] data, String host, int port) throws IOException {
        if (host == null || host.isBlank()) {
            throw new IOException("Configure la dirección IP de la impresora LN-POS80-CX.");
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host.trim(), port), SOCKET_TIMEOUT_MS);
            socket.setSoTimeout(SOCKET_TIMEOUT_MS);
            OutputStream os = socket.getOutputStream();
            os.write(data);
            os.flush();
        }
    }

    // -------------------------------------------------------------------------
    // Modo Gráfico 80mm (Java2D Printable exacto, sin márgenes A4)
    // -------------------------------------------------------------------------

    static class StyledLine {
        final String text;
        final boolean bold;
        final boolean centered;
        final float fontScale;

        StyledLine(String text, boolean bold, boolean centered, float fontScale) {
            this.text = text == null ? "" : text;
            this.bold = bold;
            this.centered = centered;
            this.fontScale = fontScale;
        }
    }

    private static boolean printGraphicsTicket(ReceiptData r, PrinterConfig cfg, boolean showDialog, String jobName)
            throws PrinterException {
        List<StyledLine> lines = buildReceiptLines(r, cfg.getColumns());
        return printGraphicsLines(lines, cfg, showDialog, jobName);
    }

    private static boolean printGraphicsLines(List<StyledLine> lines, PrinterConfig cfg, boolean showDialog,
            String jobName) throws PrinterException {
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName(jobName);

        PrintService service = cfg.resolvePrintService();
        if (service != null) {
            try {
                job.setPrintService(service);
            } catch (PrinterException ignore) {
            }
        }

        double paperW = cfg.is80mm() ? PAPER_WIDTH_80MM_PT : PAPER_WIDTH_58MM_PT;
        double printableW = cfg.is80mm() ? PRINTABLE_WIDTH_72MM_PT : PRINTABLE_WIDTH_48MM_PT;
        double marginX = Math.max(0.0, (paperW - printableW) / 2.0);
        double baseFontPt = computeGraphicsFontSize(printableW, cfg.getColumns());

        BufferedImage logoImg = cfg.isPrintLogo() ? loadCroppedLogo() : null;
        double logoHeightPt = 0.0;
        if (logoImg != null && logoImg.getWidth() > 0) {
            double logoTargetW = printableW * 0.78;
            logoHeightPt = (logoTargetW * logoImg.getHeight() / logoImg.getWidth()) + 8.0;
        }

        // Calcular altura exacta del ticket para evitar papel en blanco sobrante
        double estimatedHeightPt = 16.0 + logoHeightPt;
        for (StyledLine l : lines) {
            estimatedHeightPt += (baseFontPt * l.fontScale) * 1.32;
        }
        estimatedHeightPt += 24.0;

        Paper paper = new Paper();
        paper.setSize(paperW, Math.max(120.0, estimatedHeightPt));
        paper.setImageableArea(marginX, 4.0, printableW, Math.max(112.0, estimatedHeightPt - 8.0));

        PageFormat pf = job.defaultPage();
        pf.setOrientation(PageFormat.PORTRAIT);
        pf.setPaper(paper);

        TicketPrintable printable = new TicketPrintable(lines, cfg.getColumns(), logoImg);
        job.setPrintable(printable, pf);

        if (showDialog && !job.printDialog()) {
            return false;
        }
        job.print();
        return true;
    }

    private static double computeGraphicsFontSize(double printableWidthPt, int cols) {
        // En fuente Monospaced, el ancho de 1 carácter es ~0.60 * fontSize
        double size = printableWidthPt / (cols * 0.605);
        return Math.max(6.5, Math.min(9.5, size));
    }

    static class TicketPrintable implements Printable {
        private final List<StyledLine> lines;
        private final int cols;
        private final BufferedImage logoImg;

        TicketPrintable(List<StyledLine> lines, int cols) {
            this(lines, cols, null);
        }

        TicketPrintable(List<StyledLine> lines, int cols, BufferedImage logoImg) {
            this.lines = lines;
            this.cols = cols;
            this.logoImg = logoImg;
        }

        @Override
        public int print(Graphics graphics, PageFormat pageFormat, int pageIndex) {
            if (pageIndex > 0) {
                return NO_SUCH_PAGE;
            }
            Graphics2D g2 = (Graphics2D) graphics;
            // Desactivar antialiasing suavizado para nitidez 1-bit en cabezal térmico de 203 DPI
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g2.setColor(Color.BLACK);

            double xStart = pageFormat.getImageableX();
            double yCursor = pageFormat.getImageableY() + 2.0;
            double width = pageFormat.getImageableWidth();

            // Dibujar logo centrado al inicio del comprobante si está habilitado
            if (logoImg != null && logoImg.getWidth() > 0 && logoImg.getHeight() > 0) {
                int drawW = (int) Math.round(width * 0.78);
                int drawH = Math.max(1, (int) Math.round((double) drawW * logoImg.getHeight() / logoImg.getWidth()));
                int drawX = (int) Math.round(xStart + Math.max(0.0, (width - drawW) / 2.0));
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.drawImage(logoImg, drawX, (int) Math.round(yCursor), drawW, drawH, null);
                yCursor += drawH + 6.0;
            }

            // Ajustar tamaño de fuente con FontMetrics real para que `cols` caracteres quepan exactos
            float baseSize = (float) computeGraphicsFontSize(width, cols);
            Font probe = new Font(Font.MONOSPACED, Font.PLAIN, 10);
            FontMetrics fmProbe = g2.getFontMetrics(probe);
            double charRatio = fmProbe.charWidth('W') / 10.0;
            if (charRatio > 0.1) {
                baseSize = (float) Math.max(6.0, Math.min(9.5, (width - 2.0) / (cols * charRatio)));
            }

            for (StyledLine line : lines) {
                int style = line.bold ? Font.BOLD : Font.PLAIN;
                Font f = new Font(Font.MONOSPACED, style, 10).deriveFont(baseSize * line.fontScale);
                g2.setFont(f);
                FontMetrics fm = g2.getFontMetrics();
                yCursor += fm.getAscent();

                float drawX = (float) xStart;
                if (line.centered) {
                    int tw = fm.stringWidth(line.text);
                    drawX = (float) (xStart + Math.max(0.0, (width - tw) / 2.0));
                }
                g2.drawString(line.text, drawX, (float) yCursor);
                yCursor += fm.getDescent() + Math.max(1.0, fm.getLeading() + 1.2);
            }
            return PAGE_EXISTS;
        }
    }

    static List<StyledLine> buildReceiptLines(ReceiptData r, int cols) {
        List<StyledLine> lines = new ArrayList<>();
        lines.add(new StyledLine(ReceiptData.COMPANY_NAME, true, true, 1.35f));
        for (String addrLine : wrapText(ReceiptData.COMPANY_ADDRESS, cols)) {
            lines.add(new StyledLine(addrLine, false, true, 0.95f));
        }
        lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));
        for (String tipoLine : wrapText(r.getTipoLabel(), cols)) {
            lines.add(new StyledLine(tipoLine, true, true, 1.0f));
        }
        lines.add(new StyledLine(r.codComprobante, true, true, 1.25f));
        lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));

        addWrappedKeyValueLines(lines, "FECHA Y HORA: ", r.fechaFormatted, cols, false);
        if (r.isFactura()) {
            addWrappedKeyValueLines(lines, "N° DE RUC: ", r.numRuc, cols, false);
            addWrappedKeyValueLines(lines, "RAZON SOCIAL: ", r.razonSocial, cols, false);
        }
        addWrappedKeyValueLines(lines, "CLIENTE: ", r.cliente, cols, false);
        if (!r.dni.isEmpty()) {
            addWrappedKeyValueLines(lines, "DNI: ", r.dni, cols, false);
        }
        if (!r.direccion.isEmpty()) {
            addWrappedKeyValueLines(lines, "DIRECCIÓN: ", r.direccion, cols, false);
        }
        addWrappedKeyValueLines(lines, "ESTADO: ", r.estado, cols, false);
        if (!r.metodoPago.isEmpty()) {
            addWrappedKeyValueLines(lines, "PAGO: ", r.metodoPago, cols, false);
        }
        lines.add(new StyledLine(formatTwoColumns("DEUDA:", "S/. " + ReceiptData.formatMoney(r.deuda), cols),
                true, false, 1.0f));
        lines.add(new StyledLine(
                formatTwoColumns("TOTAL ABONADO:", "S/. " + ReceiptData.formatMoney(r.montoAbonado), cols),
                false, false, 1.0f));

        lines.add(new StyledLine(repeat('-', cols), false, false, 1.0f));
        lines.add(new StyledLine("DETALLES", true, true, 1.0f));
        lines.add(new StyledLine(repeat('-', cols), false, false, 1.0f));

        if (cols >= 42) {
            lines.add(new StyledLine(formatDetailHeader(cols), true, false, 1.0f));
            lines.add(new StyledLine(repeat('-', cols), false, false, 1.0f));
            for (ReceiptData.DetailLine d : r.detalles) {
                for (String row : formatDetailRowWide(d, cols)) {
                    lines.add(new StyledLine(row, false, false, 1.0f));
                }
            }
        } else {
            lines.add(new StyledLine(formatTwoColumns("SERVICIO", "TOTAL", cols), true, false, 1.0f));
            lines.add(new StyledLine(repeat('-', cols), false, false, 1.0f));
            for (ReceiptData.DetailLine d : r.detalles) {
                for (String w : wrapText(d.servicio, cols)) {
                    lines.add(new StyledLine(w, false, false, 1.0f));
                }
                String qtyPrice = "  " + ReceiptData.formatMoney(d.pesoKg) + "kg x "
                        + ReceiptData.formatMoney(d.costoKilo);
                lines.add(new StyledLine(formatTwoColumns(qtyPrice, ReceiptData.formatMoney(d.total), cols),
                        false, false, 1.0f));
            }
        }

        lines.add(new StyledLine(repeat('-', cols), false, false, 1.0f));
        if (r.isFactura()) {
            lines.add(new StyledLine(formatTwoColumns("SUBTOTAL:", "S/. " + ReceiptData.formatMoney(r.subtotal), cols),
                    false, false, 1.0f));
            lines.add(new StyledLine(formatTwoColumns("IGV 18%:", "S/. " + ReceiptData.formatMoney(r.igv), cols),
                    false, false, 1.0f));
        }
        if (r.discountAmount > 0.0) {
            lines.add(new StyledLine(
                    formatTwoColumns("TOTAL SIN DESCUENTO:", "S/. " + ReceiptData.formatMoney(r.calcTotal), cols),
                    false, false, 1.0f));
            lines.add(new StyledLine(
                    formatTwoColumns("DESCUENTO (" + ReceiptData.formatMoney(r.descuentoPercent) + "%):",
                            "-S/. " + ReceiptData.formatMoney(r.discountAmount), cols),
                    false, false, 1.0f));
            lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));
            lines.add(new StyledLine(
                    formatTwoColumns("TOTAL CON DSCT.:", "S/. " + ReceiptData.formatMoney(r.totalAfterDiscount), cols),
                    true, false, 1.15f));
        } else {
            lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));
            lines.add(new StyledLine(
                    formatTwoColumns("TOTAL A PAGAR:", "S/. " + ReceiptData.formatMoney(r.totalAfterDiscount), cols),
                    true, false, 1.15f));
        }
        lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));
        lines.add(new StyledLine("¡Gracias por su preferencia!", true, true, 1.0f));
        lines.add(new StyledLine("", false, true, 0.7f));
        for (String n : buildNoticeLines(r.maxDiasRecojo, cols)) {
            lines.add(new StyledLine(n, true, true, 0.90f));
        }
        return lines;
    }

    private static List<StyledLine> buildTestLines(PrinterConfig cfg) {
        int cols = cfg.getColumns();
        List<StyledLine> lines = new ArrayList<>();
        lines.add(new StyledLine(ReceiptData.COMPANY_NAME, true, true, 1.3f));
        lines.add(new StyledLine("PRUEBA DE IMPRESORA LN-POS80-CX", true, true, 1.0f));
        lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));
        lines.add(new StyledLine(formatTwoColumns("MODO:", cfg.getMode().name(), cols), false, false, 1.0f));
        lines.add(new StyledLine(formatTwoColumns("ANCHO:", cfg.getPaperLabel() + " (" + cols + " cols)", cols),
                false, false, 1.0f));
        lines.add(new StyledLine(repeat('-', cols), false, false, 1.0f));
        lines.add(new StyledLine("REGLA DE COLUMNAS (" + cols + "):", true, false, 1.0f));
        lines.add(new StyledLine(buildRuler(cols), false, false, 1.0f));
        lines.add(new StyledLine("ESPANOL: áéíóú ÁÉÍÓÚ ñÑ üÜ ¿¡ ° S/.", false, false, 1.0f));
        lines.add(new StyledLine(repeat('=', cols), false, false, 1.0f));
        lines.add(new StyledLine("IMPRESION OK!", true, true, 1.2f));
        return lines;
    }

    // -------------------------------------------------------------------------
    // Helpers de formateo de columnas y envoltura de texto
    // -------------------------------------------------------------------------

    static String formatDetailHeader(int cols) {
        int[] widths = detailColumnWidths(cols);
        return padRight("SERVICIO", widths[0]) + " "
                + padLeft("PESO", widths[1]) + " "
                + padLeft("C/KG", widths[2]) + " "
                + padLeft("TOTAL", widths[3]);
    }

    static List<String> formatDetailRowWide(ReceiptData.DetailLine d, int cols) {
        int[] widths = detailColumnWidths(cols);
        List<String> wrappedServ = wrapText(d.servicio, widths[0]);
        if (wrappedServ.isEmpty()) {
            wrappedServ.add("");
        }
        String pesoStr = ReceiptData.formatMoney(d.pesoKg);
        String precioStr = ReceiptData.formatMoney(d.costoKilo);
        String totalStr = ReceiptData.formatMoney(d.total);

        List<String> rows = new ArrayList<>();
        rows.add(padRight(wrappedServ.get(0), widths[0]) + " "
                + padLeft(pesoStr, widths[1]) + " "
                + padLeft(precioStr, widths[2]) + " "
                + padLeft(totalStr, widths[3]));
        for (int i = 1; i < wrappedServ.size(); i++) {
            rows.add(wrappedServ.get(i));
        }
        return rows;
    }

    /**
     * Calcula anchos [servicio, peso, costoKg, total] cuya suma + 3 espacios == cols.
     */
    static int[] detailColumnWidths(int cols) {
        if (cols >= 48) {
            // 22 + 1 + 7 + 1 + 7 + 1 + 9 = 48 (espacio extra va a servicio)
            int serv = cols - 26;
            return new int[]{serv, 7, 7, 9};
        }
        // 42 cols: 18 + 1 + 6 + 1 + 7 + 1 + 8 = 42
        int serv = Math.max(12, cols - 24);
        return new int[]{serv, 6, 7, 8};
    }

    static String formatTwoColumns(String left, String right, int cols) {
        String l = left == null ? "" : left;
        String r = right == null ? "" : right;
        int space = cols - l.length() - r.length();
        if (space >= 1) {
            return l + repeat(' ', space) + r;
        }
        int maxLeft = Math.max(0, cols - r.length() - 1);
        if (maxLeft == 0) {
            return r.length() > cols ? r.substring(0, cols) : r;
        }
        return l.substring(0, Math.min(l.length(), maxLeft)) + " " + r;
    }

    static List<String> buildNoticeLines(int maxDiasRecojo, int cols) {
        List<String> result = new ArrayList<>();
        result.addAll(wrapText("El tiempo máximo para recoger su prenda es de " + maxDiasRecojo + " días.", cols));
        result.addAll(wrapText("De no recoger en " + maxDiasRecojo + " días se aplicara penalidad.", cols));
        result.addAll(wrapText("Una vez retirada la prenda o reparación, no se aceptarán reclamos.", cols));
        return result;
    }

    static List<String> wrapText(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return lines;
        }
        int width = Math.max(8, maxWidth);
        String[] words = text.trim().split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            if (word.length() > width) {
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                int idx = 0;
                while (idx < word.length()) {
                    int end = Math.min(idx + width, word.length());
                    lines.add(word.substring(idx, end));
                    idx = end;
                }
            } else if (current.length() == 0) {
                current.append(word);
            } else if (current.length() + 1 + word.length() <= width) {
                current.append(' ').append(word);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    private static void writeWrappedKeyValue(ByteArrayOutputStream out, String key, String value, int cols,
            PrinterConfig.CodePage cp) {
        String full = key + (value == null ? "" : value.trim());
        List<String> wrapped = wrapText(full, cols);
        if (wrapped.isEmpty()) {
            writeLine(out, key.trim(), cp);
            return;
        }
        for (String line : wrapped) {
            writeLine(out, line, cp);
        }
    }

    private static void addWrappedKeyValueLines(List<StyledLine> lines, String key, String value, int cols,
            boolean bold) {
        String full = key + (value == null ? "" : value.trim());
        List<String> wrapped = wrapText(full, cols);
        if (wrapped.isEmpty()) {
            lines.add(new StyledLine(key.trim(), bold, false, 1.0f));
            return;
        }
        for (String line : wrapped) {
            lines.add(new StyledLine(line, bold, false, 1.0f));
        }
    }

    static String buildRuler(int cols) {
        StringBuilder sb = new StringBuilder(cols);
        for (int i = 1; i <= cols; i++) {
            sb.append(i % 10);
        }
        return sb.toString();
    }

    private static String padRight(String s, int width) {
        String v = s == null ? "" : s;
        if (v.length() >= width) {
            return v.substring(0, width);
        }
        return v + repeat(' ', width - v.length());
    }

    private static String padLeft(String s, int width) {
        String v = s == null ? "" : s;
        if (v.length() >= width) {
            return v.substring(0, width);
        }
        return repeat(' ', width - v.length()) + v;
    }

    private static String repeat(char c, int count) {
        if (count <= 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    // -------------------------------------------------------------------------
    // Rasterizador de logo empaquetado -> ESC/POS GS v 0 (203 DPI monocromo)
    // -------------------------------------------------------------------------

    static int logoTargetWidthDots(int cols) {
        if (cols >= 48) {
            return 448; // 56mm centrado sobre cabezal de 72mm (576 dots)
        }
        if (cols >= 42) {
            return 400; // 50mm
        }
        return 320; // 40mm para rollo 58mm (384 dots)
    }

    /**
     * Obtiene (y cachea) los bytes ESC/POS GS v 0 del logo empaquetado para el ancho dado.
     */
    public static byte[] getEscPosLogoBytes(int cols) {
        int targetDots = (logoTargetWidthDots(cols) / 8) * 8;
        byte[] cached = ESC_POS_LOGO_CACHE.get(targetDots);
        if (cached != null) {
            return cached;
        }
        BufferedImage mono = renderMonochromeLogo(targetDots);
        if (mono == null) {
            return null;
        }
        byte[] encoded = encodeEscPosRasterImage(mono);
        ESC_POS_LOGO_CACHE.put(targetDots, encoded);
        return encoded;
    }

    /**
     * Carga el logo desde el recurso empaquetado en el JAR y recorta bordes blancos vacíos.
     */
    static BufferedImage loadCroppedLogo() {
        if (!logoLoadAttempted) {
            synchronized (ThermalPrinterService.class) {
                if (!logoLoadAttempted) {
                    try (InputStream is = ThermalPrinterService.class.getResourceAsStream(ReceiptData.LOGO_RESOURCE)) {
                        if (is != null) {
                            BufferedImage raw = ImageIO.read(is);
                            if (raw != null) {
                                cachedCroppedLogo = cropWhiteMargins(compositeOnWhite(raw));
                            }
                        }
                    } catch (Exception ex) {
                        DebugLogger.log("ThermalPrinterService", "No se pudo cargar logo: " + ex.getMessage());
                    } finally {
                        logoLoadAttempted = true;
                    }
                }
            }
        }
        return cachedCroppedLogo;
    }

    static BufferedImage renderMonochromeLogo(int targetWidthDots) {
        BufferedImage cropped = loadCroppedLogo();
        if (cropped == null || cropped.getWidth() <= 0 || cropped.getHeight() <= 0) {
            return null;
        }
        int w = Math.max(8, (targetWidthDots / 8) * 8);
        int h = Math.max(8, (int) Math.round((double) w * cropped.getHeight() / cropped.getWidth()));

        BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(cropped, 0, 0, w, h, null);
        g.dispose();

        BufferedImage mono = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = scaled.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int gr = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int lum = (int) (0.299 * r + 0.587 * gr + 0.114 * b);
                mono.setRGB(x, y, lum < LOGO_MONOCHROME_THRESHOLD ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        return mono;
    }

    private static BufferedImage compositeOnWhite(BufferedImage src) {
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, src.getWidth(), src.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private static BufferedImage cropWhiteMargins(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                if (r < 245 || g < 245 || b < 245) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            return img;
        }
        int pad = 2;
        minX = Math.max(0, minX - pad);
        minY = Math.max(0, minY - pad);
        maxX = Math.min(w - 1, maxX + pad);
        maxY = Math.min(h - 1, maxY + pad);
        return img.getSubimage(minX, minY, (maxX - minX) + 1, (maxY - minY) + 1);
    }

    /**
     * Codifica una imagen binaria (1-bit) al comando estándar ESC/POS GS v 0
     * (1D 76 30 00 xL xH yL yH [datos]) soportado por LOPEN LN-POS80-CX.
     */
    static byte[] encodeEscPosRasterImage(BufferedImage mono) {
        int width = mono.getWidth();
        int height = mono.getHeight();
        int widthBytes = (width + 7) / 8;

        ByteArrayOutputStream out = new ByteArrayOutputStream(8 + widthBytes * height);
        out.write(0x1D); // GS
        out.write(0x76); // v
        out.write(0x30); // 0
        out.write(0x00); // m = 0 (normal 203x203 DPI)
        out.write(widthBytes & 0xFF);
        out.write((widthBytes >> 8) & 0xFF);
        out.write(height & 0xFF);
        out.write((height >> 8) & 0xFF);

        for (int y = 0; y < height; y++) {
            for (int xByte = 0; xByte < widthBytes; xByte++) {
                int b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = xByte * 8 + bit;
                    if (x < width) {
                        int pixel = mono.getRGB(x, y) & 0xFFFFFF;
                        if (pixel == 0) { // negro -> encender punto térmico
                            b |= (1 << (7 - bit));
                        }
                    }
                }
                out.write(b);
            }
        }
        return out.toByteArray();
    }

    // -------------------------------------------------------------------------
    // Codificador autónomo Unicode -> CP850 / CP858 / WPC1252 / ASCII
    // (No depende del módulo jdk.charsets en runtimes jlink/jpackage reducidos)
    // -------------------------------------------------------------------------

    private static void writeBytes(ByteArrayOutputStream out, byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }

    private static void writeLine(ByteArrayOutputStream out, String text, PrinterConfig.CodePage cp) {
        byte[] encoded = encodeText(text == null ? "" : text, cp);
        out.write(encoded, 0, encoded.length);
        out.write(0x0A); // LF
    }

    /**
     * Codifica texto Unicode a los bytes exactos de la tabla de caracteres ESC/POS.
     */
    public static byte[] encodeText(String text, PrinterConfig.CodePage cp) {
        if (text == null || text.isEmpty()) {
            return new byte[0];
        }
        if (cp == PrinterConfig.CodePage.ASCII) {
            String ascii = stripAccents(text);
            byte[] res = new byte[ascii.length()];
            for (int i = 0; i < ascii.length(); i++) {
                char c = ascii.charAt(i);
                res[i] = (c >= 0x20 && c <= 0x7E) ? (byte) c : (byte) '?';
            }
            return res;
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x20 && c <= 0x7E) {
                out.write((byte) c);
            } else if (c == '\n' || c == '\r' || c == '\t') {
                out.write((byte) c);
            } else if (cp == PrinterConfig.CodePage.WPC1252) {
                int b = mapWpc1252(c);
                if (b >= 0) {
                    out.write((byte) b);
                } else {
                    writeAsciiFallback(out, c);
                }
            } else {
                // CP850 o CP858 (idéntico salvo 0xD5 = € en CP858)
                int b = mapCp850(c, cp == PrinterConfig.CodePage.CP858);
                if (b >= 0) {
                    out.write((byte) b);
                } else {
                    writeAsciiFallback(out, c);
                }
            }
        }
        return out.toByteArray();
    }

    private static int mapCp850(char c, boolean isCp858) {
        switch (c) {
            case 'Ç': return 0x80;
            case 'ü': return 0x81;
            case 'é': return 0x82;
            case 'â': return 0x83;
            case 'ä': return 0x84;
            case 'à': return 0x85;
            case 'ç': return 0x87;
            case 'ê': return 0x88;
            case 'ë': return 0x89;
            case 'è': return 0x8A;
            case 'ï': return 0x8B;
            case 'î': return 0x8C;
            case 'ì': return 0x8D;
            case 'Ä': return 0x8E;
            case 'É': return 0x90;
            case 'ô': return 0x93;
            case 'ö': return 0x94;
            case 'ò': return 0x95;
            case 'û': return 0x96;
            case 'ù': return 0x97;
            case 'Ö': return 0x99;
            case 'Ü': return 0x9A;
            case 'á': return 0xA0;
            case 'í': return 0xA1;
            case 'ó': return 0xA2;
            case 'ú': return 0xA3;
            case 'ñ': return 0xA4;
            case 'Ñ': return 0xA5;
            case 'ª': return 0xA6;
            case 'º': return 0xA7;
            case '¿': return 0xA8;
            case '¡': return 0xAD;
            case 'Á': return 0xB5;
            case 'Â': return 0xB6;
            case 'À': return 0xB7;
            case '€': return isCp858 ? 0xD5 : -1;
            case 'Í': return 0xD6;
            case 'Ó': return 0xE0;
            case 'Ú': return 0xE9;
            case '°': return 0xF8;
            case '·': return 0xFA;
            default:  return -1;
        }
    }

    private static int mapWpc1252(char c) {
        if (c == '€') {
            return 0x80;
        }
        if (c >= 0xA0 && c <= 0xFF) {
            return c;
        }
        return -1;
    }

    private static void writeAsciiFallback(ByteArrayOutputStream out, char c) {
        String s = stripAccents(String.valueOf(c));
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 0x20 && ch <= 0x7E) {
                out.write((byte) ch);
            }
        }
    }

    private static String stripAccents(String s) {
        if (s == null) {
            return "";
        }
        String replaced = s
                .replace('°', ' ')
                .replace('º', 'o')
                .replace('ª', 'a')
                .replace('¡', '!')
                .replace('¿', '?')
                .replace('€', 'E');
        String norm = Normalizer.normalize(replaced, Normalizer.Form.NFD);
        return norm.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}
