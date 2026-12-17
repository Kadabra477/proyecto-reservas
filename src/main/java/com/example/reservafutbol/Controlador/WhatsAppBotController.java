package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Servicio.WhatsAppBotService;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Controlador para el bot de WhatsApp "Tito" (Evolution API):
 * recibe mensajes entrantes vía webhook y expone gestión de estado/QR al dueño.
 */
@RestController
@RequestMapping("/api/whatsapp")
public class WhatsAppBotController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppBotController.class);

    @Autowired
    private WhatsAppBotService whatsAppBotService;

    @PostMapping("/webhook")
    public ResponseEntity<?> recibirWebhookEvolution(
            @RequestParam(value = "secret", required = false) String secretParam,
            @RequestHeader(value = "x-webhook-secret", required = false) String secretHeader,
            @RequestBody(required = false) JsonNode payload) {

        String configuredSecret = whatsAppBotService.getWebhookSecret();
        if (configuredSecret != null && !configuredSecret.isBlank()) {
            String provided = (secretParam != null && !secretParam.isBlank()) ? secretParam : secretHeader;
            if (!configuredSecret.equals(provided)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Webhook secret inválido"));
            }
        }

        if (payload == null) {
            return ResponseEntity.ok(Map.of("status", "empty"));
        }

        try {
            String event = payload.path("event").asText("").toLowerCase();
            if (!event.isBlank() && !event.contains("messages.upsert") && !event.contains("messages_upsert")) {
                return ResponseEntity.ok(Map.of("status", "ignored_event", "event", event));
            }

            JsonNode data = payload.path("data");
            JsonNode key = data.path("key");
            boolean fromMe = key.path("fromMe").asBoolean(false);
            String remoteJid = key.path("remoteJid").asText("");

            if (fromMe || remoteJid.isBlank() || remoteJid.endsWith("@g.us") || remoteJid.contains("status@broadcast")) {
                return ResponseEntity.ok(Map.of("status", "ignored_sender"));
            }

            JsonNode messageNode = data.path("message");
            String text = messageNode.path("conversation").asText("");
            if (text.isBlank()) {
                text = messageNode.path("extendedTextMessage").path("text").asText("");
            }
            if (text.isBlank()) {
                text = messageNode.path("buttonsResponseMessage").path("selectedDisplayText").asText("");
            }
            if (text.isBlank()) {
                return ResponseEntity.ok(Map.of("status", "no_text"));
            }

            String senderPhone = remoteJid.split("@")[0];
            String pushName = data.path("pushName").asText("");
            log.info("[WhatsAppBot] Mensaje entrante de {}: {}", senderPhone, text);

            String respuesta = whatsAppBotService.generarRespuestaInteractiva(senderPhone, pushName, text);
            whatsAppBotService.sendTextAsync(senderPhone, respuesta);

            return ResponseEntity.ok(Map.of("status", "replied", "replyPreview", respuesta));
        } catch (Exception e) {
            log.error("[WhatsAppBot] Error procesando webhook: {}", e.getMessage(), e);
            return ResponseEntity.ok(Map.of("status", "handled_with_error"));
        }
    }

    @GetMapping("/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<Map<String, Object>> obtenerEstado() {
        return ResponseEntity.ok(whatsAppBotService.obtenerEstadoBot());
    }

    @PostMapping("/conectar")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> conectarYGenerarQr() {
        try {
            return ResponseEntity.ok(whatsAppBotService.inicializarYGenerarQr());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/test")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> enviarMensajePrueba(@RequestBody Map<String, String> body) {
        String telefono = body != null ? body.get("telefono") : null;
        String mensaje = (body != null && body.get("mensaje") != null && !body.get("mensaje").isBlank())
                ? body.get("mensaje")
                : "⚽ ¡Hola! Mensaje de prueba de *Tito*, tu bot oficial de *DondeJuego*.";
        try {
            boolean sent = whatsAppBotService.sendTextSync(telefono, mensaje);
            if (sent) {
                return ResponseEntity.ok(Map.of("sent", true, "message", "Mensaje enviado por WhatsApp correctamente."));
            }
            return ResponseEntity.badRequest().body(Map.of("sent", false, "message", "Evolution API no pudo enviar el mensaje. Verificá que el QR esté vinculado."));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("sent", false, "message", e.getMessage()));
        }
    }

    @PostMapping("/simular")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<Map<String, String>> simularRespuestaBot(@RequestBody(required = false) Map<String, String> body) {
        String mensaje = (body != null && body.get("mensaje") != null) ? body.get("mensaje") : "hola";
        String telefono = (body != null && body.get("telefono") != null) ? body.get("telefono") : "2634200763";
        String nombre = (body != null && body.get("nombre") != null) ? body.get("nombre") : "Demo";
        String reply = whatsAppBotService.generarRespuestaInteractiva(telefono, nombre, mensaje);
        return ResponseEntity.ok(Map.of("prompt", mensaje, "reply", reply));
    }
}
