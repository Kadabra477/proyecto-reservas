package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.DTO.PagoDTO;
import com.example.reservafutbol.Modelo.EstadoReserva;
import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import com.example.reservafutbol.Servicio.EmailService;
import com.example.reservafutbol.Servicio.MercadoPagoService;
import com.example.reservafutbol.Servicio.PagoServicio;
import com.example.reservafutbol.Servicio.PdfGeneratorService;
import com.example.reservafutbol.Servicio.ReservaServicio;
import com.example.reservafutbol.Servicio.WhatsAppBotService;
import com.fasterxml.jackson.databind.JsonNode;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/pagos")
public class PagoController {

    private static final Logger log = LoggerFactory.getLogger(PagoController.class);

    private final ExecutorService asyncEmailExecutor = Executors.newFixedThreadPool(4);

    @PreDestroy
    public void cleanup() {
        asyncEmailExecutor.shutdown();
    }

    @Autowired
    private MercadoPagoService mercadoPagoService;

    @Autowired
    private ReservaServicio reservaServicio;

    @Autowired
    private PagoServicio pagoService;

    @Autowired
    private ReservaRepositorio reservaRepository;

    @Autowired(required = false)
    private PdfGeneratorService pdfGeneratorService;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private WhatsAppBotService whatsAppBotService;

