package Forms;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Modelo unificado de un comprobante/ticket para vista previa 80mm e impresión
 * térmica ESC/POS o gráfica en LOPEN LN-POS80-CX.
 */
public class ReceiptData {

    public static final String COMPANY_NAME = "LAVANDERIA SEPRIET";
    public static final String COMPANY_ADDRESS = "Enrique Nerini 995, San Luis 15021";
    public static final String LOGO_RESOURCE = "/Forms/logo_sepriet.png";

    public static class DetailLine {
        public final String servicio;
        public final double pesoKg;
        public final double costoKilo;
        public final double total;

        public DetailLine(String servicio, double pesoKg, double costoKilo) {
            this.servicio = servicio == null ? "" : servicio.trim();
            this.pesoKg = pesoKg;
            this.costoKilo = costoKilo;
            this.total = pesoKg * costoKilo;
        }
    }

    public final int id;
    public final String tipoComprobante; // "B", "F", "N"
    public final String codComprobante;
    public final String fechaFormatted;
    public final String numRuc;
    public final String razonSocial;
    public final String cliente;
    public final String dni;
    public final String direccion;
    public final String telefono;
    public final String codigoPais;
    public final String estado;
    public final String metodoPago;
    public final double costoTotalDb;
    public final double montoAbonado;
    public final double deuda;
    public final double descuentoPercent;
    public final double calcTotal;
    public final double discountAmount;
    public final double totalAfterDiscount;
    public final double igv;
    public final double subtotal;
    public final int maxDiasRecojo;
    public final List<DetailLine> detalles;

    public ReceiptData(
            int id,
            String tipoComprobante,
            String codComprobante,
            String fechaFormatted,
            String numRuc,
            String razonSocial,
            String cliente,
            String dni,
            String direccion,
            String telefono,
            String codigoPais,
            String estado,
            String metodoPago,
            double costoTotalDb,
            double montoAbonado,
            double descuentoPercent,
            int maxDiasRecojo,
            List<DetailLine> detalles) {
        this.id = id;
        this.tipoComprobante = tipoComprobante == null ? "" : tipoComprobante.trim().toUpperCase(Locale.ROOT);
        this.codComprobante = codComprobante == null ? "" : codComprobante.trim();
        this.fechaFormatted = fechaFormatted == null ? "" : fechaFormatted.trim();
        this.numRuc = numRuc == null ? "" : numRuc.trim();
        this.razonSocial = razonSocial == null ? "" : razonSocial.trim();
        this.cliente = cliente == null ? "" : cliente.trim();
        this.dni = dni == null ? "" : dni.trim();
        this.direccion = direccion == null ? "" : direccion.trim();
        this.telefono = telefono;
        this.codigoPais = codigoPais;
        this.estado = estado == null ? "" : estado.trim();
        this.metodoPago = metodoPago == null ? "" : metodoPago.trim();
        this.costoTotalDb = costoTotalDb;
        this.montoAbonado = montoAbonado;
        this.descuentoPercent = Math.max(0.0, descuentoPercent);
        this.maxDiasRecojo = maxDiasRecojo > 0 ? maxDiasRecojo : 15;
        this.detalles = detalles == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(detalles));

