package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ListaEsperaTurno;
import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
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
        String saludoNombre = (pushName != null && !pushName.isBlank()) ? pushName.trim().split("\\s+")[0] : "";

        if (norm.contains("mis turno") || norm.contains("mis reserva") || norm.equals("reservas") || norm.equals("turnos activos")) {
            return construirRespuestaMisTurnos(senderPhone, saludoNombre);
        }

        boolean pideManana = norm.contains("manana");
        LocalDate targetDate = pideManana
                ? LocalDate.now(ARGENTINA_ZONE).plusDays(1)
                : LocalDate.now(ARGENTINA_ZONE);

        return construirRespuestaDisponibilidad(targetDate, saludoNombre, pideManana);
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
                    + "Escribí *HORARIOS* para ver canchas libres hoy o entrá a " + frontendUrl + "/complejos";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("📋 *Tus próximos turnos confirmados:*\n\n");
        for (Reserva r : activas) {
            String club = r.getComplejo() != null ? r.getComplejo().getNombre() : "Complejo";
            String fecha = r.getFechaHora().format(FECHA_HORA_FMT);
            sb.append("• *#").append(r.getId()).append("* — ").append(club)
                    .append(" (").append(r.getTipoCanchaReservada()).append(")\n  📅 ")
                    .append(fecha).append(" hs\n");
        }
        sb.append("\nGestioná tus reservas en ").append(frontendUrl).append("/app");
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

                List<String> libresTexto = listarHorariosLibresTexto(complejo, tipoCancha, totalCanchas, fecha, hoyArg, horaActual);
                sb.append("⚽ _").append(tipoCancha).append(":_ ");
                if (libresTexto.isEmpty()) {
                    sb.append("Sin cupos libres restantes.\n");
                } else {
                    sb.append(String.join(" · ", libresTexto.subList(0, Math.min(6, libresTexto.size()))));
                    if (libresTexto.size() > 6) sb.append(" *(+" + (libresTexto.size() - 6) + " más)*");
                    sb.append("\n");
                }
            }
            sb.append("👉 Reservá online: ").append(buildClubUrl(complejo)).append("\n\n");
            complejosMostrados++;
        }

        sb.append("💬 Comandos rápidos:\n")
                .append("• Escribí *MAÑANA* para ver turnos de mañana\n")
                .append("• Escribí *MIS TURNOS* para consultar tus reservas");
        return sb.toString();
    }

    private List<String> listarHorariosLibresTexto(Complejo complejo, String tipoCancha, int totalCanchas,
                                                    LocalDate fecha, LocalDate hoyArg, LocalTime horaActual) {
        LocalTime apertura = complejo.getHorarioApertura() != null ? complejo.getHorarioApertura() : LocalTime.of(9, 0);
        LocalTime cierre = complejo.getHorarioCierre() != null ? complejo.getHorarioCierre() : LocalTime.of(23, 59);
        int duracionMin = (complejo.getDuracionTurnoMinutos() != null && complejo.getDuracionTurnoMinutos() > 0)
                ? complejo.getDuracionTurnoMinutos()
                : 60;

        List<Reserva> ocupadas = reservaRepositorio.findOccupiedSlotsByComplejoAndTipoCanchaAndDate(complejo.getId(), tipoCancha, fecha);
        List<String> libres = new ArrayList<>();
        LocalTime cursor = apertura;

        for (int iter = 0; iter < 48; iter++) {
            LocalTime slotEnd = cursor.plusMinutes(duracionMin);
            if (!cierre.equals(LocalTime.of(23, 59)) && cursor.isAfter(cierre)) break;
            if (fecha.equals(hoyArg) && !cursor.isAfter(horaActual)) {
                cursor = slotEnd;
                if (!cursor.isAfter(apertura)) break;
                continue;
            }

            LocalDateTime slotStartDt = LocalDateTime.of(fecha, cursor);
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
                libres.add(cursor.toString().substring(0, 5) + "hs (" + disponibles + ")");
            }
            LocalTime next = cursor.plusMinutes(duracionMin);
            if (!next.isAfter(cursor) || next.equals(LocalTime.MIDNIGHT)) break;
            cursor = next;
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
