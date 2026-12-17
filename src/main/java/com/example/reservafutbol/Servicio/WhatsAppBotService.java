package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Modelo.ListaEsperaTurno;
import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Modelo.Torneo;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.CuponDescuentoRepositorio;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import com.example.reservafutbol.Repositorio.TorneoRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Integración con Evolution API para automatizar notificaciones y atención 24/7
 * mediante "Tito", el asistente oficial de WhatsApp de DondeJuego.
 */
@Service
public class WhatsAppBotService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppBotService.class);
    private static final ZoneId ARGENTINA_ZONE = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final DateTimeFormatter FECHA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Value("${whatsapp.bot.enabled:false}")
    private boolean botEnabled;

    @Value("${whatsapp.bot.api-url:http://evolution-api:8080}")
    private String apiUrl;

    @Value("${whatsapp.bot.api-key:}")
    private String apiKey;

    @Value("${whatsapp.bot.instance:dondejuego}")
    private String instanceName;

    @Value("${whatsapp.bot.webhook-secret:}")
    private String webhookSecret;

    @Value("${frontend.url:https://dondejuego.tech}")
    private String frontendUrl;

    @Value("${backend.url:https://dondejuego.tech}")
    private String backendUrl;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    @Autowired
    private TorneoRepositorio torneoRepositorio;

    @Autowired
    private CuponDescuentoRepositorio cuponDescuentoRepositorio;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final ExecutorService botExecutor = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "dondejuego-wsp-bot");
        t.setDaemon(true);
        return t;
    });

    @PreDestroy
    public void shutdown() {
        botExecutor.shutdown();
    }

    public boolean isBotConfiguredAndEnabled() {
        return botEnabled && apiUrl != null && !apiUrl.isBlank() && apiKey != null && !apiKey.isBlank();
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    /**
     * Normaliza un teléfono argentino al formato internacional requerido por WhatsApp (549...).
     */
    public String formatArgentineNumber(String rawPhone) {
        if (rawPhone == null) return "";
        String clean = rawPhone.replaceAll("[^0-9]", "");
        if (clean.isBlank()) return "";
        if (clean.startsWith("549") && clean.length() >= 12) return clean;
        if (clean.startsWith("54") && clean.length() >= 11) {
            return "549" + clean.substring(2);
        }
        if (clean.startsWith("0")) clean = clean.substring(1);
        if (clean.startsWith("15") && clean.length() > 10) clean = clean.substring(2);
        if (!clean.startsWith("54")) {
            return "549" + clean;
        }
        return clean;
    }

    public String buildClubUrl(Complejo complejo) {
        if (complejo == null) return frontendUrl;
        String slug = complejo.getSlug();
        if (slug != null && !slug.isBlank() && frontendUrl != null && frontendUrl.contains("dondejuego.tech")) {
            return "https://" + slug + ".dondejuego.tech";
        }
        String ident = (slug != null && !slug.isBlank()) ? slug : String.valueOf(complejo.getId());
        return (frontendUrl != null ? frontendUrl : "https://dondejuego.tech") + "/complejos/" + ident;
    }

    public void sendTextAsync(String phone, String text) {
        if (!isBotConfiguredAndEnabled()) return;
        String formatted = formatArgentineNumber(phone);
        if (formatted.isBlank() || text == null || text.isBlank()) return;

        botExecutor.submit(() -> {
            try {
                sendTextSync(formatted, text);
            } catch (Exception e) {
                log.warn("[WhatsAppBot] No se pudo enviar mensaje a {}: {}", formatted, e.getMessage());
            }
        });
    }

    public boolean sendTextSync(String rawPhone, String text) {
        if (!isBotConfiguredAndEnabled()) {
            throw new IllegalStateException("El bot de WhatsApp está deshabilitado o falta WHATSAPP_BOT_API_KEY en el servidor.");
        }
        String formatted = formatArgentineNumber(rawPhone);
        if (formatted.isBlank()) {
            throw new IllegalArgumentException("Número de WhatsApp inválido.");
        }
        try {
            String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
            String body = objectMapper.writeValueAsString(Map.of(
                    "number", formatted,
                    "text", text
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/message/sendText/" + URLEncoder.encode(instanceName, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .header("apikey", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                log.info("✔ [WhatsAppBot] Mensaje enviado a {}", formatted);
                return true;
            }
            log.warn("⚠ [WhatsAppBot] Evolution API respondió HTTP {}: {}", resp.statusCode(), resp.body());
            return false;
        } catch (Exception e) {
            log.warn("⚠ [WhatsAppBot] Error comunicando con Evolution API: {}", e.getMessage());
            return false;
        }
    }

    public void notificarReservaConfirmada(Reserva reserva) {
        if (!isBotConfiguredAndEnabled() || reserva == null) return;
        String phone = reserva.getTelefono();
        if (phone == null || phone.isBlank()) return;

        String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "DondeJuego";
        String fechaHora = reserva.getFechaHora() != null ? reserva.getFechaHora().format(FECHA_HORA_FMT) + " hs" : "a confirmar";
        String cancha = reserva.getNombreCanchaAsignada() != null
                ? reserva.getNombreCanchaAsignada()
                : (reserva.getTipoCanchaReservada() != null ? reserva.getTipoCanchaReservada() : "Cancha");
        BigDecimal saldo = reserva.getSaldoPendiente() != null ? reserva.getSaldoPendiente() : BigDecimal.ZERO;

        String texto = "✅ *¡Turno registrado en " + complejoNombre + "!*\n\n"
                + "🆔 *Reserva:* #" + reserva.getId() + "\n"
                + "⚽ *Cancha:* " + cancha + "\n"
                + "📅 *Día y Hora:* " + fechaHora + "\n"
                + (saldo.compareTo(BigDecimal.ZERO) > 0
                        ? "💵 *Saldo al llegar:* $" + saldo.toBigInteger() + "\n\n"
                        : "💳 *Estado:* Pagado total\n\n")
                + "📍 *Tu reserva:* " + buildClubUrl(reserva.getComplejo()) + "\n"
                + "_Recordá llegar 10 minutos antes. ¡Buen partido!_";

        sendTextAsync(phone, texto);
    }

    public void notificarRecordatorioTurno(Reserva reserva) {
        if (!isBotConfiguredAndEnabled() || reserva == null) return;
        String phone = reserva.getTelefono();
        if (phone == null || phone.isBlank()) return;

        String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "tu complejo";
        String hora = reserva.getFechaHora() != null ? reserva.getFechaHora().toLocalTime().toString().substring(0, 5) : "";
        String cancha = reserva.getNombreCanchaAsignada() != null
                ? reserva.getNombreCanchaAsignada()
                : (reserva.getTipoCanchaReservada() != null ? reserva.getTipoCanchaReservada() : "Cancha");

        String texto = "⏰ *Recordatorio de DondeJuego*\n\n"
                + "¡Hola " + (reserva.getCliente() != null ? reserva.getCliente() : "crack") + "! Hoy jugás a las *" + hora + " hs* en *" + complejoNombre + "* (" + cancha + ").\n"
                + "📍 " + (reserva.getComplejo() != null && reserva.getComplejo().getUbicacion() != null ? reserva.getComplejo().getUbicacion() : "") + "\n"
                + "¡Nos vemos en la cancha!";

        sendTextAsync(phone, texto);
    }

    public void notificarSuspensionLluvia(Reserva reserva, String motivo) {
        if (!isBotConfiguredAndEnabled() || reserva == null) return;
        String phone = reserva.getTelefono();
        if (phone == null || phone.isBlank()) return;

        String complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "el complejo";
        String fecha = reserva.getFechaHora() != null ? reserva.getFechaHora().format(FECHA_HORA_FMT) + " hs" : "";
        String texto = "🌧️ *Aviso de Suspensión por Clima — " + complejoNombre + "*\n\n"
                + "Hola " + (reserva.getCliente() != null ? reserva.getCliente() : "") + ", tuvimos que suspender tu turno #" + reserva.getId()
                + " del *" + fecha + "*.\n"
                + "📝 *Motivo:* " + (motivo != null && !motivo.isBlank() ? motivo : "Lluvia / mal tiempo") + "\n"
                + "💳 Si ya habías abonado seña o total, el monto queda acreditado automáticamente como *Saldo a Favor* para tu próxima reserva en " + buildClubUrl(reserva.getComplejo());

        sendTextAsync(phone, texto);
    }

    public void notificarCupoLiberadoListaEspera(ListaEsperaTurno item, Complejo complejo, String fechaHoraTexto) {
        if (!isBotConfiguredAndEnabled() || item == null) return;
        String phone = item.getTelefono();
        if (phone == null || phone.isBlank()) return;

        String nombreClub = complejo != null ? complejo.getNombre() : "el club";
        String texto = "🔔 *¡Se liberó una cancha en " + nombreClub + "!*\n\n"
                + "Hola " + (item.getNombreCliente() != null ? item.getNombreCliente() : "crack") + ", se liberó *"
                + item.getTipoCancha() + "* para el *" + fechaHoraTexto + "*.\n"
                + "👉 Reservala ahora antes de que la tome otro grupo: " + buildClubUrl(complejo);

        sendTextAsync(phone, texto);
    }

    /**
     * Máquina de respuesta automática para mensajes entrantes desde Evolution API.
     */
    @Transactional(readOnly = true)
    public String generarRespuestaInteractiva(String senderPhone, String pushName, String rawText) {
        String norm = normalizarTexto(rawText);
        String cleanCmd = norm.replaceAll("[!¡?¿.,]", "").trim();
        String saludoNombre = (pushName != null && !pushName.isBlank()) ? pushName.trim().split("\\s+")[0] : "";

        if (cleanCmd.equals("5") || norm.contains("mis turno") || norm.contains("mis reserva")
                || norm.equals("reservas") || norm.equals("turnos activos")
                || norm.contains("mi reserva") || norm.contains("mi turno")) {
            return construirRespuestaMisTurnos(senderPhone, saludoNombre);
        }

        if (cleanCmd.equals("3") || norm.contains("precio") || norm.contains("tarifa")
                || norm.contains("cuanto sale") || norm.contains("cuanto cuesta") || norm.contains("valor")
                || norm.contains("sena") || norm.contains("alias") || norm.contains("cbu")
                || norm.contains("transferencia") || norm.contains("pagar") || norm.contains("pago")
                || norm.contains("mercadopago") || norm.contains("mercado pago") || norm.contains("efectivo")
                || norm.contains("adicional") || norm.contains("extra") || norm.contains("cupon")) {
            return construirRespuestaPreciosYMediosPago(saludoNombre);
        }

        if (cleanCmd.equals("4") || norm.contains("ubicacion") || norm.contains("direccion")
                || norm.contains("donde queda") || norm.contains("donde esta") || norm.contains("como llegar")
                || norm.contains("mapa") || norm.contains("maps") || norm.contains("servicio")
                || norm.contains("vestuario") || norm.contains("parrilla") || norm.contains("estacionamiento")
                || norm.contains("cantina") || norm.contains("telefono") || norm.contains("contacto")
                || norm.contains("abre") || norm.contains("cierra") || norm.contains("techo")
                || norm.contains("cesped")) {
            return construirRespuestaUbicacionYServicios(saludoNombre);
        }

        if (cleanCmd.equals("6") || norm.contains("torneo") || norm.contains("copa")
                || norm.contains("campeonato") || norm.contains("falta 1") || norm.contains("falta uno")
                || norm.contains("jugadores") || norm.contains("lista de espera") || norm.contains("espera")
                || norm.contains("quiz") || norm.contains("comunidad")) {
            return construirRespuestaComunidadYTorneos(saludoNombre);
        }

        if (cleanCmd.equals("2") || norm.contains("manana")) {
            LocalDate targetDate = LocalDate.now(ARGENTINA_ZONE).plusDays(1);
            return construirRespuestaDisponibilidad(targetDate, saludoNombre, true);
        }

        if (cleanCmd.equals("1") || norm.contains("hoy") || norm.contains("horario")
                || norm.contains("turno") || norm.contains("cancha") || norm.contains("libre")
                || norm.contains("disponib") || norm.contains("reservar") || norm.contains("alquilar")
                || norm.contains("jugar")) {
            LocalDate targetDate = LocalDate.now(ARGENTINA_ZONE);
            return construirRespuestaDisponibilidad(targetDate, saludoNombre, false);
        }

        return construirMenuPrincipal(saludoNombre);
    }

    private String construirMenuPrincipal(String nombre) {
        List<Complejo> activos = complejoRepositorio.findByActivoTrue();
        StringBuilder sb = new StringBuilder();
        sb.append("👋 *¡Hola").append(nombre.isEmpty() ? "" : " " + nombre).append("! Soy Tito, tu asistente 24/7 de DondeJuego.*\n");
        if (!activos.isEmpty()) {
            sb.append("🏟️ Predio activo: *").append(activos.get(0).getNombre()).append("*\n");
        }
        sb.append("\nElegí una opción escribiendo el *número* o la *palabra clave*:\n\n")
                .append("1️⃣ *HOY* — Ver horarios libres de hoy\n")
                .append("2️⃣ *MAÑANA* — Ver horarios libres de mañana\n")
                .append("3️⃣ *PRECIOS* — Tarifas, extras, seña y Alias/CBU\n")
                .append("4️⃣ *UBICACIÓN* — Dirección, Google Maps y servicios\n")
                .append("5️⃣ *MIS TURNOS* — Consultar tus reservas activas\n")
                .append("6️⃣ *TORNEOS / FALTA 1* — Torneos, lista de espera y comunidad\n\n");
        if (!activos.isEmpty()) {
            sb.append("🌐 *Reservá directo online:* ").append(buildClubUrl(activos.get(0))).append("\n");
        }
        sb.append("_Tip: También podés preguntarme directo, por ejemplo: \"cuánto sale\", \"dónde queda\" o \"horarios mañana\"._");
        return sb.toString();
    }

    private String construirRespuestaPreciosYMediosPago(String nombre) {
        List<Complejo> activos = complejoRepositorio.findByActivoTrue();
        if (activos.isEmpty()) {
            return "No hay complejos activos configurados en este momento. Consultá en " + frontendUrl;
        }
        LocalDate hoy = LocalDate.now(ARGENTINA_ZONE);
        StringBuilder sb = new StringBuilder();
        sb.append("💵 *Tarifas, Adicionales y Medios de Pago*\n");
        if (!nombre.isEmpty()) {
            sb.append("Hola *").append(nombre).append("*, te paso el detalle actualizado:\n");
        }
        sb.append("\n");

        int count = 0;
        for (Complejo c : activos) {
            if (count >= 3) break;
            sb.append("🏟️ *").append(c.getNombre()).append("* (Turnos de ")
                    .append(c.getDuracionTurnoMinutos() != null ? c.getDuracionTurnoMinutos() : 60).append(" min)\n");

            if (c.getCanchaPrices() != null && !c.getCanchaPrices().isEmpty()) {
                for (Map.Entry<String, Double> p : c.getCanchaPrices().entrySet()) {
                    Integer cant = c.getCanchaCounts() != null ? c.getCanchaCounts().get(p.getKey()) : null;
                    sb.append("• *").append(p.getKey()).append("*");
                    if (cant != null) sb.append(" (").append(cant).append(" canchas)");
                    sb.append(": *$").append(formatPesos(p.getValue())).append("*\n");
                }
            }
            if (c.getCanchaPricesPico() != null && !c.getCanchaPricesPico().isEmpty()
                    && c.getHoraInicioPico() != null && c.getHoraFinPico() != null) {
                for (Map.Entry<String, Double> pp : c.getCanchaPricesPico().entrySet()) {
                    if (pp.getValue() != null && pp.getValue() > 0) {
                        sb.append("  ⚡ Nocturno/Pico (").append(c.getHoraInicioPico().toString().substring(0, 5))
                                .append("-").append(c.getHoraFinPico().toString().substring(0, 5)).append("): *$")
                                .append(formatPesos(pp.getValue())).append("*\n");
                    }
                }
            }
            if (c.getDescuentoHorarioVallePct() != null && c.getDescuentoHorarioVallePct() > 0
                    && c.getHoraInicioValle() != null && c.getHoraFinValle() != null) {
                sb.append("  🕒 Descuento Horario Valle (-").append(c.getDescuentoHorarioVallePct()).append("%): ")
                        .append(c.getHoraInicioValle().toString().substring(0, 5)).append(" a ")
                        .append(c.getHoraFinValle().toString().substring(0, 5)).append(" hs\n");
            }
            if (c.getAdicionalesPrecios() != null && !c.getAdicionalesPrecios().isEmpty()) {
                sb.append("🎽 *Extras opcionales:*\n");
                for (Map.Entry<String, Double> ex : c.getAdicionalesPrecios().entrySet()) {
                    sb.append("  + ").append(ex.getKey()).append(": $").append(formatPesos(ex.getValue())).append("\n");
                }
            }

            List<String> metodos = new ArrayList<>();
            metodos.add("Mercado Pago");
            if (Boolean.TRUE.equals(c.getPermiteTransferencia())) metodos.add("Transferencia");
            if (Boolean.TRUE.equals(c.getPermiteEfectivo())) metodos.add("Efectivo en predio");
            sb.append("💳 *Medios de pago:* ").append(String.join(" · ", metodos)).append("\n");
            if (Boolean.TRUE.equals(c.getPermiteSena()) && c.getPorcentajeSena() != null) {
                sb.append("📌 *Seña para reservar:* ").append(Math.round(c.getPorcentajeSena())).append("% online (o 100% total)\n");
            }
            if (Boolean.TRUE.equals(c.getPermiteTransferencia()) && c.getAliasBancario() != null && !c.getAliasBancario().isBlank()) {
                sb.append("🏦 *Alias:* `").append(c.getAliasBancario()).append("`");
                if (c.getBancoNombre() != null && !c.getBancoNombre().isBlank()) {
                    sb.append(" (").append(c.getBancoNombre()).append(")");
                }
                sb.append("\n");
            }

            List<CuponDescuento> cupones = cuponDescuentoRepositorio.findByComplejoIdOrderByIdDesc(c.getId()).stream()
                    .filter(cu -> Boolean.TRUE.equals(cu.getActivo())
                            && (cu.getValidoDesde() == null || !hoy.isBefore(cu.getValidoDesde()))
                            && (cu.getValidoHasta() == null || !hoy.isAfter(cu.getValidoHasta()))
                            && cu.getUsosActuales() < cu.getUsosMaximos())
                    .limit(2)
                    .toList();
            if (!cupones.isEmpty()) {
                sb.append("🎟️ *Cupón disponible en web:* ");
                for (int idx = 0; idx < cupones.size(); idx++) {
                    CuponDescuento cu = cupones.get(idx);
                    if (idx > 0) sb.append(" · ");
                    sb.append("*").append(cu.getCodigo()).append("* (-").append(cu.getPorcentajeDescuento()).append("%)");
                }
                sb.append("\n");
            }
            sb.append("👉 Reservá online: ").append(buildClubUrl(c)).append("\n\n");
            count++;
        }

        sb.append("💬 Escribí *1* (Hoy), *2* (Mañana), *4* (Ubicación) o *0* (Menú).");
        return sb.toString();
    }

    private String construirRespuestaUbicacionYServicios(String nombre) {
        List<Complejo> activos = complejoRepositorio.findByActivoTrue();
        if (activos.isEmpty()) {
            return "No hay complejos activos registrados en este momento en " + frontendUrl;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("📍 *Ubicación, Horarios y Servicios*\n");
        if (!nombre.isEmpty()) {
            sb.append("Hola *").append(nombre).append("*, acá tenés cómo llegar y qué ofrece el predio:\n");
        }
        sb.append("\n");

        int count = 0;
        for (Complejo c : activos) {
            if (count >= 3) break;
            sb.append("🏟️ *").append(c.getNombre()).append("*\n");
            if (c.getUbicacion() != null && !c.getUbicacion().isBlank()) {
                sb.append("📌 *Dirección:* ").append(c.getUbicacion()).append("\n");
            }
            if (c.getHorarioApertura() != null && c.getHorarioCierre() != null) {
                sb.append("⏰ *Horario:* ").append(c.getHorarioApertura().toString().substring(0, 5))
                        .append(" a ").append(c.getHorarioCierre().toString().substring(0, 5)).append(" hs\n");
            }
            if (c.getTelefono() != null && !c.getTelefono().isBlank()) {
                sb.append("📞 *Teléfono / WhatsApp:* ").append(c.getTelefono()).append("\n");
            }
            if (c.getCanchaSurfaces() != null && !c.getCanchaSurfaces().isEmpty()) {
                for (Map.Entry<String, String> sup : c.getCanchaSurfaces().entrySet()) {
                    boolean ilum = c.getCanchaIluminacion() != null && Boolean.TRUE.equals(c.getCanchaIluminacion().get(sup.getKey()));
                    boolean techo = c.getCanchaTecho() != null && Boolean.TRUE.equals(c.getCanchaTecho().get(sup.getKey()));
                    sb.append("⚽ *").append(sup.getKey()).append(":* ").append(sup.getValue());
                    if (ilum) sb.append(" · LED");
                    if (techo) sb.append(" · Techada");
                    sb.append("\n");
                }
            }
            if (c.getServiciosIncluidos() != null && !c.getServiciosIncluidos().isEmpty()) {
                sb.append("✨ *Instalaciones:* ").append(String.join(" · ", c.getServiciosIncluidos())).append("\n");
            }
            sb.append("🗺️ *Google Maps:* ").append(buildMapsUrl(c)).append("\n");
            sb.append("🌐 *Turnos online:* ").append(buildClubUrl(c)).append("\n\n");
            count++;
        }

        sb.append("💬 Escribí *1* (Hoy), *3* (Precios y Alias) o *0* (Menú).");
        return sb.toString();
    }

    private String construirRespuestaComunidadYTorneos(String nombre) {
        List<Complejo> activos = complejoRepositorio.findByActivoTrue();
        StringBuilder sb = new StringBuilder();
        sb.append("🏆 *Torneos, Lista de Espera y Comunidad DondeJuego*\n");
        if (!nombre.isEmpty()) {
            sb.append("Hola *").append(nombre).append("*, mirá todo lo que podés usar en la plataforma:\n");
        }
        sb.append("\n");

        boolean encontroTorneo = false;
        for (Complejo c : activos) {
            List<Torneo> torneos = torneoRepositorio.findByComplejoIdOrderByFechaInicioDesc(c.getId()).stream()
                    .filter(t -> t.getEstado() != null && !"FINALIZADO".equalsIgnoreCase(t.getEstado()))
                    .limit(3)
                    .toList();
            if (!torneos.isEmpty()) {
                encontroTorneo = true;
                sb.append("🏟️ *Torneos en ").append(c.getNombre()).append(":*\n");
                for (Torneo t : torneos) {
                    sb.append("• *").append(t.getNombre()).append("* (").append(t.getDisciplina()).append(") · ")
                            .append(t.getEstado()).append(" · Inicio ").append(t.getFechaInicio().format(FECHA_FMT));
                    if (t.getPrecioInscripcion() != null && t.getPrecioInscripcion().compareTo(BigDecimal.ZERO) > 0) {
                        sb.append(" · Inscripción $").append(formatPesos(t.getPrecioInscripcion()));
                    }
                    sb.append("\n");
                }
                sb.append("👉 Ver fixture e inscribirse: ").append(buildClubUrl(c)).append("\n\n");
            }
        }
        if (!encontroTorneo) {
            sb.append("🏆 *Torneos:* Todavía no hay torneos abiertos publicados esta semana. Consultá novedades en ")
                    .append(!activos.isEmpty() ? buildClubUrl(activos.get(0)) : frontendUrl).append("\n\n");
        }

        sb.append("🔔 *Lista de Espera Inteligente:*\n")
                .append("Si tu horario ya está ocupado en la web, anotate en *Lista de Espera* y Tito te avisa por acá al instante si otro grupo libera la cancha.\n\n")
                .append("🤝 *¿Te falta 1 jugador o buscás partido?*\n")
                .append("Entrá al portal *Me falta 1* y sumate al *Quiz Futbolero Diario*: ")
                .append(frontendUrl).append("/app\n\n")
                .append("💬 Escribí *1* (Horarios hoy), *3* (Precios) o *0* (Menú).");
        return sb.toString();
    }

    private String construirRespuestaMisTurnos(String senderPhone, String nombre) {
        String digits = senderPhone != null ? senderPhone.replaceAll("[^0-9]", "") : "";
        if (digits.length() < 7) {
            return "No pudimos identificar tu número telefónico para buscar reservas. Consultá en " + frontendUrl + "/app";
        }
        String suffix = digits.length() > 8 ? digits.substring(digits.length() - 8) : digits;
        LocalDateTime ahoraArg = LocalDateTime.now(ARGENTINA_ZONE);

        List<Reserva> activas = reservaRepositorio.findActivasByTelefonoSuffix(suffix).stream()
                .filter(r -> r.getFechaHora() != null && r.getFechaHora().isAfter(ahoraArg.minusHours(1)))
                .sorted(Comparator.comparing(Reserva::getFechaHora))
                .limit(5)
                .toList();

        if (activas.isEmpty()) {
            return "📋 *Tus Turnos en DondeJuego*\n\n"
                    + (nombre.isEmpty() ? "" : "Hola *" + nombre + "*, ") + "no encontramos turnos próximos asociados a este WhatsApp.\n\n"
                    + "Escribí *1* (Hoy), *2* (Mañana), *3* (Precios) o *0* (Menú) · Web: " + frontendUrl + "/complejos";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("📋 *Tus próximos turnos confirmados:*\n\n");
        for (Reserva r : activas) {
            String club = r.getComplejo() != null ? r.getComplejo().getNombre() : "Complejo";
            String cancha = r.getNombreCanchaAsignada() != null
                    ? r.getNombreCanchaAsignada()
                    : r.getTipoCanchaReservada();
            String fecha = r.getFechaHora().format(FECHA_HORA_FMT);
            sb.append("• *#").append(r.getId()).append("* — ").append(club)
                    .append(" (").append(cancha).append(")\n  📅 ")
                    .append(fecha).append(" hs");
            if (r.getSaldoPendiente() != null && r.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0) {
                sb.append(" · Resta abonar $").append(formatPesos(r.getSaldoPendiente()));
            } else {
                sb.append(" · Pagado ✓");
            }
            sb.append("\n");
        }
        sb.append("\nGestioná tus reservas en ").append(frontendUrl).append("/app · Escribí *0* para el Menú.");
        return sb.toString();
    }

    private String construirRespuestaDisponibilidad(LocalDate fecha, String nombre, boolean esManana) {
        List<Complejo> activos = complejoRepositorio.findByActivoTrue();
        if (activos.isEmpty()) {
            return "👋 ¡Hola! Soy *Tito* de DondeJuego. Todavía no hay complejos activos cargados en este momento.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("👋 *¡Hola").append(nombre.isEmpty() ? "" : " " + nombre).append("! Soy Tito, tu asistente de DondeJuego.*\n");
        sb.append("📅 *Turnos disponibles para ").append(esManana ? "MAÑANA" : "HOY")
                .append(" (").append(fecha.format(FECHA_FMT)).append("):*\n\n");

        LocalTime horaActual = LocalTime.now(ARGENTINA_ZONE);
        LocalDate hoyArg = LocalDate.now(ARGENTINA_ZONE);
        int complejosMostrados = 0;

        for (Complejo complejo : activos) {
            if (complejosMostrados >= 3) break;
            Map<String, Integer> counts = complejo.getCanchaCounts();
            if (counts == null || counts.isEmpty()) continue;

            sb.append("🏟️ *").append(complejo.getNombre()).append("*\n");
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                String tipoCancha = entry.getKey();
                int totalCanchas = entry.getValue() != null ? entry.getValue() : 0;
                if (totalCanchas <= 0) continue;

                Double precioBase = complejo.getCanchaPrices() != null ? complejo.getCanchaPrices().get(tipoCancha) : null;
                List<String> libresTexto = listarHorariosLibresTexto(complejo, tipoCancha, totalCanchas, fecha, hoyArg, horaActual);
                sb.append("⚽ _").append(tipoCancha);
                if (precioBase != null && precioBase > 0) {
                    sb.append(" ($").append(formatPesos(precioBase)).append(")");
                }
                sb.append(":_ ");
                if (libresTexto.isEmpty()) {
                    sb.append("Sin cupos libres restantes.\n");
                } else {
                    sb.append(String.join(" · ", libresTexto.subList(0, Math.min(12, libresTexto.size()))));
                    if (libresTexto.size() > 12) sb.append(" *(+" + (libresTexto.size() - 12) + " más)*");
                    sb.append("\n");
                }
            }
            sb.append("👉 Reservá online al instante: ").append(buildClubUrl(complejo)).append("\n\n");
            complejosMostrados++;
        }

        sb.append("💬 Comandos rápidos:\n")
                .append("• *2* o *MAÑANA* — Turnos de mañana\n")
                .append("• *3* o *PRECIOS* — Tarifas, extras y Alias/CBU\n")
                .append("• *4* o *UBICACIÓN* — Dirección, Google Maps y servicios\n")
                .append("• *5* o *MIS TURNOS* · *0* — Menú completo");
        return sb.toString();
    }

    private String formatPesos(Number amount) {
        if (amount == null) return "0";
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-AR"));
        return nf.format(Math.round(amount.doubleValue()));
    }

    private String buildMapsUrl(Complejo c) {
        if (c == null) return "https://maps.google.com";
        if (c.getGoogleMapsUrl() != null && !c.getGoogleMapsUrl().isBlank()) {
            return c.getGoogleMapsUrl().trim();
        }
        String query = (c.getNombre() != null ? c.getNombre() : "") + " " + (c.getUbicacion() != null ? c.getUbicacion() : "");
        return "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
    }

    private List<String> listarHorariosLibresTexto(Complejo complejo, String tipoCancha, int totalCanchas,
                                                    LocalDate fecha, LocalDate hoyArg, LocalTime horaActual) {
        LocalTime apertura = complejo.getHorarioApertura() != null ? complejo.getHorarioApertura() : LocalTime.of(9, 0);
        LocalTime cierre = complejo.getHorarioCierre() != null ? complejo.getHorarioCierre() : LocalTime.of(23, 59);
        int duracionMin = (complejo.getDuracionTurnoMinutos() != null && complejo.getDuracionTurnoMinutos() >= 30)
                ? complejo.getDuracionTurnoMinutos()
                : 60;

        int aperturaMins = apertura.getHour() * 60 + apertura.getMinute();
        int cierreMins = cierre.getHour() * 60 + cierre.getMinute();
        if (cierre.getHour() == 23 && cierre.getMinute() >= 55) {
            cierreMins = 24 * 60;
        } else if (cierreMins <= aperturaMins) {
            cierreMins += 24 * 60;
        }

        List<Reserva> ocupadas = reservaRepositorio.findOccupiedSlotsByComplejoAndTipoCanchaAndDate(complejo.getId(), tipoCancha, fecha);
        List<String> libres = new ArrayList<>();

        for (int startMins = aperturaMins; startMins + duracionMin <= cierreMins; startMins += duracionMin) {
            int sHour = (startMins / 60) % 24;
            int sMin = startMins % 60;
            LocalTime slotInicio = LocalTime.of(sHour, sMin);
            boolean cruceDia = startMins >= 24 * 60;

            if (!cruceDia && fecha.equals(hoyArg) && !slotInicio.isAfter(horaActual)) {
                continue;
            }

            LocalDate slotDate = cruceDia ? fecha.plusDays(1) : fecha;
            LocalDateTime slotStartDt = LocalDateTime.of(slotDate, slotInicio);
            LocalDateTime slotEndDt = slotStartDt.plusMinutes(duracionMin);
            long cantOcupadas = ocupadas.stream()
                    .filter(r -> {
                        int d = r.getDuracionMinutos() != null ? r.getDuracionMinutos() : duracionMin;
                        LocalDateTime rEnd = r.getFechaHora().plusMinutes(d);
                        return r.getFechaHora().isBefore(slotEndDt) && rEnd.isAfter(slotStartDt);
                    })
                    .count();

            int disponibles = Math.max(0, totalCanchas - (int) cantOcupadas);
            if (disponibles > 0) {
                libres.add(String.format("%02d:%02dhs (%d)", sHour, sMin, disponibles));
            }
        }
        return libres;
    }

    public Map<String, Object> obtenerEstadoBot() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("enabled", botEnabled);
        status.put("configured", isBotConfiguredAndEnabled());
        status.put("instance", instanceName);
        status.put("webhookUrl", resolvePublicWebhookUrl());
        status.put("connectionState", "disabled");

        if (!isBotConfiguredAndEnabled()) {
            return status;
        }

        try {
            String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/instance/connectionState/" + URLEncoder.encode(instanceName, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(5))
                    .header("apikey", apiKey)
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                String state = root.path("instance").path("state").asText(root.path("state").asText("close"));
                status.put("connectionState", state);
            } else if (resp.statusCode() == 404) {
                status.put("connectionState", "not_created");
            } else {
                status.put("connectionState", "unreachable");
            }
        } catch (Exception e) {
            status.put("connectionState", "unreachable");
            status.put("error", e.getMessage());
        }
        return status;
    }

    public Map<String, Object> inicializarYGenerarQr() {
        if (!isBotConfiguredAndEnabled()) {
            throw new IllegalStateException("Activá WHATSAPP_BOT_ENABLED=true y configurá WHATSAPP_BOT_API_KEY en el servidor.");
        }
        String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
        String hookUrl = resolveInternalWebhookUrl();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("instance", instanceName);
        result.put("webhookUrl", resolvePublicWebhookUrl());

        try {
            // Intentar crear instancia (si ya existe, Evolution devolverá 403/400 y seguimos a connect + set webhook)
            String createPayload = objectMapper.writeValueAsString(Map.of(
                    "instanceName", instanceName,
                    "qrcode", true,
                    "integration", "WHATSAPP-BAILEYS",
                    "webhook", Map.of(
                            "url", hookUrl,
                            "byEvents", false,
                            "base64", false,
                            "events", List.of("MESSAGES_UPSERT")
                    )
            ));
            HttpRequest createReq = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/instance/create"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .header("apikey", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(createPayload))
                    .build();
            HttpResponse<String> createResp = httpClient.send(createReq, HttpResponse.BodyHandlers.ofString());
            if (createResp.statusCode() >= 200 && createResp.statusCode() < 300) {
                JsonNode createdJson = objectMapper.readTree(createResp.body());
                String qr = createdJson.path("qrcode").path("base64").asText("");
                if (!qr.isBlank()) {
                    result.put("qrBase64", qr);
                }
            }

            // Asegurar webhook actualizado en instancia existente
            String hookPayload = objectMapper.writeValueAsString(Map.of(
                    "webhook", Map.of(
                            "enabled", true,
                            "url", hookUrl,
                            "webhookByEvents", false,
                            "events", List.of("MESSAGES_UPSERT")
                    )
            ));
            HttpRequest hookReq = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/webhook/set/" + URLEncoder.encode(instanceName, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/json")
                    .header("apikey", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(hookPayload))
                    .build();
            httpClient.send(hookReq, HttpResponse.BodyHandlers.ofString());

            // Solicitar QR actual o estado de conexión
            HttpRequest connReq = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/instance/connect/" + URLEncoder.encode(instanceName, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(8))
                    .header("apikey", apiKey)
                    .GET()
                    .build();
            HttpResponse<String> connResp = httpClient.send(connReq, HttpResponse.BodyHandlers.ofString());
            if (connResp.statusCode() >= 200 && connResp.statusCode() < 300) {
                JsonNode json = objectMapper.readTree(connResp.body());
                String base64 = json.path("base64").asText("");
                if (!base64.isBlank()) {
                    result.put("qrBase64", base64);
                }
                String state = json.path("instance").path("state").asText(json.path("state").asText("connecting"));
                result.put("connectionState", state);
            }
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo conectar con Evolution API: " + e.getMessage(), e);
        }
    }

    private String resolveInternalWebhookUrl() {
        String base = (apiUrl != null && apiUrl.contains("evolution-api"))
                ? "http://backend:8080"
                : (backendUrl != null ? backendUrl : "https://dondejuego.tech");
        if (webhookSecret != null && !webhookSecret.isBlank()) {
            return base + "/api/whatsapp/webhook?secret=" + URLEncoder.encode(webhookSecret, StandardCharsets.UTF_8);
        }
        return base + "/api/whatsapp/webhook";
    }

    private String resolvePublicWebhookUrl() {
        String base = (backendUrl != null && !backendUrl.isBlank()) ? backendUrl : "https://dondejuego.tech";
        return base + "/api/whatsapp/webhook";
    }

    private String normalizarTexto(String input) {
        if (input == null) return "";
        String norm = Normalizer.normalize(input, Normalizer.Form.NFD);
        return norm.replaceAll("\\p{InCombiningDiacriticalMarks}+", "").toLowerCase().trim();
    }
}
