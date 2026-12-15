package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.User;
import com.itextpdf.text.*;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.draw.LineSeparator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class PdfGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(PdfGeneratorService.class);

    // ─── Zona horaria Argentina ────────────────────────────────────────
    private static final ZoneId ARGENTINA_ZONE_ID = ZoneId.of("America/Argentina/Buenos_Aires");

    // ─── Paleta de colores DondeJuego ─────────────────────────────────
    private static final BaseColor COLOR_PRIMARY      = new BaseColor(22, 163, 74);    // #16a34a verde
    private static final BaseColor COLOR_PRIMARY_DARK = new BaseColor(15, 118, 54);    // #0f7636 verde oscuro
    private static final BaseColor COLOR_DARK         = new BaseColor(15, 23, 42);     // #0f172a slate oscuro
    private static final BaseColor COLOR_ACCENT       = new BaseColor(74, 222, 128);   // #4ade80 verde claro
    private static final BaseColor COLOR_MUTED        = new BaseColor(100, 116, 139);  // #64748b slate
    private static final BaseColor COLOR_TEXT         = new BaseColor(30, 41, 59);     // #1e293b slate dark
    private static final BaseColor COLOR_BG_SECTION   = new BaseColor(240, 253, 244);  // #f0fdf4 verde muy claro
    private static final BaseColor COLOR_BG_HEADER    = new BaseColor(15, 23, 42);     // #0f172a
    private static final BaseColor COLOR_LINE         = new BaseColor(209, 250, 229);  // #d1fae5
    private static final BaseColor COLOR_WARNING_BG   = new BaseColor(255, 247, 237);  // #fff7ed
    private static final BaseColor COLOR_WARNING_TEXT = new BaseColor(154, 52, 18);    // #9a3412
    private static final BaseColor COLOR_SUCCESS_BG   = new BaseColor(240, 253, 244);  // #f0fdf4
    private static final BaseColor COLOR_SUCCESS_TEXT = new BaseColor(20, 83, 45);     // #14532d

    public ByteArrayInputStream generarPDFReserva(Reserva reserva) throws DocumentException, IOException {
        log.info("Generando PDF DondeJuego para Reserva ID: {}", reserva.getId());

        Document doc = new Document(PageSize.A4, 50, 50, 50, 50);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try {
            PdfWriter.getInstance(doc, out);
            doc.open();

            // ─── Fuentes ────────────────────────────────────────────────
            BaseFont bfBold   = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, BaseFont.EMBEDDED);
            BaseFont bfNormal = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);

            Font fontLogo         = new Font(bfBold,   28, Font.NORMAL, COLOR_ACCENT);
            Font fontLogoSub      = new Font(bfNormal, 10, Font.NORMAL, COLOR_MUTED);
            Font fontMainTitle    = new Font(bfBold,   20, Font.NORMAL, COLOR_TEXT);
            Font fontSectionTitle = new Font(bfBold,   13, Font.NORMAL, COLOR_PRIMARY_DARK);
            Font fontLabel        = new Font(bfBold,   10, Font.NORMAL, COLOR_TEXT);
            Font fontValue        = new Font(bfNormal, 10, Font.NORMAL, COLOR_TEXT);
            Font fontMuted        = new Font(bfNormal,  9, Font.ITALIC, COLOR_MUTED);
            Font fontAmountLabel  = new Font(bfBold,   14, Font.NORMAL, BaseColor.WHITE);
            Font fontAmountValue  = new Font(bfBold,   24, Font.NORMAL, BaseColor.WHITE);
            Font fontWarning      = new Font(bfBold,   10, Font.NORMAL, COLOR_WARNING_TEXT);
            Font fontSuccess      = new Font(bfBold,   10, Font.NORMAL, COLOR_SUCCESS_TEXT);
            Font fontSmall        = new Font(bfNormal,  8, Font.ITALIC, COLOR_MUTED);

            // ─── ENCABEZADO (fondo oscuro DondeJuego) ───────────────────
            PdfPTable headerTable = new PdfPTable(1);
            headerTable.setWidthPercentage(100);
            headerTable.setSpacingAfter(12f);

            PdfPCell headerCell = new PdfPCell();
            headerCell.setBorder(Rectangle.NO_BORDER);
            headerCell.setPadding(16f);
            headerCell.setBackgroundColor(COLOR_BG_HEADER);
            headerCell.setHorizontalAlignment(Element.ALIGN_CENTER);

            Paragraph logoP = new Paragraph("⚽ DondeJuego", fontLogo);
            logoP.setAlignment(Element.ALIGN_CENTER);
            headerCell.addElement(logoP);

            Paragraph logoSubP = new Paragraph("La plataforma argentina de reservas deportivas", fontLogoSub);
            logoSubP.setAlignment(Element.ALIGN_CENTER);
            headerCell.addElement(logoSubP);

            Paragraph titleP = new Paragraph("Comprobante de Reserva", fontMainTitle);
            titleP.setAlignment(Element.ALIGN_CENTER);
            titleP.setSpacingBefore(10f);
            headerCell.addElement(titleP);

            headerTable.addCell(headerCell);
            doc.add(headerTable);

            // ─── Separador verde ────────────────────────────────────────
            LineSeparator sep = new LineSeparator();
            sep.setLineColor(COLOR_PRIMARY);
            sep.setLineWidth(2f);
            doc.add(sep);
            doc.add(new Paragraph("\n"));

            // ─── Formateadores ──────────────────────────────────────────
            DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm 'hs'");
            NumberFormat currencyFmt  = NumberFormat.getCurrencyInstance(new Locale("es", "AR"));

            Complejo complejo = reserva.getComplejo();
            User usuario = reserva.getUsuario();

            // ─── SECCIÓN: Datos de la Reserva ───────────────────────────
            addSectionTitle(doc, "📋  Detalles de la Reserva", fontSectionTitle, COLOR_BG_SECTION, COLOR_PRIMARY);
            doc.add(new Paragraph("\n"));

            PdfPTable tReserva = buildTable(2, new float[]{1.8f, 3f});
            addRow(tReserva, "ID Reserva:", "#" + reserva.getId(), fontLabel, fontValue);
            addRow(tReserva, "Complejo:", complejo != null ? complejo.getNombre() : "N/A", fontLabel, fontValue);
            addRow(tReserva, "Tipo de Cancha:", reserva.getTipoCanchaReservada() != null ? reserva.getTipoCanchaReservada() : "N/A", fontLabel, fontValue);
            addRow(tReserva, "Cancha Asignada:", reserva.getNombreCanchaAsignada() != null ? reserva.getNombreCanchaAsignada() : "Pendiente de asignación", fontLabel, fontValue);
            if (complejo != null) {
                addRow(tReserva, "Ubicación:", complejo.getUbicacion() != null ? complejo.getUbicacion() : "N/A", fontLabel, fontValue);
                addRow(tReserva, "Tel. Complejo:", complejo.getTelefono() != null ? complejo.getTelefono() : "N/A", fontLabel, fontValue);
            }
            if (reserva.getFechaHora() != null) {
                addRow(tReserva, "Fecha y Hora:", reserva.getFechaHora().atZone(ARGENTINA_ZONE_ID).format(dateFmt), fontLabel, fontValue);
            }
            doc.add(tReserva);

            doc.add(new Paragraph("\n"));
            addLineSep(doc, COLOR_LINE);

            // ─── SECCIÓN: Datos del Cliente ──────────────────────────────
            doc.add(new Paragraph("\n"));
            addSectionTitle(doc, "👤  Datos del Cliente", fontSectionTitle, COLOR_BG_SECTION, COLOR_PRIMARY);
            doc.add(new Paragraph("\n"));

            PdfPTable tCliente = buildTable(2, new float[]{1.8f, 3f});
            addRow(tCliente, "Nombre:", reserva.getCliente() != null ? reserva.getCliente() : "N/A", fontLabel, fontValue);
            addRow(tCliente, "DNI:", reserva.getDni() != null ? reserva.getDni() : "N/A", fontLabel, fontValue);
            String emailCliente = (usuario != null && usuario.getUsername() != null)
                    ? usuario.getUsername() : (reserva.getUserEmail() != null ? reserva.getUserEmail() : "N/A");
            addRow(tCliente, "Email:", emailCliente, fontLabel, fontValue);
            addRow(tCliente, "Teléfono:", reserva.getTelefono() != null ? reserva.getTelefono() : "N/A", fontLabel, fontValue);
            doc.add(tCliente);

            doc.add(new Paragraph("\n"));
            addLineSep(doc, COLOR_LINE);

            // ─── SECCIÓN: Información de Pago ───────────────────────────
            doc.add(new Paragraph("\n"));
            addSectionTitle(doc, "💳  Información de Pago", fontSectionTitle, COLOR_BG_SECTION, COLOR_PRIMARY);
            doc.add(new Paragraph("\n"));

            String estadoTexto = resolverTextoEstado(reserva);
            String metodoTexto = reserva.getMetodoPago() != null ? reserva.getMetodoPago().toUpperCase() : "No especificado";
            String tipoCobroTexto = "SENA".equalsIgnoreCase(reserva.getTipoCobro()) ? "Seña online" : "Pago Total";

            PdfPTable tPago = buildTable(2, new float[]{1.8f, 3f});
            addRow(tPago, "Estado:", estadoTexto, fontLabel, fontValue);
            addRow(tPago, "Modalidad:", tipoCobroTexto, fontLabel, fontValue);
            addRow(tPago, "Método de Pago:", metodoTexto, fontLabel, fontValue);
            if (reserva.getMercadoPagoPaymentId() != null && !reserva.getMercadoPagoPaymentId().isEmpty()) {
                addRow(tPago, "ID Transacción MP:", reserva.getMercadoPagoPaymentId(), fontLabel, fontValue);
            }
            if (reserva.getFechaPago() != null) {
                addRow(tPago, "Fecha de Pago:", reserva.getFechaPago().atZone(ARGENTINA_ZONE_ID).format(dateFmt), fontLabel, fontValue);
            }
            doc.add(tPago);

            doc.add(new Paragraph("\n"));

            // ─── CUADRO DE MONTOS (resaltado verde) ─────────────────────
            BigDecimal montoTotal  = resolverTotal(reserva);
            BigDecimal montoPagado = reserva.getMontoPagado() != null ? reserva.getMontoPagado() : BigDecimal.ZERO;
            BigDecimal saldo       = reserva.getSaldoPendiente() != null ? reserva.getSaldoPendiente() : BigDecimal.ZERO;

            PdfPTable tMontos = new PdfPTable(1);
            tMontos.setWidthPercentage(100);
            tMontos.setSpacingBefore(8f);
            tMontos.setSpacingAfter(8f);

            PdfPCell montoCell = new PdfPCell();
            montoCell.setBackgroundColor(COLOR_PRIMARY);
            montoCell.setBorder(Rectangle.NO_BORDER);
            montoCell.setPadding(16f);
            montoCell.setHorizontalAlignment(Element.ALIGN_CENTER);

            Paragraph montoLabelP = new Paragraph("MONTO TOTAL DE LA RESERVA", fontAmountLabel);
            montoLabelP.setAlignment(Element.ALIGN_CENTER);
            montoCell.addElement(montoLabelP);

            Paragraph montoValueP = new Paragraph(montoTotal != null ? currencyFmt.format(montoTotal) : "N/A", fontAmountValue);
            montoValueP.setAlignment(Element.ALIGN_CENTER);
            montoCell.addElement(montoValueP);

            tMontos.addCell(montoCell);
            doc.add(tMontos);

            // ─── Desglose Seña/Saldo ─────────────────────────────────────
            if (montoPagado.compareTo(BigDecimal.ZERO) > 0) {
                PdfPTable tDesglose = buildTable(2, new float[]{2f, 2f});
                addRow(tDesglose, "✅ Ya abonado online:", currencyFmt.format(montoPagado), fontLabel, fontValue);
                if (saldo.compareTo(BigDecimal.ZERO) > 0) {
                    addRow(tDesglose, "⏳ Saldo pendiente en cancha:", currencyFmt.format(saldo), fontLabel, fontValue);
                }
                doc.add(tDesglose);
            }

            doc.add(new Paragraph("\n"));
            addLineSep(doc, COLOR_LINE);
            doc.add(new Paragraph("\n"));

            // ─── NOTA SEGÚN ESTADO ───────────────────────────────────────
            addNotaEstado(doc, reserva, saldo, currencyFmt, fontSuccess, fontWarning, fontSmall, COLOR_SUCCESS_BG, COLOR_WARNING_BG);

            doc.add(new Paragraph("\n\n"));

            // ─── PIE DE PÁGINA ───────────────────────────────────────────
            addLineSep(doc, COLOR_LINE);
            doc.add(new Paragraph("\n"));

            Paragraph footer1 = new Paragraph("IMPORTANTE: Presentá este comprobante (impreso o digital) al llegar al complejo.", fontWarning);
            footer1.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer1);

            doc.add(new Paragraph("\n"));

            Paragraph footer2 = new Paragraph(
                    "Comprobante generado el " + LocalDateTime.now(ARGENTINA_ZONE_ID).format(dateFmt)
                    + "   |   Reserva #" + reserva.getId()
                    + "   |   DondeJuego © " + java.time.Year.now().getValue(),
                    fontMuted);
            footer2.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer2);

            log.info("PDF DondeJuego generado correctamente para Reserva ID: {}", reserva.getId());

        } catch (DocumentException e) {
            log.error("Error iTextPDF para reserva ID {}: {}", reserva.getId(), e.getMessage(), e);
            throw e;
        } finally {
            if (doc.isOpen()) doc.close();
        }

        return new ByteArrayInputStream(out.toByteArray());
    }

    // ─── HELPERS PRIVADOS ─────────────────────────────────────────────────

    private PdfPTable buildTable(int cols, float[] widths) throws DocumentException {
        PdfPTable t = new PdfPTable(cols);
        t.setWidthPercentage(100);
        t.setWidths(widths);
        t.setSpacingBefore(4f);
        t.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        t.getDefaultCell().setPadding(5f);
        return t;
    }

    private void addRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell lc = new PdfPCell(new Phrase(label, labelFont));
        lc.setBorder(Rectangle.BOTTOM);
        lc.setBorderColor(new BaseColor(226, 232, 240));
        lc.setBorderWidth(0.5f);
        lc.setPadding(6f);
        table.addCell(lc);

        PdfPCell vc = new PdfPCell(new Phrase(value, valueFont));
        vc.setBorder(Rectangle.BOTTOM);
        vc.setBorderColor(new BaseColor(226, 232, 240));
        vc.setBorderWidth(0.5f);
        vc.setPadding(6f);
        table.addCell(vc);
    }

    private void addSectionTitle(Document doc, String title, Font font, BaseColor bgColor, BaseColor borderColor) throws DocumentException {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.setSpacingBefore(8f);
        t.setSpacingAfter(4f);

        PdfPCell cell = new PdfPCell(new Phrase(title, font));
        cell.setBackgroundColor(bgColor);
        cell.setBorderColorLeft(borderColor);
        cell.setBorderWidthLeft(4f);
        cell.setBorderWidthBottom(0f);
        cell.setBorderWidthTop(0f);
        cell.setBorderWidthRight(0f);
        cell.setPadding(10f);
        t.addCell(cell);
        doc.add(t);
    }

    private void addLineSep(Document doc, BaseColor color) throws DocumentException {
        LineSeparator sep = new LineSeparator();
        sep.setLineColor(color);
        sep.setLineWidth(0.75f);
        doc.add(sep);
    }

    private BigDecimal resolverTotal(Reserva reserva) {
        if (reserva.getMontoTotal() != null) return reserva.getMontoTotal();
        return reserva.getPrecio();
    }

    private String resolverTextoEstado(Reserva reserva) {
        if (Boolean.TRUE.equals(reserva.getPagada())) {
            if (reserva.getSaldoPendiente() != null && reserva.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0) {
                return "Señada (saldo pendiente en cancha)";
            }
            return "Pagada Totalmente";
        }
        String estado = reserva.getEstado();
        if (estado == null) return "Pendiente";
        return switch (estado.toLowerCase()) {
            case "pendiente_pago_efectivo"         -> "Pendiente de pago (Efectivo en cancha)";
            case "pendiente_pago_mp"               -> "Pendiente de pago (Mercado Pago)";
            case "pendiente_verificacion_transferencia" -> "Esperando verificación de transferencia";
            case "cancelada"                       -> "Cancelada";
            case "rechazada_pago_mp"               -> "Pago rechazado (Mercado Pago)";
            case "seniada"                         -> "Señada — saldo pendiente en cancha";
            case "pagada_total"                    -> "Pagada Totalmente";
            case "confirmada"                      -> "Confirmada";
            default                                -> "Pendiente";
        };
    }

    private void addNotaEstado(Document doc, Reserva reserva, BigDecimal saldo,
                               NumberFormat fmt, Font fontOk, Font fontWarn, Font fontSmall,
                               BaseColor bgOk, BaseColor bgWarn) throws DocumentException {
        String estado = reserva.getEstado() != null ? reserva.getEstado().toLowerCase() : "pendiente";

        if (Boolean.TRUE.equals(reserva.getPagada()) && (saldo == null || saldo.compareTo(BigDecimal.ZERO) == 0)) {
            addColoredNote(doc, "✅  ¡Gracias por tu reserva y pago! Tu cancha está 100% confirmada. ¡A jugar!", fontOk, bgOk);
        } else if ("seniada".equals(estado) || (Boolean.TRUE.equals(reserva.getPagada()) && saldo != null && saldo.compareTo(BigDecimal.ZERO) > 0)) {
            addColoredNote(doc, "✅  Tu seña fue confirmada. Recordá llevar " + fmt.format(saldo) + " para el saldo restante.", fontOk, bgOk);
        } else if ("pendiente_verificacion_transferencia".equals(estado)) {
            addColoredNote(doc, "⏳  Transferencia pendiente de verificación. El complejo confirmará en breve.", fontWarn, bgWarn);
        } else if ("pendiente_pago_efectivo".equals(estado)) {
            addColoredNote(doc, "⚠️  Reserva pendiente. Abonás el total (" + (fmt.format(resolverTotal(reserva))) + ") al ingresar al complejo.", fontWarn, bgWarn);
        } else if ("pendiente_pago_mp".equals(estado)) {
            addColoredNote(doc, "⚠️  Pago pendiente en Mercado Pago. Tu turno no está confirmado hasta recibir el pago.", fontWarn, bgWarn);
        } else if ("cancelada".equals(estado)) {
            addColoredNote(doc, "❌  Esta reserva ha sido cancelada.", fontWarn, bgWarn);
        } else {
            addColoredNote(doc, "ℹ️  Esta reserva está pendiente de confirmación. Revisá el estado en tu dashboard.", fontSmall, bgWarn);
        }
    }

    private void addColoredNote(Document doc, String text, Font font, BaseColor bg) throws DocumentException {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.setSpacingBefore(6f);

        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(12f);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        t.addCell(cell);
        doc.add(t);
    }
}