        double sum = 0.0;
        for (DetailLine d : this.detalles) {
            sum += d.total;
        }
        this.calcTotal = sum;
        this.discountAmount = this.descuentoPercent > 0.0 ? (this.calcTotal * (this.descuentoPercent / 100.0)) : 0.0;
        this.totalAfterDiscount = Math.max(0.0, this.calcTotal - this.discountAmount);
        // Mantiene la misma regla de negocio de la app (IGV = 18% del total post-descuento)
        this.igv = this.totalAfterDiscount * 0.18;
        this.subtotal = this.totalAfterDiscount - this.igv;
        double baseTotalForDebt = this.costoTotalDb > 0.0001 ? this.costoTotalDb : this.totalAfterDiscount;
        this.deuda = Math.max(0.0, baseTotalForDebt - this.montoAbonado);
    }

    public boolean isFactura() {
        return "F".equalsIgnoreCase(tipoComprobante);
    }

    public String getTipoLabel() {
        switch (tipoComprobante) {
            case "B":
                return "BOLETA DE VENTA ELECTRÓNICA";
            case "F":
                return "FACTURA DE VENTA ELECTRÓNICA";
            case "N":
                return "NOTA DE VENTA ELECTRÓNICA";
            default:
                return "COMPROBANTE";
        }
    }

    /**
     * Carga un comprobante completo desde la base de datos por ID.
     */
    public static ReceiptData loadById(int id) throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            if (conn == null) {
                throw new SQLException("No se pudo conectar a la base de datos.");
            }
            return loadById(conn, id);
        }
    }

    public static ReceiptData loadById(Connection conn, int id) throws SQLException {
        String hdrSql = "SELECT c.id, c.tipo_comprobante, c.cod_comprobante, c.fecha, c.num_ruc, c.razon_social, "
                + "c.costo_total, IFNULL(c.monto_abonado, 0) AS monto_abonado, IFNULL(c.descuento, 0) AS descuento, "
                + "cl.nombres, cl.dni, cl.direccion, cl.telefono, cl.codigo_pais, "
                + "ec.nom_estado AS estado_comprobante, mp.nom_metodo_pago AS metodo_pago "
                + "FROM comprobantes c "
                + "LEFT JOIN clientes cl ON c.cliente_id = cl.id "
                + "LEFT JOIN estado_comprobantes ec ON c.estado_comprobante_id = ec.id "
                + "LEFT JOIN metodo_pago mp ON c.metodo_pago_id = mp.id "
                + "WHERE c.id = ?";

        try (PreparedStatement ph = conn.prepareStatement(hdrSql)) {
            ph.setInt(1, id);
            try (ResultSet rh = ph.executeQuery()) {
                if (!rh.next()) {
                    return null;
                }
                String tipo = rh.getString("tipo_comprobante");
                String cod = rh.getString("cod_comprobante");
                Timestamp ts = rh.getTimestamp("fecha");
                String fechaFmt = "";
                if (ts != null) {
                    try {
                        fechaFmt = ts.toLocalDateTime().format(DateTimeFormatter.ofPattern("dd/MM/yyyy - HH:mm"));
                    } catch (Exception ignore) {
                        fechaFmt = ts.toString();
                    }
                }
                String numRuc = rh.getString("num_ruc");
                String razon = rh.getString("razon_social");
                String cliente = rh.getString("nombres");
                String dni = rh.getString("dni");
                String direccion = rh.getString("direccion");
                String telefono = rh.getString("telefono");
                String codigoPais = rh.getString("codigo_pais");
                String estado = rh.getString("estado_comprobante");
                String metodoPago = rh.getString("metodo_pago");
                double costoTotal = rh.getDouble("costo_total");
                double montoAbonado = rh.getDouble("monto_abonado");
                double descuentoPercent = rh.getDouble("descuento");
                if (rh.wasNull()) {
                    descuentoPercent = 0.0;
                }

                // Fallback consistente con DlgPrintPreview.fetchDebtInfo:
                // si monto_abonado es 0 en comprobantes, sumar desde reporte_ingresos
                if (montoAbonado < 0.0001 && cod != null && !cod.isBlank()) {
                    try (PreparedStatement psSum = conn.prepareStatement(
                            "SELECT IFNULL(SUM(r.monto_abonado), 0) FROM reporte_ingresos r WHERE r.cod_comprobante = ?")) {
                        psSum.setString(1, cod);
                        try (ResultSet rsSum = psSum.executeQuery()) {
                            if (rsSum.next()) {
                                double s = rsSum.getDouble(1);
                                if (s > 0.0) {
                                    montoAbonado = s;
                                }
                            }
                        }
                    } catch (Exception ignore) {
                    }
                }

                List<DetailLine> details = new ArrayList<>();
                String detSql = "SELECT d.peso_kg, d.costo_kilo, s.nom_servicio "
                        + "FROM comprobantes_detalles d "
                        + "LEFT JOIN servicios s ON d.servicio_id = s.id "
                        + "WHERE d.comprobante_id = ?";
                try (PreparedStatement pd = conn.prepareStatement(detSql)) {
                    pd.setInt(1, id);
                    try (ResultSet rd = pd.executeQuery()) {
                        while (rd.next()) {
                            details.add(new DetailLine(
                                    rd.getString("nom_servicio"),
                                    rd.getDouble("peso_kg"),
                                    rd.getDouble("costo_kilo")));
                        }
                    }
                }

                int maxDias = ConfigUtils.getMaxDiasRecojo();
                return new ReceiptData(
                        id, tipo, cod, fechaFmt, numRuc, razon, cliente, dni, direccion,
                        telefono, codigoPais, estado, metodoPago, costoTotal, montoAbonado,
                        descuentoPercent, maxDias, details);
            }
        }
    }

    /**
     * Genera HTML optimizado para vista previa de ticket 80mm (72mm área imprimible)
     * compatible con JEditorPane y con el flujo de envío por WhatsApp.
     */
    public String toHtml(int columns) {
        return toHtml(columns, PrinterConfig.load().isPrintLogo());
    }

    public String toHtml(int columns, boolean includeLogo) {
        // 80mm (48/42 cols) -> ~340px en pantalla; 58mm (32 cols) -> ~250px
        int receiptWidthPx = columns >= 42 ? 340 : 250;
        int logoWidthPx = columns >= 42 ? 230 : 180;
        java.net.URL logoUrl = includeLogo ? ReceiptData.class.getResource(LOGO_RESOURCE) : null;
        StringBuilder sb = new StringBuilder(2048);
        sb.append("<html><head><meta charset=\"utf-8\"><style>");
        sb.append("body{font-family:'Courier New',Consolas,monospace;color:#000;background:#f2f2f2;font-size:12px;margin:0;padding:10px;} ");
        sb.append(".receipt{width:").append(receiptWidthPx).append("px;margin:0 auto;padding:14px 12px;background:#fff;border:1px solid #ccc;font-family:'Courier New',Consolas,monospace;} ");
        sb.append(".logo-wrap{text-align:center;margin:0 0 6px 0;} ");
        sb.append(".company{font-size:16px;font-weight:700;letter-spacing:1px;text-align:center;margin-bottom:2px;} ");
        sb.append(".company-sub{font-size:11px;text-align:center;margin-bottom:6px;} ");
        sb.append(".tipo{font-size:12px;font-weight:700;text-align:center;margin:6px 0 2px 0;} ");
        sb.append(".cod{font-size:14px;font-weight:700;text-align:center;margin-bottom:6px;} ");
        sb.append(".sep{border:none;border-top:1px dashed #333;margin:6px 0;} ");
        sb.append(".meta{font-size:11px;margin:2px 0;} ");
        sb.append(".section{text-align:center;font-size:12px;font-weight:700;margin:6px 0 4px 0;} ");
        sb.append("table{width:100%;border-collapse:collapse;font-size:11px;} ");
        sb.append("th{border-top:1px dashed #333;border-bottom:1px dashed #333;padding:4px 2px;font-weight:700;} ");
        sb.append("td{padding:3px 2px;vertical-align:top;} ");
        sb.append("th.service{width:46%;text-align:left;} th.num{width:18%;text-align:right;} ");
        sb.append("td.service{text-align:left;white-space:normal;} td.num{text-align:right;white-space:nowrap;} ");
        sb.append(".totals{width:100%;margin-top:6px;border-top:1px dashed #333;padding-top:4px;font-size:11px;} ");
        sb.append(".totals td{padding:2px 2px;} ");
        sb.append(".totals .label{text-align:right;padding-right:8px;} ");
        sb.append(".totals .val{text-align:right;font-weight:700;white-space:nowrap;} ");
        sb.append(".totals .grand{font-size:13px;font-weight:700;} ");
        sb.append(".footer{margin-top:10px;text-align:center;font-weight:700;font-size:12px;} ");
        sb.append(".notice{margin-top:8px;padding-top:6px;border-top:1px dashed #333;font-size:10px;line-height:1.3;text-align:center;} ");
        sb.append("</style></head><body>");

        sb.append("<div class=\"receipt\">");
        if (logoUrl != null) {
            sb.append("<div class=\"logo-wrap\"><img src=\"").append(logoUrl.toExternalForm())
                    .append("\" width=\"").append(logoWidthPx).append("\" alt=\"Sepriet\"/></div>");
        }
        sb.append("<div class=\"company\">").append(escapeHtml(COMPANY_NAME)).append("</div>");
        sb.append("<div class=\"company-sub\">").append(escapeHtml(COMPANY_ADDRESS)).append("</div>");
        sb.append("<hr class=\"sep\"/>");
        sb.append("<div class=\"tipo\">").append(escapeHtml(getTipoLabel())).append("</div>");
        sb.append("<div class=\"cod\">").append(escapeHtml(codComprobante)).append("</div>");
        sb.append("<hr class=\"sep\"/>");

        sb.append("<div class=\"meta\"><b>FECHA Y HORA:</b> ").append(escapeHtml(fechaFormatted)).append("</div>");
        if (isFactura()) {
            sb.append("<div class=\"meta\"><b>N° DE RUC:</b> ").append(escapeHtml(numRuc)).append("</div>");
            sb.append("<div class=\"meta\"><b>RAZON SOCIAL:</b> ").append(escapeHtml(razonSocial)).append("</div>");
        }
        sb.append("<div class=\"meta\"><b>CLIENTE:</b> ").append(escapeHtml(cliente)).append("</div>");
        sb.append("<div class=\"meta\"><b>DNI:</b> ").append(escapeHtml(dni)).append("</div>");
        sb.append("<div class=\"meta\"><b>DIRECCIÓN:</b> ").append(escapeHtml(direccion)).append("</div>");
        sb.append("<div class=\"meta\"><b>ESTADO:</b> ").append(escapeHtml(estado)).append("</div>");
        if (!metodoPago.isEmpty()) {
            sb.append("<div class=\"meta\"><b>PAGO:</b> ").append(escapeHtml(metodoPago)).append("</div>");
        }
        sb.append("<div class=\"meta\"><b>DEUDA:</b> S/. ").append(formatMoney(deuda)).append("</div>");
        sb.append("<div class=\"meta\"><b>TOTAL ABONADO:</b> S/. ").append(formatMoney(montoAbonado)).append("</div>");

        sb.append("<div class=\"section\">DETALLES</div>");
        sb.append("<table>");
        sb.append("<thead><tr>")
                .append("<th class=\"service\">SERVICIO</th>")
                .append("<th class=\"num\">PESO</th>")
                .append("<th class=\"num\">C/ KG</th>")
                .append("<th class=\"num\">TOTAL</th>")
                .append("</tr></thead>");
        sb.append("<tbody>");
        for (DetailLine d : detalles) {
            sb.append("<tr>");
            sb.append("<td class=\"service\">").append(escapeHtml(d.servicio)).append("</td>");
            sb.append("<td class=\"num\">").append(formatMoney(d.pesoKg)).append("</td>");
            sb.append("<td class=\"num\">").append(formatMoney(d.costoKilo)).append("</td>");
            sb.append("<td class=\"num\">").append(formatMoney(d.total)).append("</td>");
            sb.append("</tr>");
        }
        sb.append("</tbody></table>");

        sb.append("<table class=\"totals\"><tbody>");
        if (isFactura()) {
            sb.append("<tr><td class=\"label\">SUBTOTAL</td><td class=\"val\">S/. ")
                    .append(formatMoney(subtotal)).append("</td></tr>");
            sb.append("<tr><td class=\"label\">IGV 18%</td><td class=\"val\">S/. ")
                    .append(formatMoney(igv)).append("</td></tr>");
        }
        if (discountAmount > 0.0) {
            sb.append("<tr><td class=\"label\">TOTAL SIN DESCUENTO</td><td class=\"val\">S/. ")
                    .append(formatMoney(calcTotal)).append("</td></tr>");
            sb.append("<tr><td class=\"label\">DESCUENTO (").append(formatMoney(descuentoPercent))
                    .append("%)</td><td class=\"val\">S/. ").append(formatMoney(discountAmount)).append("</td></tr>");
            sb.append("<tr><td class=\"label grand\">TOTAL CON DESCUENTO</td><td class=\"val grand\">S/. ")
                    .append(formatMoney(totalAfterDiscount)).append("</td></tr>");
        } else {
            sb.append("<tr><td class=\"label grand\">TOTAL</td><td class=\"val grand\">S/. ")
                    .append(formatMoney(totalAfterDiscount)).append("</td></tr>");
        }
        sb.append("</tbody></table>");

        sb.append("<div class=\"footer\">¡Gracias por su preferencia!</div>");
        sb.append("<div class=\"notice\"><b>El tiempo máximo para recoger su prenda es de ")
                .append(maxDiasRecojo)
                .append(" días.<br/>De no recoger en ")
                .append(maxDiasRecojo)
                .append(" días se aplicara penalidad.<br/>Una vez retirada la prenda o reparación, no se aceptarán reclamos.</b></div>");
        sb.append("</div>");
        sb.append("</body></html>");
        sb.append("<!--RECEIPT_ID:").append(id).append("-->");
        return sb.toString();
    }

    public static String formatMoney(double value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        DecimalFormat df = new DecimalFormat("#0.00", symbols);
        return df.format(value);
    }

    public static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<':
                    out.append("&lt;");
                    break;
                case '>':
                    out.append("&gt;");
                    break;
                case '&':
                    out.append("&amp;");
                    break;
                case '"':
                    out.append("&quot;");
                    break;
                case '\'':
                    out.append("&#39;");
                    break;
                default:
                    out.append(c);
                    break;
            }
        }
        return out.toString();
    }
}