    /**
     * Creación de preferencia de Mercado Pago.
     * SEGURIDAD CRÍTICA: Se recalcula estrictamente el monto desde la base de datos (Precio de la cancha)
     * para prevenir la vulnerabilidad de Manipulación de Precios desde el cliente (Price Tampering).
     */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/crear-preferencia/{reservaId}")
    public ResponseEntity<Map<String, String>> crearPreferencia(@PathVariable Long reservaId, @RequestBody(required = false) PagoDTO pagoDTO, Authentication authentication) {
        log.info("POST /api/pagos/crear-preferencia/{} recibido.", reservaId);
        Map<String, String> response = new HashMap<>();

        try {
            Optional<Reserva> reservaOptional = reservaServicio.obtenerReserva(reservaId);
            if (reservaOptional.isEmpty()) {
                log.warn("Intento de crear preferencia para reserva inexistente con ID: {}", reservaId);
                response.put("error", "Reserva no encontrada.");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            Reserva reserva = reservaOptional.get();
            if (authentication != null && authentication.isAuthenticated()) {
                boolean isStaffOrAdmin = authentication.getAuthorities().stream()
                        .anyMatch(a -> a.getAuthority().contains("ADMIN") || a.getAuthority().contains("OWNER") || a.getAuthority().contains("STAFF"));
                boolean isBookingOwner = reserva.getUsuario() != null
                        && reserva.getUsuario().getUsername() != null
                        && reserva.getUsuario().getUsername().equalsIgnoreCase(authentication.getName());
                if (!isStaffOrAdmin && !isBookingOwner) {
                    response.put("error", "No tenés permiso para gestionar el pago de esta reserva.");
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
                }
            }

            // ─── RECALCULAR MONTO OFICIAL DESDE LA BASE DE DATOS (NUNCA CONFIAR EN EL FRONTEND) ───
            BigDecimal montoTotalOficial = reserva.getMontoTotal();
            if (montoTotalOficial == null || montoTotalOficial.compareTo(BigDecimal.ZERO) <= 0) {
                montoTotalOficial = reserva.getPrecio();
            }
            if ((montoTotalOficial == null || montoTotalOficial.compareTo(BigDecimal.ZERO) <= 0) && reserva.getComplejo() != null) {
                java.time.LocalTime horaReserva = (reserva.getFechaHora() != null) ? reserva.getFechaHora().toLocalTime() : null;
                Double precioDB = reserva.getComplejo().obtenerPrecioParaHorario(reserva.getTipoCanchaReservada(), horaReserva);
                if (precioDB == null && reserva.getComplejo().getCanchaPrices() != null) {
                    precioDB = reserva.getComplejo().getCanchaPrices().get(reserva.getTipoCanchaReservada());
                }
                montoTotalOficial = (precioDB != null) ? BigDecimal.valueOf(precioDB) : BigDecimal.valueOf(20000.0);
            }

            BigDecimal montoFinal;
            if ("SENA".equalsIgnoreCase(reserva.getTipoCobro()) && reserva.getComplejo() != null && Boolean.TRUE.equals(reserva.getComplejo().getPermiteSena())) {
                double porcentaje = (reserva.getComplejo().getPorcentajeSena() != null && reserva.getComplejo().getPorcentajeSena() > 0)
                        ? reserva.getComplejo().getPorcentajeSena()
                        : 50.0;
                montoFinal = montoTotalOficial.multiply(BigDecimal.valueOf(porcentaje / 100.0)).setScale(2, RoundingMode.HALF_UP);
            } else {
                montoFinal = montoTotalOficial.setScale(2, RoundingMode.HALF_UP);
            }

            String pagadorFinal = (reserva.getCliente() != null && !reserva.getCliente().isBlank())
                    ? reserva.getCliente()
                    : (pagoDTO != null && pagoDTO.getNombreCliente() != null ? pagoDTO.getNombreCliente() : "Jugador DondeJuego");

            if (montoFinal.compareTo(BigDecimal.ZERO) <= 0) {
                log.error("Monto inválido para preferencia de reserva ID {}: {}", reservaId, montoFinal);
                response.put("error", "El monto calculado para la reserva es inválido.");
                return ResponseEntity.badRequest().body(response);
            }

            log.info("Monto oficial verificado para pago en Mercado Pago: ${} (Tipo: {})", montoFinal, reserva.getTipoCobro());
            String initPoint = mercadoPagoService.crearPreferencia(reservaId, pagadorFinal, montoFinal);

            if (initPoint != null && !initPoint.isEmpty()) {
                response.put("initPoint", initPoint);
                log.info("Preferencia de Mercado Pago creada exitosamente para reserva ID {}: {}", reservaId, initPoint);
                return ResponseEntity.ok(response);
            } else {
                log.error("Mercado Pago no devolvió un initPoint para la reserva ID: {}", reservaId);
                response.put("error", "No se recibió el punto de inicio de Mercado Pago.");
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
            }

        } catch (MPApiException e) {
            String errorMessage = e.getApiResponse() != null && e.getApiResponse().getContent() != null
                    ? "Error de la API de Mercado Pago: " + e.getApiResponse().getContent()
                    : "Error de la API de Mercado Pago: " + e.getMessage();
            log.error("ERROR API Mercado Pago al crear preferencia para reserva ID {}: {}", reservaId, errorMessage, e);
            response.put("error", errorMessage);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        } catch (MPException e) {
            log.error("Error general de Mercado Pago para reserva ID {}: {}", reservaId, e.getMessage(), e);
            response.put("error", "Error interno al crear preferencia de pago: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        } catch (Exception e) {
            log.error("Error inesperado al crear preferencia de Mercado Pago para reserva ID {}: {}", reservaId, e.getMessage(), e);
            response.put("error", "Error inesperado al crear preferencia de pago.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * Webhook / Notificación IPN de Mercado Pago con Idempotencia estricta.
     */
    @RequestMapping(value = {"/notificacion", "/webhook"}, method = {RequestMethod.POST, RequestMethod.GET})
    public ResponseEntity<String> recibirNotificacion(HttpServletRequest request) {
        log.info("Recibida notificación de pago Mercado Pago - Método: {}, Parámetros: {}",
                request.getMethod(), request.getParameterMap().keySet());

        try {
            String tipo = request.getParameter("type");
            if (tipo == null) {
                tipo = request.getParameter("topic");
            }

            if (!"payment".equalsIgnoreCase(tipo)) {
                log.info("Notificación de tipo no manejado: {}", tipo);
                return ResponseEntity.ok("Tipo no manejado: " + tipo);
            }

            String paymentId = request.getParameter("data.id");
            if (paymentId == null) {
                paymentId = request.getParameter("id");
            }

            if (paymentId == null || paymentId.isBlank()) {
                log.warn("Notificación de Mercado Pago sin ID de pago.");
                return ResponseEntity.badRequest().body("Notificación sin ID de pago.");
            }

            JsonNode pagoDetalhes = pagoService.obtenerPagoPorId(paymentId);
            String status = pagoDetalhes.has("status") ? pagoDetalhes.get("status").asText() : "";
            String externalReference = pagoDetalhes.has("external_reference") ? pagoDetalhes.get("external_reference").asText() : null;

            if (externalReference == null) {
                log.error("El pago {} de Mercado Pago no tiene 'external_reference'.", paymentId);
                return ResponseEntity.badRequest().body("Pago sin referencia externa.");
            }

            Reserva reserva = null;
            try {
                Long rId = Long.parseLong(externalReference);
                reserva = reservaRepository.findById(rId).orElse(null);
            } catch (NumberFormatException ignored) {}

            if (reserva == null) {
                reserva = reservaRepository.findByPreferenceId(externalReference);
            }

            if (reserva == null) {
                log.warn("Notificación de pago {} para reserva con external_reference {} no encontrada.", paymentId, externalReference);
                return ResponseEntity.badRequest().body("Reserva no encontrada.");
            }

            // ─── CHEQUEO DE IDEMPOTENCIA ESTRICTA ──────────────────────────────────────────
            // Si este paymentId ya fue procesado y la reserva está marcada como pagada, no reprocesar
            if (paymentId.equals(reserva.getMercadoPagoPaymentId()) && Boolean.TRUE.equals(reserva.getPagada())) {
                log.info("IDEMPOTENCIA: El pago {} ya fue procesado previamente para reserva #{}. Omitiendo duplicado.",
                        paymentId, reserva.getId());
                return ResponseEntity.ok("Pago ya procesado (idempotente).");
            }

            log.info("Actualizando estado de reserva #{} a: {}", reserva.getId(), status);
            switch (status.toLowerCase()) {
                case "approved":
                    reserva.setPagada(true);
                    reserva.setFechaPago(LocalDateTime.now());
                    reserva.setMetodoPago("MercadoPago");
                    reserva.setMercadoPagoPaymentId(paymentId);
                    reserva.setBloqueoTemporalHasta(null);

                    if (pagoDetalhes.has("transaction_amount")) {
                        BigDecimal montoMP = BigDecimal.valueOf(pagoDetalhes.get("transaction_amount").asDouble());
                        reserva.setMontoPagado(montoMP);
                        BigDecimal total = reserva.getMontoTotal() != null ? reserva.getMontoTotal() : reserva.getPrecio();
                        BigDecimal saldo = total.subtract(montoMP);
                        reserva.setSaldoPendiente(saldo.compareTo(BigDecimal.ZERO) > 0 ? saldo : BigDecimal.ZERO);
                    }

                    if (reserva.getSaldoPendiente() != null && reserva.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0) {
                        reserva.setEstado(EstadoReserva.SENIADA.name());
                    } else {
                        reserva.setEstado(EstadoReserva.PAGADA_TOTAL.name());
                    }

                    reservaRepository.save(reserva);

                    // Disparar PDF + Email de manera asíncrona mediante el pool administrado
                    final Reserva reservaAprobada = reserva;
                    CompletableFuture.runAsync(() -> {
                        try {
                            if (pdfGeneratorService != null && emailService != null) {
                                ByteArrayInputStream pdfStream = pdfGeneratorService.generarPDFReserva(reservaAprobada);
                                String emailDestino = reservaAprobada.getUserEmail() != null
                                        ? reservaAprobada.getUserEmail()
                                        : (reservaAprobada.getUsuario() != null ? reservaAprobada.getUsuario().getUsername() : null);
                                if (emailDestino != null) {
                                    emailService.enviarComprobanteConPDF(emailDestino, pdfStream, reservaAprobada);
                                    log.info("✔ Comprobante PDF enviado a {} para reserva #{}", emailDestino, reservaAprobada.getId());
                                }
                            }
                            if (emailService != null && reservaAprobada.getComplejo() != null && reservaAprobada.getComplejo().getPropietario() != null) {
                                String ownerEmail = reservaAprobada.getComplejo().getPropietario().getUsername();
                                if (ownerEmail != null && !ownerEmail.isBlank()) {
                                    emailService.sendNewReservationNotification(reservaAprobada, ownerEmail);
                                    log.info("✔ Aviso de reserva abonada enviado al complejo {}", ownerEmail);
                                }
                            }
                            if (whatsAppBotService != null) {
                                whatsAppBotService.notificarReservaConfirmada(reservaAprobada);
                            }
                        } catch (Exception ex) {
                            log.error("Error enviando comprobante PDF para reserva #{}: {}", reservaAprobada.getId(), ex.getMessage());
                        }
                    }, asyncEmailExecutor);

                    break;

                case "pending":
                case "in_process":
                    reserva.setPagada(false);
                    reserva.setEstado("pendiente_pago_mp");
                    reservaRepository.save(reserva);
                    break;

                case "rejected":
                case "cancelled":
                    reserva.setPagada(false);
                    reserva.setEstado("rechazada_pago_mp");
                    reserva.setBloqueoTemporalHasta(null);
                    reservaRepository.save(reserva);
                    break;

                default:
                    log.info("Estado de pago no manejado: {}", status);
            }

            return ResponseEntity.ok("Notificación procesada con éxito.");

        } catch (Exception e) {
            log.error("Error al procesar notificación de Mercado Pago: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error al procesar notificación.");
        }
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/cancelar-intento")
    public ResponseEntity<?> cancelarIntentoMercadoPago(
            @RequestBody Map<String, String> payload,
            Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Debés iniciar sesión."));
        }

        Long reservaId = null;
        if (payload != null) {
            if (payload.get("reservaId") != null && !payload.get("reservaId").isBlank()) {
                try {
                    reservaId = Long.parseLong(payload.get("reservaId").trim());
                } catch (NumberFormatException ignored) {}
            }
            if (reservaId == null && payload.get("externalReference") != null) {
                String ref = payload.get("externalReference").trim().replaceAll("[^0-9]", "");
                if (!ref.isEmpty()) {
                    try {
                        reservaId = Long.parseLong(ref);
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        if (reservaId == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Referencia de reserva inválida."));
        }

        Optional<Reserva> optReserva = reservaServicio.obtenerReserva(reservaId);
        if (optReserva.isEmpty()) {
            return ResponseEntity.ok(Map.of("status", "ignored"));
        }

        Reserva reserva = optReserva.get();
        boolean isOwnerUser = reserva.getUsuario() != null
                && reserva.getUsuario().getUsername() != null
                && reserva.getUsuario().getUsername().equalsIgnoreCase(authentication.getName());
        if (!isOwnerUser) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "No tenés permiso para modificar este intento de pago."));
        }

        if (!Boolean.TRUE.equals(reserva.getPagada()) && "pendiente_pago_mp".equalsIgnoreCase(reserva.getEstado())) {
            reserva.setEstado("rechazada_pago_mp");
            reserva.setBloqueoTemporalHasta(null);
            reservaRepository.save(reserva);
            log.info("Intento de pago MP #{} descartado por el usuario {} -> estado rechazada_pago_mp.", reserva.getId(), authentication.getName());
            return ResponseEntity.ok(Map.of("status", "released", "reservaId", reserva.getId()));
        }

        return ResponseEntity.ok(Map.of("status", "unchanged", "reservaId", reserva.getId()));
    }
}
