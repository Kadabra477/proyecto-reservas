package com.example.reservafutbol.Servicio;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.io.ByteArrayInputStream;
import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.example.reservafutbol.Modelo.Reserva;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Value("${backend.url}")
    private String backendUrl;

    @Value("${frontend.url}")
    private String frontendUrl;

    @Autowired
    private JavaMailSender mailSender;

    @Value("${spring.mail.properties.mail.smtp.from}")
    private String configuredFromEmail;

    private InternetAddress fromAddress;

    // ─── Formateadores estáticos ───────────────────────────────────────────
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm 'hs'");
    private static final NumberFormat CURRENCY_FORMATTER =
            NumberFormat.getCurrencyInstance(new Locale("es", "AR"));

    // ─── Colores y variables de marca DondeJuego ──────────────────────────
    private static final String COLOR_PRIMARY   = "#16a34a";
    private static final String COLOR_DARK      = "#0f172a";
    private static final String COLOR_ACCENT    = "#4ade80";
    private static final String COLOR_BG        = "#f0fdf4";
    private static final String COLOR_BORDER    = "#d1fae5";
    private static final String COLOR_TEXT      = "#1e293b";
    private static final String COLOR_MUTED     = "#64748b";

    @Autowired
    public EmailService(@Value("${spring.mail.properties.mail.smtp.from}") String configuredFromEmail) {
        try {
            InternetAddress parsed = new InternetAddress(configuredFromEmail);
            if (parsed.getPersonal() == null || parsed.getPersonal().isEmpty()) {
                this.fromAddress = new InternetAddress(parsed.getAddress(), "DondeJuego", "UTF-8");
            } else {
                this.fromAddress = new InternetAddress(parsed.getAddress(), parsed.getPersonal(), "UTF-8");
            }
            log.info("✔ Dirección de remitente configurada: {}", this.fromAddress);
        } catch (UnsupportedEncodingException | AddressException e) {
            log.warn("⚠ Error en dirección de remitente: {}", configuredFromEmail);
            try {
                this.fromAddress = new InternetAddress("hernandimichele477@gmail.com", "DondeJuego", "UTF-8");
            } catch (UnsupportedEncodingException fallbackE) {
                throw new RuntimeException("No se pudo inicializar EmailService.", fallbackE);
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // HELPERS DE TEMPLATE HTML
    // ─────────────────────────────────────────────────────────────────────

    /** Genera el header HTML unificado con branding DondeJuego */
    private String htmlHeader(String previewText) {
        return "<!DOCTYPE html><html lang=\"es\"><head>"
                + "<meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>DondeJuego</title>"
                + "<style>"
                + "body{margin:0;padding:0;background:#f1f5f9;font-family:'Segoe UI',Arial,sans-serif;}"
                + ".wrapper{max-width:600px;margin:32px auto;background:#ffffff;border-radius:16px;"
                + "overflow:hidden;box-shadow:0 4px 24px rgba(0,0,0,0.10);}"
                + ".header{background:" + COLOR_DARK + ";padding:28px 32px;text-align:center;}"
                + ".logo{font-size:26px;font-weight:900;color:#ffffff;letter-spacing:-0.5px;}"
                + ".logo span{color:" + COLOR_ACCENT + ";}"
                + ".logo-sub{font-size:12px;color:#94a3b8;margin-top:4px;letter-spacing:0.05em;text-transform:uppercase;}"
                + ".body{padding:32px;}"
                + ".title{font-size:22px;font-weight:800;color:" + COLOR_TEXT + ";margin:0 0 8px;}"
                + ".subtitle{font-size:14px;color:" + COLOR_MUTED + ";margin:0 0 24px;}"
                + ".info-card{background:" + COLOR_BG + ";border:1px solid " + COLOR_BORDER + ";"
                + "border-radius:12px;padding:20px 24px;margin:20px 0;}"
                + ".info-row{display:table;width:100%;padding:8px 0;"
                + "border-bottom:1px solid " + COLOR_BORDER + ";font-size:14px;}"
                + ".info-row:last-child{border-bottom:none;padding-bottom:0;}"
                + ".info-label{display:table-cell;color:" + COLOR_MUTED + ";font-weight:600;vertical-align:top;padding-right:10px;}"
                + ".info-value{display:table-cell;color:" + COLOR_TEXT + ";font-weight:700;text-align:right;vertical-align:top;}"
                + ".badge{display:inline-block;background:" + COLOR_PRIMARY + ";color:#fff;"
                + "font-size:12px;font-weight:700;padding:4px 12px;border-radius:100px;margin-bottom:16px;}"
                + ".btn{display:inline-block;background:" + COLOR_PRIMARY + ";color:#ffffff !important;"
                + "padding:14px 28px;border-radius:10px;font-size:15px;font-weight:700;"
                + "text-decoration:none;margin:16px 0;}"
                + ".amount-box{text-align:center;background:" + COLOR_PRIMARY + ";border-radius:12px;"
                + "padding:20px;margin:20px 0;color:#fff;}"
                + ".amount-label{font-size:13px;opacity:0.85;margin-bottom:6px;}"
                + ".amount-value{font-size:32px;font-weight:900;}"
                + ".saldo-box{text-align:center;background:#fef3c7;border:1px solid #fcd34d;"
                + "border-radius:12px;padding:16px;margin:12px 0;color:#92400e;}"
                + ".footer{background:#f8fafc;padding:20px 32px;text-align:center;"
                + "font-size:12px;color:" + COLOR_MUTED + ";border-top:1px solid #e2e8f0;}"
                + ".footer a{color:" + COLOR_PRIMARY + ";text-decoration:none;}"
                + ".alert-warning{background:#fff7ed;border:1px solid #fed7aa;border-radius:10px;"
                + "padding:14px 18px;color:#9a3412;font-size:13px;margin:16px 0;}"
                + ".alert-success{background:#f0fdf4;border:1px solid #bbf7d0;border-radius:10px;"
                + "padding:14px 18px;color:#14532d;font-size:13px;margin:16px 0;}"
                + "</style></head><body>"
                + (previewText != null ? "<div style=\"display:none;max-height:0;overflow:hidden;\">" + previewText + "</div>" : "")
                + "<div class=\"wrapper\">"
                + "<div class=\"header\">"
                + "<div class=\"logo\">⚽ Donde<span>Juego</span></div>"
                + "<div class=\"logo-sub\">La plataforma deportiva de Argentina</div>"
                + "</div><div class=\"body\">";
    }

    /** Cierra el template HTML */
    private String htmlFooter() {
        return "</div>"
                + "<div class=\"footer\">"
                + "<p>© " + java.time.Year.now().getValue() + " <strong>DondeJuego</strong> — La plataforma argentina de reservas deportivas.</p>"
                + "<p>¿Dudas? Escribinos por <a href=\"https://wa.me/5491100000000\">WhatsApp</a> "
                + "o visitá <a href=\"" + frontendUrl + "\">" + frontendUrl + "</a></p>"
                + "<p style=\"margin-top:12px;font-size:11px;\">Si no realizaste esta acción, ignorá este correo.</p>"
                + "</div></div></body></html>";
    }

    /** Formatea un monto en ARS */
    private String fmt(BigDecimal monto) {
        if (monto == null) return "N/A";
        return CURRENCY_FORMATTER.format(monto);
    }

    /** Formatea fecha/hora de reserva */
    private String fmtFecha(Reserva reserva) {
        if (reserva.getFechaHora() == null) return "N/A";
        return reserva.getFechaHora().format(DATE_FORMATTER);
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String infoRow(String label, String value) {
        String safeVal = value != null && !value.isBlank() ? escapeHtml(value) : "N/A";
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-bottom:1px solid " + COLOR_BORDER + ";\">"
                + "<tr>"
                + "<td style=\"padding:10px 10px 10px 0;color:" + COLOR_MUTED + ";font-size:13px;font-weight:600;vertical-align:top;\">" + label + "</td>"
                + "<td style=\"padding:10px 0 10px 10px;color:" + COLOR_TEXT + ";font-size:14px;font-weight:700;text-align:right;vertical-align:top;\">" + safeVal + "</td>"
                + "</tr>"
                + "</table>";
    }

    private String formatMetodoPago(String metodo) {
        if (metodo == null || metodo.isBlank()) return "A confirmar";
        return switch (metodo.trim().toUpperCase()) {
            case "EFECTIVO" -> "Efectivo en el complejo";
            case "MERCADOPAGO" -> "Mercado Pago";
            case "TRANSFERENCIA" -> "Transferencia bancaria";
            default -> metodo.trim();
        };
    }

    private String formatUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return "Navegador web";
        String ua = userAgent.toLowerCase();
        String browser = ua.contains("edg/") ? "Microsoft Edge"
                : ua.contains("opr/") || ua.contains("opera") ? "Opera"
                : ua.contains("firefox/") ? "Firefox"
                : ua.contains("chrome/") ? "Google Chrome"
                : ua.contains("safari/") ? "Safari"
                : "Navegador web";
        String os = ua.contains("iphone") ? "iPhone"
                : ua.contains("ipad") ? "iPad"
                : ua.contains("android") ? "Android"
                : ua.contains("windows") ? "Windows"
                : ua.contains("mac os") ? "Mac"
                : ua.contains("linux") ? "Linux"
                : "Equipo";
        return browser + " · " + os;
    }

    // ─────────────────────────────────────────────────────────────────────
    // 1. VERIFICACIÓN DE CUENTA
    // ─────────────────────────────────────────────────────────────────────

    public void sendVerificationEmail(String to, String username, String verificationToken) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(this.fromAddress);
        helper.setTo(to);
        helper.setSubject("✅ Activá tu cuenta en DondeJuego");

        String verificationLink = frontendUrl + "/verify-account?token=" + verificationToken;

        String content = htmlHeader("Activá tu cuenta y empezá a reservar canchas")
                + "<div class=\"badge\">Verificación de cuenta</div>"
                + "<h1 class=\"title\">¡Hola, " + username + "! 👋</h1>"
                + "<p class=\"subtitle\">Ya casi terminás tu registro en DondeJuego. Solo falta verificar tu correo.</p>"

                + "<div class=\"info-card\">"
                + "<p style=\"margin:0;font-size:14px;color:" + COLOR_TEXT + ";\">"
                + "Para activar tu cuenta y poder reservar canchas, hacé clic en el botón de abajo:"
                + "</p>"
                + "</div>"

                + "<div style=\"text-align:center;\">"
                + "<a href=\"" + verificationLink + "\" class=\"btn\">✔ Verificar mi cuenta</a>"
                + "</div>"

                + "<div class=\"alert-warning\">"
                + "⚠️ <strong>Este enlace expira en 24 horas.</strong> Si no solicitaste esta cuenta, ignorá este correo."
                + "</div>"

                + "<p style=\"font-size:13px;color:" + COLOR_MUTED + ";\">"
                + "Si el botón no funciona, copiá este enlace en tu navegador:<br>"
                + "<a href=\"" + verificationLink + "\" style=\"color:" + COLOR_PRIMARY + ";word-break:break-all;\">"
                + verificationLink + "</a></p>"
                + htmlFooter();

        helper.setText(content, true);
        enviarSilencioso(message, to, "verificación");
    }

    // ─────────────────────────────────────────────────────────────────────
    // 2. RECUPERACIÓN DE CONTRASEÑA
    // ─────────────────────────────────────────────────────────────────────

    public void sendPasswordResetEmail(String to, String token) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(this.fromAddress);
        helper.setTo(to);
        helper.setSubject("🔐 Restablecer contraseña — DondeJuego");

        String resetLink = frontendUrl + "/reset-password?token=" + token;

        String content = htmlHeader("Restablecé tu contraseña de DondeJuego")
                + "<div class=\"badge\">Seguridad de cuenta</div>"
                + "<h1 class=\"title\">Restablecer contraseña</h1>"
                + "<p class=\"subtitle\">Recibimos una solicitud para cambiar tu contraseña en DondeJuego.</p>"

                + "<div class=\"info-card\">"
                + "<p style=\"margin:0;font-size:14px;color:" + COLOR_TEXT + ";\">"
                + "Si vos realizaste esta solicitud, hacé clic en el botón para elegir una nueva contraseña:"
                + "</p>"
                + "</div>"

                + "<div style=\"text-align:center;\">"
                + "<a href=\"" + resetLink + "\" class=\"btn\">🔐 Restablecer mi contraseña</a>"
                + "</div>"

                + "<div class=\"alert-warning\">"
                + "⚠️ <strong>Este enlace expira en 1 hora.</strong> "
                + "Si no solicitaste el cambio, ignorá este correo. Tu contraseña actual sigue siendo la misma."
                + "</div>"
                + htmlFooter();

        helper.setText(content, true);
        enviarSilencioso(message, to, "recuperación de contraseña");
    }

    // ─────────────────────────────────────────────────────────────────────
    // 3. NOTIFICACIÓN DE NUEVA RESERVA (para admin y dueño del complejo)
    // ─────────────────────────────────────────────────────────────────────

    public void sendNewReservationNotification(Reserva reserva, String toEmail) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(this.fromAddress);
        helper.setTo(toEmail);
        String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "tu complejo";
        helper.setSubject("🏟️ Nueva reserva en " + complejoNombre + " — DondeJuego");

        String dashboardLink = frontendUrl + "/dashboard";

        // Desglose financiero
        BigDecimal total = reserva.getMontoTotal() != null ? reserva.getMontoTotal() : reserva.getPrecio();
        BigDecimal pagado = reserva.getMontoPagado() != null ? reserva.getMontoPagado() : BigDecimal.ZERO;
        BigDecimal saldo = reserva.getSaldoPendiente() != null ? reserva.getSaldoPendiente() : BigDecimal.ZERO;
        String tipoCobro = "SENA".equalsIgnoreCase(reserva.getTipoCobro()) ? "Seña online" : "Pago total";
        String metodoLegible = formatMetodoPago(reserva.getMetodoPago());

        StringBuilder rows = new StringBuilder();
        rows.append(infoRow("🆔 Reserva", "#" + reserva.getId()));
        rows.append(infoRow("🏟️ Complejo", complejoNombre));
        rows.append(infoRow("⚽ Cancha / Tipo", reserva.getNombreCanchaAsignada() != null ? reserva.getNombreCanchaAsignada() : reserva.getTipoCanchaReservada()));
        rows.append(infoRow("📅 Fecha y Hora", fmtFecha(reserva) + " hs"));
        rows.append(infoRow("👤 Jugador / Cliente", reserva.getCliente()));
        rows.append(infoRow("📞 WhatsApp / Teléfono", reserva.getTelefono()));
        rows.append(infoRow("💳 Medio de Pago", metodoLegible + " · " + tipoCobro));
        if (reserva.getAdicionalesSeleccionados() != null && !reserva.getAdicionalesSeleccionados().isBlank()) {
            rows.append(infoRow("🎁 Extras incluidos", reserva.getAdicionalesSeleccionados()));
        }
        if (reserva.getCodigoCupon() != null && !reserva.getCodigoCupon().isBlank()) {
            rows.append(infoRow("🎟️ Cupón aplicado", reserva.getCodigoCupon()));
        }

        StringBuilder breakdownRows = new StringBuilder();
        if (pagado.compareTo(BigDecimal.ZERO) > 0) {
            breakdownRows.append(infoRow("✅ Monto ya abonado", fmt(pagado)));
        }
        if (saldo.compareTo(BigDecimal.ZERO) > 0) {
            breakdownRows.append(infoRow("⏳ Saldo pendiente en cancha", fmt(saldo)));
        }

        String content = htmlHeader("Nueva reserva recibida en " + escapeHtml(complejoNombre))
                + "<div class=\"badge\">📋 Nueva Reserva #" + reserva.getId() + "</div>"
                + "<h1 class=\"title\">¡Tenés una nueva reserva!</h1>"
                + "<p class=\"subtitle\">Se registró una nueva reserva para <strong>" + escapeHtml(complejoNombre) + "</strong>.</p>"

                + "<div class=\"info-card\">"
                + rows
                + "</div>"

                + "<div class=\"amount-box\">"
                + "<div class=\"amount-label\">💵 Monto Total del Turno</div>"
                + "<div class=\"amount-value\">" + fmt(total) + "</div>"
                + "</div>"

                + (breakdownRows.length() > 0 ? "<div class=\"info-card\">" + breakdownRows + "</div>" : "")

                + (saldo.compareTo(BigDecimal.ZERO) > 0 ?
                "<div class=\"saldo-box\">"
                + "⚠️ El jugador debe abonar <strong>" + fmt(saldo) + "</strong> (" + escapeHtml(metodoLegible) + ") al llegar al complejo."
                + "</div>" : "")

                + "<div style=\"text-align:center;\">"
                + "<a href=\"" + dashboardLink + "\" class=\"btn\">🏟️ Ver en el Panel del Complejo</a>"
                + "</div>"
                + htmlFooter();

        helper.setText(content, true);
        enviarSilencioso(message, toEmail, "notificación de reserva");
    }

    // ─────────────────────────────────────────────────────────────────────
    // 4. COMPROBANTE PDF (para el jugador)
    // ─────────────────────────────────────────────────────────────────────

    public void enviarComprobanteConPDF(String to, ByteArrayInputStream pdfBytes) throws MessagingException {
        enviarComprobanteConPDF(to, pdfBytes, null);
    }

    public void enviarComprobanteConPDF(String to, ByteArrayInputStream pdfBytes, Reserva reserva) throws MessagingException {
        MimeMessage mensaje = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8");
        helper.setFrom(this.fromAddress);
        helper.setTo(to);
        helper.setSubject("🎉 Tu reserva está confirmada — DondeJuego");

        String dashboardLink = frontendUrl + "/dashboard";

        // Desglose financiero
        BigDecimal total = reserva != null && reserva.getMontoTotal() != null ? reserva.getMontoTotal() : (reserva != null ? reserva.getPrecio() : null);
        BigDecimal pagado = reserva != null && reserva.getMontoPagado() != null ? reserva.getMontoPagado() : BigDecimal.ZERO;
        BigDecimal saldo = reserva != null && reserva.getSaldoPendiente() != null ? reserva.getSaldoPendiente() : BigDecimal.ZERO;
        String complejoNombre = reserva != null && reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "el complejo";

        String bodyContent = htmlHeader("Tu reserva está confirmada en " + complejoNombre)
                + "<div class=\"badge\">🎉 Reserva Confirmada</div>"
                + "<h1 class=\"title\">¡Tu turno está asegurado!</h1>"
                + "<p class=\"subtitle\">Presentá este comprobante (digital o impreso) cuando llegues a " + complejoNombre + ".</p>"

                + (reserva != null ?
                "<div class=\"info-card\">"
                + "<div class=\"info-row\">"
                + "<span class=\"info-label\">🆔 ID Reserva</span><span class=\"info-value\">#" + reserva.getId() + "</span>"
                + "</div><div class=\"info-row\">"
                + "<span class=\"info-label\">🏟️ Complejo</span><span class=\"info-value\">" + complejoNombre + "</span>"
                + "</div><div class=\"info-row\">"
                + "<span class=\"info-label\">⚽ Tipo de cancha</span>"
                + "<span class=\"info-value\">" + (reserva.getTipoCanchaReservada() != null ? reserva.getTipoCanchaReservada() : "N/A") + "</span>"
                + "</div><div class=\"info-row\">"
                + "<span class=\"info-label\">📅 Fecha y hora</span>"
                + "<span class=\"info-value\">" + fmtFecha(reserva) + "</span>"
                + "</div>"
                + "</div>"

                + "<div class=\"amount-box\">"
                + "<div class=\"amount-label\">💵 Total de la reserva</div>"
                + "<div class=\"amount-value\">" + fmt(total) + "</div>"
                + "</div>"

                + (saldo != null && saldo.compareTo(BigDecimal.ZERO) > 0 ?
                "<div class=\"saldo-box\">"
                + "⚠️ Recordá llevar <strong>" + fmt(saldo) + "</strong> para abonar el saldo restante en el complejo."
                + "</div>" : "")

                + (pagado.compareTo(BigDecimal.ZERO) > 0 ?
                "<div class=\"alert-success\">"
                + "✅ Ya abonaste <strong>" + fmt(pagado) + "</strong> de forma online. ¡Llegá y jugá!"
                + "</div>" : "") : "")

                + "<div style=\"text-align:center;\">"
                + "<a href=\"" + dashboardLink + "\" class=\"btn\">📋 Ver mis reservas</a>"
                + "</div>"

                + "<p style=\"font-size:13px;color:" + COLOR_MUTED + ";margin-top:20px;\">"
                + "📎 Encontrás el comprobante PDF adjunto en este correo. Guardalo o imprimilo."
                + "</p>"
                + htmlFooter();

        helper.setText(bodyContent, true);

        try {
            byte[] pdfData = pdfBytes.readAllBytes();
            InputStreamSource adjunto = new ByteArrayResource(pdfData);
            helper.addAttachment("comprobante_reserva_dondejuego.pdf", adjunto, "application/pdf");
            enviarSilencioso(mensaje, to, "comprobante PDF");
        } catch (Exception e) {
            System.err.println("❌ Error al adjuntar PDF para " + to + ": " + e.getMessage());
            e.printStackTrace();
            throw new MessagingException("Fallo al enviar comprobante", e);
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 5. NOTIFICACIÓN DE TRANSFERENCIA APROBADA
    // ─────────────────────────────────────────────────────────────────────

    public void sendTransferenciaAprobadaEmail(String to, Reserva reserva) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(this.fromAddress);
        helper.setTo(to);
        helper.setSubject("✅ Transferencia aprobada — Reserva #" + reserva.getId() + " DondeJuego");

        BigDecimal saldo = reserva.getSaldoPendiente() != null ? reserva.getSaldoPendiente() : BigDecimal.ZERO;
        String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "el complejo";

        String content = htmlHeader("Tu transferencia fue aprobada")
                + "<div class=\"badge\">✅ Transferencia Aprobada</div>"
                + "<h1 class=\"title\">¡Tu pago fue verificado!</h1>"
                + "<p class=\"subtitle\">El complejo confirmó la recepción de tu transferencia para la reserva #" + reserva.getId() + ".</p>"

                + "<div class=\"info-card\">"
                + "<div class=\"info-row\">"
                + "<span class=\"info-label\">🏟️ Complejo</span><span class=\"info-value\">" + complejoNombre + "</span>"
                + "</div><div class=\"info-row\">"
                + "<span class=\"info-label\">📅 Fecha y hora</span><span class=\"info-value\">" + fmtFecha(reserva) + "</span>"
                + "</div><div class=\"info-row\">"
                + "<span class=\"info-label\">⚽ Cancha</span>"
                + "<span class=\"info-value\">" + (reserva.getTipoCanchaReservada() != null ? reserva.getTipoCanchaReservada() : "N/A") + "</span>"
                + "</div></div>"

                + (saldo.compareTo(BigDecimal.ZERO) > 0 ?
                "<div class=\"saldo-box\">⚠️ Recordá llevar <strong>" + fmt(saldo) + "</strong> de saldo al llegar al complejo.</div>"
                : "<div class=\"alert-success\">✅ Tu reserva está 100% saldada. ¡Llegá y jugá!</div>")

                + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + "/dashboard\" class=\"btn\">📋 Ver mis reservas</a></div>"
                + htmlFooter();

        helper.setText(content, true);
        enviarSilencioso(message, to, "aprobación de transferencia");
    }

    // ─────────────────────────────────────────────────────────────────────
    // 6. BIENVENIDA / CUENTA CREADA
    // ─────────────────────────────────────────────────────────────────────
    public void sendWelcomeEmail(String to, String nombreCompleto, String role) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            boolean isOwner = "COMPLEX_OWNER".equalsIgnoreCase(role) || "ROLE_COMPLEX_OWNER".equalsIgnoreCase(role);
            helper.setSubject(isOwner 
                ? "🏢 ¡Bienvenido a DondeJuego! Tu complejo ya está listo para operar" 
                : "⚽ ¡Bienvenido a DondeJuego, " + (nombreCompleto != null ? nombreCompleto : "crack") + "! Tu cancha te espera");

            String content = htmlHeader("Bienvenido a DondeJuego")
                    + "<div class=\"badge\" style=\"background:#d4ff33;color:#070b24;\">🚀 Registro Confirmado</div>"
                    + "<h1 class=\"title\">¡Hola " + (nombreCompleto != null ? nombreCompleto : "") + "!</h1>"
                    + "<p class=\"subtitle\">Tu cuenta en DondeJuego fue creada exitosamente.</p>"
                    + "<div class=\"info-card\">"
                    + "<div class=\"info-row\"><span class=\"info-label\">👤 Usuario / Email:</span><span class=\"info-value\">" + to + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">🎯 Tipo de Cuenta:</span><span class=\"info-value\">" + (isOwner ? "Dueño de Complejo Deportivo" : "Jugador") + "</span></div>"
                    + "</div>"
                    + (isOwner 
                        ? "<p style=\"font-size:14px;color:#334155;\">Tenés activa tu prueba gratuita de 14 días. Ya podés configurar tus canchas, turnos fijos y vincular tu cuenta de Mercado Pago.</p>"
                        : "<p style=\"font-size:14px;color:#334155;\">Ya podés buscar canchas disponibles en tiempo real, reservar tu turno y compartirlo con tu equipo.</p>")
                    + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + (isOwner ? "/dashboard" : "/") + "\" class=\"btn\" style=\"background:#7c3aed;\">" + (isOwner ? "🏢 Ir a mi Panel de Club" : "⚽ Explorar Canchas") + "</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "bienvenida");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar email de bienvenida: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 7. AVISO DE CONTRASEÑA MODIFICADA
    // ─────────────────────────────────────────────────────────────────────
    public void sendPasswordChangedNotification(String to, String nombreCompleto) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("🔒 Seguridad: Tu contraseña de DondeJuego ha sido cambiada");

            String content = htmlHeader("Seguridad: Contraseña actualizada")
                    + "<div class=\"badge\" style=\"background:#f59e0b;color:#ffffff;\">⚠️ Aviso de Seguridad</div>"
                    + "<h1 class=\"title\">Contraseña Actualizada</h1>"
                    + "<p class=\"subtitle\">Te informamos que la contraseña de tu cuenta (" + to + ") fue modificada recientemente.</p>"
                    + "<div class=\"info-card\">"
                    + "<div class=\"info-row\"><span class=\"info-label\">📅 Fecha:</span><span class=\"info-value\">" + java.time.LocalDateTime.now().format(DATE_FORMATTER) + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">🛡️ Estado:</span><span class=\"info-value\">Actualizada con éxito</span></div>"
                    + "</div>"
                    + "<div class=\"alert-warning\"><strong>¿No fuiste vos?</strong> Si no realizaste este cambio, restablecé tu contraseña inmediatamente o contactanos para proteger tu cuenta.</div>"
                    + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + "/forgot-password\" class=\"btn\" style=\"background:#dc2626;\">🚨 Proteger mi Cuenta</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "aviso de contraseña cambiada");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar aviso de contraseña cambiada: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 8. ALERTA DE NUEVO INICIO DE SESIÓN
    // ─────────────────────────────────────────────────────────────────────
    public void sendLoginAlertEmail(String to, String nombreCompleto, String ipAddress, String userAgent) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("🔔 Atención: Nuevo inicio de sesión en tu cuenta DondeJuego");

            String content = htmlHeader("Nuevo inicio de sesión detectado")
                    + "<div class=\"badge\" style=\"background:#3b82f6;color:#ffffff;\">ℹ️ Actividad de Cuenta</div>"
                    + "<h1 class=\"title\">Nuevo inicio de sesión</h1>"
                    + "<p class=\"subtitle\">Detectamos un ingreso en tu cuenta de DondeJuego.</p>"
                    + "<div class=\"info-card\">"
                    + infoRow("👤 Cuenta", to)
                    + infoRow("📅 Fecha y hora", java.time.LocalDateTime.now().format(DATE_FORMATTER) + " hs")
                    + infoRow("💻 Dispositivo", formatUserAgent(userAgent))
                    + "</div>"
                    + "<p style=\"font-size:13px;color:#64748b;\">Si reconocés esta actividad, podés ignorar este correo con tranquilidad.</p>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "alerta de login");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar alerta de login: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 9. CÓDIGO DE VERIFICACIÓN 2FA (OTP)
    // ─────────────────────────────────────────────────────────────────────
    public void sendTwoFactorCodeEmail(String to, String code) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("🔑 Tu código de seguridad 2FA: " + code + " — DondeJuego");

            String content = htmlHeader("Código de seguridad de un solo uso")
                    + "<div class=\"badge\" style=\"background:#7c3aed;color:#ffffff;\">🔐 Verificación en Dos Pasos</div>"
                    + "<h1 class=\"title\">Código de Confirmación</h1>"
                    + "<p class=\"subtitle\">Ingresá el siguiente código de 6 dígitos para validar tu identidad en DondeJuego:</p>"
                    + "<div style=\"text-align:center;padding:24px;background:#070b24;border-radius:14px;margin:24px 0;\">"
                    + "<span style=\"font-size:38px;font-weight:900;letter-spacing:8px;color:#d4ff33;font-family:monospace;\">" + code + "</span>"
                    + "</div>"
                    + "<p style=\"font-size:13px;color:#64748b;text-align:center;\">Este código vence en <strong>10 minutos</strong>. Nunca compartas este código con nadie.</p>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "código 2FA");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar código 2FA: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 10. RECORDATORIO DE PRUEBA GRATIS / CLUB SIN PUBLICAR
    // ─────────────────────────────────────────────────────────────────────
    public void sendTrialReminderEmail(String to, String nombreCompleto, String nombreComplejo, int daysRemaining) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("⏰ Te quedan " + daysRemaining + " días de prueba gratis en DondeJuego — " + nombreComplejo);

            String content = htmlHeader("Recordatorio de prueba gratuita")
                    + "<div class=\"badge\" style=\"background:#f59e0b;color:#ffffff;\">⏳ Prueba Gratuita</div>"
                    + "<h1 class=\"title\">¡No pierdas tus reservas online!</h1>"
                    + "<p class=\"subtitle\">Tu período de prueba sin cargo para <strong>" + nombreComplejo + "</strong> finaliza en " + daysRemaining + " días.</p>"
                    + "<div class=\"info-card\">"
                    + "<div class=\"info-row\"><span class=\"info-label\">🏟️ Complejo:</span><span class=\"info-value\">" + nombreComplejo + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">📅 Días restantes:</span><span class=\"info-value\">" + daysRemaining + " días</span></div>"
                    + "</div>"
                    + "<p style=\"font-size:14px;color:#334155;\">Activá tu plan SaaS para seguir recibiendo señas automáticas por Mercado Pago y administrando tus canchas sin interrupciones.</p>"
                    + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + "/precios\" class=\"btn\" style=\"background:#d4ff33;color:#070b24 !important;\">🚀 Activar Plan Pro</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "recordatorio de prueba");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar recordatorio de prueba: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 11. NOTIFICACIÓN DE ESTADO DE CUENTA (ACTIVADA / SUSPENDIDA)
    // ─────────────────────────────────────────────────────────────────────
    public void sendAccountStatusNotification(String to, String nombreCompleto, boolean enabled) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject(enabled 
                ? "🟢 Tu cuenta de DondeJuego ha sido activada" 
                : "🔴 Aviso: Tu cuenta de DondeJuego ha sido suspendida");

            String content = htmlHeader(enabled ? "Cuenta activada" : "Cuenta suspendida")
                    + "<div class=\"badge\" style=\"background:" + (enabled ? "#10b981" : "#ef4444") + ";color:#ffffff;\">"
                    + (enabled ? "🟢 Cuenta Habilitada" : "🔴 Cuenta Suspendida") + "</div>"
                    + "<h1 class=\"title\">" + (enabled ? "¡Tu cuenta está activa!" : "Cuenta Suspendida") + "</h1>"
                    + "<p class=\"subtitle\">" + (enabled 
                        ? "La administración ha reactivado tu cuenta. Ya podés acceder con normalidad a la plataforma." 
                        : "Tu cuenta ha sido temporalmente suspendida por la administración de DondeJuego.") + "</p>"
                    + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + (enabled ? "/login" : "/") + "\" class=\"btn\">"
                    + (enabled ? "🔑 Iniciar Sesión" : "💬 Contactar a Soporte") + "</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "cambio de estado de cuenta");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar aviso de estado de cuenta: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 12. NOTIFICACIÓN DE ELIMINACIÓN DE CUENTA
    // ─────────────────────────────────────────────────────────────────────
    public void sendAccountDeletedNotification(String to, String nombreCompleto) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("🗑️ Confirmación: Tu cuenta de DondeJuego ha sido eliminada");

            String content = htmlHeader("Cuenta eliminada")
                    + "<div class=\"badge\" style=\"background:#64748b;color:#ffffff;\">🗑️ Baja Confirmada</div>"
                    + "<h1 class=\"title\">Lamentamos verte partir</h1>"
                    + "<p class=\"subtitle\">Te confirmamos que tu cuenta (" + to + ") y tus datos personales han sido eliminados de nuestros registros según las políticas de privacidad de DondeJuego.</p>"
                    + "<p style=\"font-size:13px;color:#64748b;\">Si en el futuro deseás volver a jugar o administrar canchas, las puertas de DondeJuego siempre estarán abiertas.</p>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "eliminación de cuenta");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar aviso de eliminación de cuenta: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // 13. CANCELACIÓN DE RESERVA
    // ─────────────────────────────────────────────────────────────────────
    public void sendReservationCancelledNotification(String to, Reserva reserva, String motivo) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("❌ Turno Cancelado — Reserva #" + reserva.getId() + " DondeJuego");

            String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "Complejo Deportivo";

            String content = htmlHeader("Turno cancelado")
                    + "<div class=\"badge\" style=\"background:#ef4444;color:#ffffff;\">❌ Turno Cancelado</div>"
                    + "<h1 class=\"title\">Tu reserva fue cancelada</h1>"
                    + "<p class=\"subtitle\">Te informamos que la reserva #" + reserva.getId() + " en " + complejoNombre + " ha sido cancelada.</p>"
                    + "<div class=\"info-card\">"
                    + "<div class=\"info-row\"><span class=\"info-label\">🏟️ Complejo:</span><span class=\"info-value\">" + complejoNombre + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">📅 Fecha y hora:</span><span class=\"info-value\">" + fmtFecha(reserva) + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">⚽ Cancha:</span><span class=\"info-value\">" + (reserva.getTipoCanchaReservada() != null ? reserva.getTipoCanchaReservada() : "N/A") + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">📝 Motivo:</span><span class=\"info-value\">" + (motivo != null && !motivo.isBlank() ? motivo : "Cancelado por administración / clima") + "</span></div>"
                    + "</div>"
                    + "<p style=\"font-size:13px;color:#334155;\">Si habías abonado una seña, comunicate con el complejo o revisá tu saldo a favor para reprogramar el partido.</p>"
                    + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + "\" class=\"btn\">⚽ Buscar Otro Turno</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "cancelación de reserva");
        } catch (Exception e) {
            System.err.println("⚠ No se pudo enviar aviso de cancelación: " + e.getMessage());
        }
    }

    public void sendReservationReminderNotification(String to, Reserva reserva) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "DondeJuego";
            helper.setSubject("⏰ Recordatorio: Tu partido hoy en " + complejoNombre + " — DondeJuego");

            BigDecimal saldo = reserva.getSaldoPendiente() != null ? reserva.getSaldoPendiente() : BigDecimal.ZERO;
            String content = htmlHeader("¡Faltan pocas horas para jugar!")
                    + "<div class=\"badge\">⏰ Recordatorio de Turno</div>"
                    + "<h1 class=\"title\">¡Hoy se juega en " + complejoNombre + "!</h1>"
                    + "<p class=\"subtitle\">Te recordamos los datos de tu turno reservado:</p>"
                    + "<div class=\"info-card\">"
                    + "<div class=\"info-row\"><span class=\"info-label\">🏟️ Complejo:</span><span class=\"info-value\">" + complejoNombre + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">📅 Fecha y hora:</span><span class=\"info-value\">" + fmtFecha(reserva) + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">⚽ Cancha:</span><span class=\"info-value\">" + (reserva.getNombreCanchaAsignada() != null ? reserva.getNombreCanchaAsignada() : reserva.getTipoCanchaReservada()) + "</span></div>"
                    + "</div>"
                    + (saldo.compareTo(BigDecimal.ZERO) > 0
                        ? "<div class=\"saldo-box\">Recordá abonar <strong>" + fmt(saldo) + "</strong> en recepción.</div>"
                        : "<div class=\"alert-success\">✅ Turno 100% saldado. ¡Llegá 10 minutos antes!</div>")
                    + "<div style=\"text-align:center;\"><a href=\"" + frontendUrl + "/app\" class=\"btn\">Ver Mi Reserva</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "recordatorio de turno");
        } catch (Exception e) {
            log.warn("No se pudo preparar email de recordatorio para {}: {}", to, e.getMessage());
        }
    }

    public void sendWaitlistSlotAvailableNotification(String to, String nombreComplejo, String slugComplejo,
                                                      String tipoCancha, String fechaHoraTexto, String destinatarioNombre) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(this.fromAddress);
            helper.setTo(to);
            helper.setSubject("🔔 ¡Se liberó una cancha en " + nombreComplejo + "! — DondeJuego");

            String linkReserva = frontendUrl + "/complejos/" + (slugComplejo != null && !slugComplejo.isBlank() ? slugComplejo : "");
            String content = htmlHeader("¡Cancha liberada!")
                    + "<div class=\"badge\" style=\"background:#d4ff33;color:#070b24;\">🔔 Lista de Espera</div>"
                    + "<h1 class=\"title\">¡Hola " + (destinatarioNombre != null ? destinatarioNombre : "crack") + ", se liberó un turno!</h1>"
                    + "<p class=\"subtitle\">El horario que estabas esperando quedó disponible por una cancelación.</p>"
                    + "<div class=\"info-card\">"
                    + "<div class=\"info-row\"><span class=\"info-label\">🏟️ Complejo:</span><span class=\"info-value\">" + nombreComplejo + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">⚽ Cancha:</span><span class=\"info-value\">" + tipoCancha + "</span></div>"
                    + "<div class=\"info-row\"><span class=\"info-label\">📅 Turno:</span><span class=\"info-value\">" + fechaHoraTexto + "</span></div>"
                    + "</div>"
                    + "<div style=\"text-align:center;\"><a href=\"" + linkReserva + "\" class=\"btn\">Reservar Ahora</a></div>"
                    + htmlFooter();

            helper.setText(content, true);
            enviarSilencioso(message, to, "alerta de lista de espera");
        } catch (Exception e) {
            log.warn("No se pudo preparar email de lista de espera para {}: {}", to, e.getMessage());
        }
    }

    private static final java.util.concurrent.ExecutorService SILENT_MAIL_EXECUTOR =
            java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "dondejuego-mail-async");
                t.setDaemon(true);
                return t;
            });

    private void enviarSilencioso(MimeMessage message, String to, String tipo) {
        SILENT_MAIL_EXECUTOR.submit(() -> {
            try {
                mailSender.send(message);
                log.info("✔ Email de {} despachado con éxito a: {}", tipo, to);
            } catch (Exception e) {
                log.warn("⚠ [EmailService] Advertencia: No se pudo enviar correo de {} a {} (Servidor SMTP no disponible o sin credenciales): {}", tipo, to, e.getMessage());
            }
        });
    }

    // ─────────────────────────────────────────────────────────────────────
    // HELPER PRIVADO: enviar con logs
    // ─────────────────────────────────────────────────────────────────────

    private void enviar(JavaMailSender sender, MimeMessage message, String to, String tipo) throws MessagingException {
        try {
            sender.send(message);
            log.info("✔ Email de {} enviado a: {}", tipo, to);
        } catch (Exception e) {
            log.error("❌ Error al enviar email de {} a {}: {}", tipo, to, e.getMessage());
            throw new MessagingException("Fallo al enviar email de " + tipo, e);
        }
    }
}
