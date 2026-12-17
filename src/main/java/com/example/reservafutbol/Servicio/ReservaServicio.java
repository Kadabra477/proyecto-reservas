package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CreditoJugador;
import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.EstadoReserva;
import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Modelo.TurnoFijo;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import com.example.reservafutbol.Repositorio.TurnoFijoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import com.example.reservafutbol.payload.response.EstadisticasResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ReservaServicio {

    private static final Logger log = LoggerFactory.getLogger(ReservaServicio.class);

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    @Autowired
    private TurnoFijoRepositorio turnoFijoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private EmailService emailService;

    @Autowired
    private S3StorageService s3StorageService;

    @Autowired(required = false)
    private CreditoJugadorServicio creditoJugadorServicio;

    @Autowired(required = false)
    private ListaEsperaServicio listaEsperaServicio;

    @Autowired(required = false)
    private CuponDescuentoServicio cuponDescuentoServicio;

    @Autowired(required = false)
    private WhatsAppBotService whatsAppBotService;

    @Value("${admin.email}")
    private String adminEmail;

    private static final int DEFAULT_SLOT_DURATION_MINUTES = 60;
    private static final ZoneId ARGENTINA_ZONE_ID = ZoneId.of("America/Argentina/Buenos_Aires");

    @Transactional(readOnly = true)
    public List<Reserva> listarReservasPorComplejo(Long complejoId, String requesterUsername) {
        log.info("Buscando reservas para complejo ID: {} por usuario: {}", complejoId, requesterUsername);
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requester,
                "Acceso denegado: Este complejo no te pertenece.");
        return reservaRepositorio.findByComplejoId(complejoId);
    }

    @Transactional(readOnly = true)
    public List<Reserva> listarReservasPorComplejoYTipo(Long complejoId, String tipoCancha, String requesterUsername) {
        log.info("Buscando reservas de tipo '{}' en complejo ID: {} por usuario: {}", tipoCancha, complejoId, requesterUsername);
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        ComplejoAccessUtil.verificarPermisoGestion(complejo, requester,
                "Acceso denegado: Este complejo no te pertenece.");

        return reservaRepositorio.findByComplejoId(complejoId).stream()
                .filter(r -> r.getTipoCanchaReservada() != null && r.getTipoCanchaReservada().equals(tipoCancha))
                .collect(Collectors.toList());
    }

    @Transactional
    public synchronized Reserva crearReserva(Reserva reserva) {
        return crearReservaInternal(reserva, false, null, false);
    }

    @Transactional
    public synchronized Reserva crearReserva(Reserva reserva, CuponDescuento cuponValidado, boolean usarCredito) {
        return crearReservaInternal(reserva, false, cuponValidado, usarCredito);
    }

    @Transactional
    public synchronized Reserva crearReservaManual(Reserva reserva, String creadorUsername) {
        User creador = usuarioRepositorio.findByUsername(creadorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + creadorUsername));
        ComplejoAccessUtil.verificarPermisoGestion(reserva.getComplejo(), creador,
                "Acceso denegado: No tenés permisos para registrar reservas manuales en este complejo.");
        return crearReservaInternal(reserva, true, null, false);
    }

    private Reserva crearReservaInternal(Reserva reserva, boolean esManual, CuponDescuento cuponValidado, boolean usarCredito) {
        if (reserva.getUsuario() == null && (reserva.getUserEmail() == null || reserva.getUserEmail().isBlank())) {
            throw new IllegalArgumentException("La reserva debe estar asociada a un usuario (email).");
        }
        if (reserva.getFechaHora() == null) {
            throw new IllegalArgumentException("La fecha y hora son obligatorias.");
        }
        if (reserva.getPrecio() == null || reserva.getPrecio().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El precio de la reserva debe ser válido.");
        }
        if (reserva.getMetodoPago() == null || reserva.getMetodoPago().isBlank()) {
            throw new IllegalArgumentException("El método de pago es obligatorio.");
        }

        if (reserva.getComplejo() == null || reserva.getComplejo().getId() == null) {
            log.error("Error: Reserva recibida sin un complejo asignado. El controlador debe asignar el complejo antes de llamar a crearReserva.");
            throw new IllegalStateException("Error interno al procesar la reserva: complejo no asignado.");
        }
        if (reserva.getTipoCanchaReservada() == null || reserva.getTipoCanchaReservada().isBlank()) {
            log.error("Error: Reserva recibida sin tipo de cancha reservada.");
            throw new IllegalArgumentException("El tipo de cancha reservada es obligatorio.");
        }

        Complejo complejoAsignado = reserva.getComplejo();

        int duracion = reserva.getDuracionMinutos() != null ? reserva.getDuracionMinutos() :
                (complejoAsignado.getDuracionTurnoMinutos() != null ? complejoAsignado.getDuracionTurnoMinutos() : DEFAULT_SLOT_DURATION_MINUTES);
        reserva.setDuracionMinutos(duracion);

        LocalDateTime nowArgentina = ZonedDateTime.now(ARGENTINA_ZONE_ID).toLocalDateTime();
        LocalDateTime slotEndTime = reserva.getFechaHora().plusMinutes(duracion);

        if (slotEndTime.isBefore(nowArgentina)) {
            throw new IllegalArgumentException("No se pueden crear reservas para fechas u horas pasadas.");
        }

        List<Reserva> conflictosExistentes = reservaRepositorio.findConflictingReservationsForPool(
                complejoAsignado.getId(),
                reserva.getTipoCanchaReservada(),
                reserva.getFechaHora(),
                slotEndTime
        );

        LocalDate fecha = reserva.getFechaHora().toLocalDate();
        LocalTime hora = reserva.getFechaHora().toLocalTime();
        DayOfWeek diaSemana = fecha.getDayOfWeek();

        List<TurnoFijo> turnosFijosConflicto = Collections.emptyList();
        if (turnoFijoRepositorio != null) {
            turnosFijosConflicto = turnoFijoRepositorio.findActivosParaSlot(
                    complejoAsignado.getId(),
                    reserva.getTipoCanchaReservada(),
                    diaSemana,
                    hora,
                    duracion,
                    fecha
            );
        }

        Integer totalCanchasDeEsteTipo = complejoAsignado.getCanchaCounts().getOrDefault(reserva.getTipoCanchaReservada(), 0);
        int totalOcupadas = conflictosExistentes.size() + turnosFijosConflicto.size();

        if (totalOcupadas >= totalCanchasDeEsteTipo) {
            log.warn("Conflicto: Todas las {} canchas de tipo '{}' en complejo '{}' ya están reservadas para el slot {} (Reservas: {}, Turnos Fijos: {}).",
                    totalCanchasDeEsteTipo, reserva.getTipoCanchaReservada(), complejoAsignado.getNombre(), reserva.getFechaHora(),
                    conflictosExistentes.size(), turnosFijosConflicto.size());
            throw new IllegalArgumentException("No hay canchas disponibles para el tipo y horario seleccionado en este complejo (turnos regulares y fijos completos).");
        }

        Set<String> nombresCanchasOcupadasEnSlot = conflictosExistentes.stream()
                .map(Reserva::getNombreCanchaAsignada)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        turnosFijosConflicto.stream()
                .map(TurnoFijo::getNombreCanchaAsignada)
                .filter(Objects::nonNull)
                .forEach(nombresCanchasOcupadasEnSlot::add);

        String nombreCanchaAsignada = null;
        for (int i = 1; i <= totalCanchasDeEsteTipo; i++) {
            String posibleNombre = reserva.getTipoCanchaReservada() + " - Instancia " + i;
            if (!nombresCanchasOcupadasEnSlot.contains(posibleNombre)) {
                nombreCanchaAsignada = posibleNombre;
                break;
            }
        }

        if (nombreCanchaAsignada == null) {
            log.error("Error lógico: Se intentó crear una reserva pero no se pudo asignar una instancia de cancha.");
            throw new IllegalStateException("No se pudo asignar una cancha disponible. Intenta nuevamente.");
        }
        reserva.setNombreCanchaAsignada(nombreCanchaAsignada);

        // Configuración de estado inicial y bloqueo temporal según origen (manual en mostrador vs online)
        if (!esManual) {
            if (cuponValidado != null && cuponDescuentoServicio != null) {
                cuponDescuentoServicio.registrarUso(cuponValidado);
            }

            BigDecimal total = reserva.getMontoTotal() != null ? reserva.getMontoTotal() : reserva.getPrecio();
            BigDecimal consumidoCredito = BigDecimal.ZERO;
            BigDecimal objetivoCobroOnline = total;
            if ("SENA".equalsIgnoreCase(reserva.getTipoCobro()) && Boolean.TRUE.equals(complejoAsignado.getPermiteSena())) {
                double pct = complejoAsignado.getPorcentajeSena() != null ? complejoAsignado.getPorcentajeSena() : 50.0;
                objetivoCobroOnline = total.multiply(BigDecimal.valueOf(pct / 100.0)).setScale(0, java.math.RoundingMode.HALF_UP);
            }

            if (usarCredito && creditoJugadorServicio != null && reserva.getUsuario() != null && objetivoCobroOnline.compareTo(BigDecimal.ZERO) > 0) {
                consumidoCredito = creditoJugadorServicio.consumirCredito(
                        reserva.getUsuario().getId(), complejoAsignado.getId(), objetivoCobroOnline);
            }
            reserva.setCreditoAplicado(consumidoCredito);

            if (consumidoCredito.compareTo(BigDecimal.ZERO) > 0) {
                reserva.setMontoPagado(consumidoCredito);
                BigDecimal saldo = total.subtract(consumidoCredito).max(BigDecimal.ZERO);
                reserva.setSaldoPendiente(saldo);
                if (saldo.compareTo(BigDecimal.ZERO) == 0) {
                    reserva.setPagada(true);
                    reserva.setFechaPago(LocalDateTime.now());
                    reserva.setEstado("pagada_total");
                    reserva.setBloqueoTemporalHasta(null);
                } else if (consumidoCredito.compareTo(objetivoCobroOnline) >= 0) {
                    reserva.setPagada(true);
                    reserva.setFechaPago(LocalDateTime.now());
                    reserva.setEstado("seniada");
                    reserva.setBloqueoTemporalHasta(null);
                } else {
                    reserva.setPagada(false);
                    reserva.setFechaPago(null);
                    reserva.setEstado("MERCADOPAGO".equalsIgnoreCase(reserva.getMetodoPago()) ? "pendiente_pago_mp" : "pendiente_pago_efectivo");
                }
            } else {
                String metodo = reserva.getMetodoPago() != null ? reserva.getMetodoPago().toUpperCase() : "EFECTIVO";
                if ("MERCADOPAGO".equalsIgnoreCase(metodo) || "MP".equalsIgnoreCase(metodo)) {
                    reserva.setEstado("pendiente_pago_mp");
                    reserva.setBloqueoTemporalHasta(LocalDateTime.now().plusMinutes(10));
                } else if ("TRANSFERENCIA".equalsIgnoreCase(metodo)) {
                    if (reserva.getEstado() == null || reserva.getEstado().isBlank() || "pendiente".equalsIgnoreCase(reserva.getEstado())) {
                        reserva.setEstado("pendiente_verificacion_transferencia");
                    }
                    reserva.setBloqueoTemporalHasta(null);
                } else {
                    if (reserva.getEstado() == null || reserva.getEstado().isBlank() || "pendiente".equalsIgnoreCase(reserva.getEstado())) {
                        reserva.setEstado("pendiente_pago_efectivo");
                    }
                    reserva.setBloqueoTemporalHasta(null);
                }
                reserva.setPagada(false);
                reserva.setFechaPago(null);
                reserva.setMercadoPagoPaymentId(null);
            }
        } else {
            BigDecimal total = reserva.getMontoTotal() != null ? reserva.getMontoTotal() : reserva.getPrecio();
            BigDecimal pagado = reserva.getMontoPagado() != null ? reserva.getMontoPagado() : BigDecimal.ZERO;
            reserva.setMontoTotal(total);
            reserva.setSaldoPendiente(total.subtract(pagado).max(BigDecimal.ZERO));
            reserva.setBloqueoTemporalHasta(null);
            if (pagado.compareTo(total) >= 0 && total.compareTo(BigDecimal.ZERO) > 0) {
                reserva.setPagada(true);
                reserva.setTipoCobro("TOTAL");
                reserva.setEstado("pagada_total");
                reserva.setFechaPago(LocalDateTime.now());
            } else if (pagado.compareTo(BigDecimal.ZERO) > 0) {
                reserva.setPagada(true);
                reserva.setTipoCobro("SENA");
                reserva.setEstado("seniada");
                reserva.setFechaPago(LocalDateTime.now());
            } else {
                reserva.setPagada(false);
                if (reserva.getTipoCobro() == null || reserva.getTipoCobro().isBlank()) {
                    reserva.setTipoCobro("PENDIENTE");
                }
                if (reserva.getEstado() == null || reserva.getEstado().isBlank()) {
                    reserva.setEstado("confirmada");
                }
            }
        }

        Reserva reservaGuardada = reservaRepositorio.save(reserva);
        log.info("Reserva creada con ID: {} para complejo '{}' (tipo: '{}'), asignada a: '{}'",
                reservaGuardada.getId(), complejoAsignado.getNombre(), reserva.getTipoCanchaReservada(), nombreCanchaAsignada);

        boolean esMpPendiente = "pendiente_pago_mp".equalsIgnoreCase(reservaGuardada.getEstado());
        if (!esMpPendiente) {
            if (adminEmail != null && !adminEmail.isBlank()
                    && !adminEmail.endsWith("@dondejuego.com") && !adminEmail.endsWith("@dondejuego.ar") && !adminEmail.endsWith("@dondejuego.tech")) {
                try {
                    emailService.sendNewReservationNotification(reservaGuardada, adminEmail);
                    log.info("Notificación de nueva reserva enviada al administrador general ({}).", adminEmail);
                } catch (Exception e) {
                    log.error("Error al enviar notificación de nueva reserva al administrador general: {}", e.getMessage(), e);
                }
            }

            if (reserva.getComplejo() != null && reserva.getComplejo().getPropietario() != null) {
                try {
                    String ownerEmail = reserva.getComplejo().getPropietario().getUsername();
                    emailService.sendNewReservationNotification(reservaGuardada, ownerEmail);
                    log.info("Notificación de nueva reserva enviada al dueño del complejo {}.", ownerEmail);
                } catch (Exception e) {
                    log.error("Error al enviar notificación de nueva reserva al dueño del complejo: {}", e.getMessage(), e);
                }
            }

            if (whatsAppBotService != null) {
                whatsAppBotService.notificarReservaConfirmada(reservaGuardada);
            }
        }

        return reservaGuardada;
    }

    @Transactional(readOnly = true)
    public Optional<Reserva> obtenerReserva(Long id) {
        log.info("Buscando reserva con ID: {}", id);
        return reservaRepositorio.findById(id);
    }

    @Transactional
    public Reserva confirmarReserva(Long id, String confirmadorUsername) {
        log.info("Intentando confirmar reserva con ID: {} por usuario: {}", id, confirmadorUsername);
        Reserva r = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User confirmador = usuarioRepositorio.findByUsername(confirmadorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + confirmadorUsername));

        ComplejoAccessUtil.verificarPermisoGestion(r.getComplejo(), confirmador,
                "Acceso denegado: No tienes permisos para confirmar esta reserva.");

        if (Boolean.TRUE.equals(r.getPagada()) || "cancelada".equalsIgnoreCase(r.getEstado())) {
            throw new IllegalStateException("La reserva ya está pagada o cancelada. No se puede confirmar.");
        }

        r.setEstado("confirmada");

        Reserva reservaConfirmada = reservaRepositorio.save(r);
        log.info("Reserva con ID: {} confirmada exitosamente. Nuevo estado: {}", id, reservaConfirmada.getEstado());
        return reservaConfirmada;
    }

    @Transactional
    public void eliminarReserva(Long id, String eliminadorUsername) {
        log.info("Intentando eliminar reserva con ID: {} por usuario: {}", id, eliminadorUsername);
        Reserva r = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User eliminador = usuarioRepositorio.findByUsername(eliminadorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + eliminadorUsername));

        ComplejoAccessUtil.verificarPermisoGestion(r.getComplejo(), eliminador,
                "Acceso denegado: No tienes permisos para eliminar esta reserva.");

        reservaRepositorio.deleteById(id);
        log.info("Reserva con ID: {} eliminada exitosamente.", id);
    }

    @Transactional(readOnly = true)
    public List<Reserva> listarTodas(String requesterUsername) {
        log.info("Listando todas las reservas para: {}", requesterUsername);
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        if (requester.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN))) {
            log.info("Usuario {} es ADMIN, listando todas las reservas del sistema.", requesterUsername);
            return reservaRepositorio.findAll();
        } else if (requester.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_COMPLEX_OWNER))) {
            log.info("Listando reservas para complejos de propietario {}.", requesterUsername);
            List<Complejo> complejosDelPropietario = complejoRepositorio.findByPropietario(requester);

            if (complejosDelPropietario.isEmpty()) {
                log.warn("El propietario {} no tiene complejos asignados, devolviendo lista de reservas vacía.", requesterUsername);
                return Collections.emptyList();
            }

            List<Long> idsComplejos = complejosDelPropietario.stream()
                    .map(Complejo::getId)
                    .collect(Collectors.toList());

            return reservaRepositorio.findByComplejoIdIn(idsComplejos);
        } else if (requester.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_CLUB_STAFF))) {
            Long complejoAsignadoId = requester.getComplejoAsignadoId();
            if (complejoAsignadoId != null) {
                return reservaRepositorio.findByComplejoId(complejoAsignadoId);
            }
            return Collections.emptyList();
        } else {
            log.warn("Usuario {} no tiene rol de ADMIN, COMPLEX_OWNER o CLUB_STAFF.", requesterUsername);
            return Collections.emptyList();
        }
    }

    @Transactional(readOnly = true)
    public List<Reserva> obtenerReservasPorUsername(String username) {
        log.debug("Buscando usuario con username/email: {}", username);
        User usuario = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> {
                    log.warn("Usuario no encontrado para obtener reservas: {}", username);
                    return new UsernameNotFoundException("Usuario no encontrado: " + username);
                });
        log.info("Buscando reservas (con usuario y complejo) para Usuario ID: {}", usuario.getId());
        return reservaRepositorio.findByUsuario(usuario);
    }

    @Transactional
    public Reserva marcarComoPagada(Long id, String metodoPago, String mercadoPagoPaymentId, String pagadorUsername) {
        log.info("Intentando marcar como pagada reserva con ID: {} por usuario: {}", id, pagadorUsername);
        Reserva reserva = reservaRepositorio.findById(id).orElseThrow(() -> new RuntimeException("Reserva no encontrada"));

        User pagador = usuarioRepositorio.findByUsername(pagadorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + pagadorUsername));

        ComplejoAccessUtil.verificarPermisoGestion(reserva.getComplejo(), pagador,
                "Acceso denegado: No tienes permisos para marcar esta reserva como pagada.");

        if (Boolean.TRUE.equals(reserva.getPagada()) || "pagada".equalsIgnoreCase(reserva.getEstado())) {
            throw new IllegalStateException("La reserva ya ha sido marcada como pagada.");
        }

        reserva.setPagada(true);
        reserva.setMetodoPago(metodoPago);
        reserva.setFechaPago(LocalDateTime.now());
        reserva.setMercadoPagoPaymentId(mercadoPagoPaymentId);
        reserva.setEstado("pagada");

        Reserva updatedReserva = reservaRepositorio.save(reserva);
        log.info("Reserva con ID {} marcada como pagada. Nuevo estado: {}", updatedReserva.getId(), updatedReserva.getEstado());
        return updatedReserva;
    }

    @Transactional(readOnly = true)
    public int countAvailableCanchasForSlot(Long complejoId, String tipoCancha, LocalDate fecha, LocalTime hora) {
        log.info("Contando canchas de tipo '{}' disponibles en complejo ID: {} para {} a las {}", tipoCancha, complejoId, fecha, hora);

        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));

        Integer totalCanchasDeEsteTipo = complejo.getCanchaCounts().getOrDefault(tipoCancha, 0);
        if (totalCanchasDeEsteTipo <= 0) {
            log.debug("Complejo '{}' no tiene canchas de tipo '{}' configuradas o la cantidad es 0.", complejo.getNombre(), tipoCancha);
            return 0;
        }

        int duracion = complejo.getDuracionTurnoMinutos() != null ? complejo.getDuracionTurnoMinutos() : DEFAULT_SLOT_DURATION_MINUTES;
        LocalDateTime slotStartTime = LocalDateTime.of(fecha, hora);
        LocalDateTime slotEndTime = slotStartTime.plusMinutes(duracion);

        LocalDateTime nowArgentina = ZonedDateTime.now(ARGENTINA_ZONE_ID).toLocalDateTime();
        if (slotEndTime.isBefore(nowArgentina)) {
            log.debug("Slot {}-{} para tipo {} en complejo {} está en el pasado (ya terminó en GMT-3), marcando como 0 disponibles.", slotStartTime.toLocalTime(), slotEndTime.toLocalTime(), tipoCancha, complejoId);
            return 0;
        }

        List<Reserva> conflictos = reservaRepositorio.findConflictingReservationsForPool(
                complejoId,
                tipoCancha,
                slotStartTime,
                slotEndTime
        );

        int turnosFijosCount = 0;
        if (turnoFijoRepositorio != null) {
            turnosFijosCount = turnoFijoRepositorio.findActivosParaSlot(
                    complejoId,
                    tipoCancha,
                    fecha.getDayOfWeek(),
                    hora,
                    duracion,
                    fecha
            ).size();
        }

        int bookedCount = conflictos.size() + turnosFijosCount;
        int availableCount = totalCanchasDeEsteTipo - bookedCount;

        return Math.max(0, availableCount);
    }

    @Transactional(readOnly = true)
    public int countOcupadasEnSlot(Long complejoId, String tipoCancha, LocalDateTime slotStart, LocalDateTime slotEnd) {
        return reservaRepositorio.findConflictingReservationsForPool(complejoId, tipoCancha, slotStart, slotEnd).size();
    }

    @Transactional(readOnly = true)
    public List<Reserva> findConflictingReservationsForPool(Long complejoId, String tipoCancha, LocalDateTime slotStart, LocalDateTime slotEnd) {
        return reservaRepositorio.findConflictingReservationsForPool(complejoId, tipoCancha, slotStart, slotEnd);
    }

    @Transactional(readOnly = true)
    public Optional<String> generateAssignedCanchaName(Long complejoId, String tipoCancha, LocalDate fecha, LocalTime hora) {
        log.info("Generando nombre de cancha asignada para complejo ID: {} tipo: {} en slot: {}", complejoId, tipoCancha, fecha + " " + hora);

        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));

        Integer totalCanchasDeEsteTipo = complejo.getCanchaCounts().getOrDefault(tipoCancha, 0);
        if (totalCanchasDeEsteTipo <= 0) {
            return Optional.empty();
        }

        int duracion = complejo.getDuracionTurnoMinutos() != null ? complejo.getDuracionTurnoMinutos() : DEFAULT_SLOT_DURATION_MINUTES;
        LocalDateTime slotStartTime = LocalDateTime.of(fecha, hora);
        LocalDateTime slotEndTime = slotStartTime.plusMinutes(duracion);

        List<Reserva> conflictos = reservaRepositorio.findConflictingReservationsForPool(
                complejoId,
                tipoCancha,
                slotStartTime,
                slotEndTime
        );

        Set<String> nombresCanchasOcupadasEnSlot = conflictos.stream()
                .map(Reserva::getNombreCanchaAsignada)
                .collect(Collectors.toSet());

        for (int i = 1; i <= totalCanchasDeEsteTipo; i++) {
            String posibleNombre = tipoCancha + " - Instancia " + i;
            if (!nombresCanchasOcupadasEnSlot.contains(posibleNombre)) {
                log.debug("Nombre de instancia asignado: {}", posibleNombre);
                return Optional.of(posibleNombre);
            }
        }
        log.debug("Todas las canchas de tipo '{}' en complejo '{}' están ocupadas para el slot {}.", tipoCancha, complejo.getNombre(), fecha + " " + hora);
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public EstadisticasResponse calcularEstadisticas(String requesterUsername) {
        log.info("Calculando estadísticas para: {}", requesterUsername);
        User requester = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));

        List<Reserva> reservasParaEstadisticas;

        if (requester.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN))) {
            log.info("Generando estadísticas globales (ADMIN).");
            reservasParaEstadisticas = reservaRepositorio.findAll();
        } else if (requester.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_COMPLEX_OWNER))) {
            log.info("Generando estadísticas para complejos de propietario {}.", requesterUsername);
            List<Complejo> complejosDelPropietario = complejoRepositorio.findByPropietario(requester);

            if (complejosDelPropietario.isEmpty()) {
                log.warn("Propietario {} no tiene complejos, no hay estadísticas para mostrar.", requesterUsername);
                return new EstadisticasResponse(
                        BigDecimal.ZERO, 0L, 0L, 0L, new HashMap<>(), new HashMap<>()
                );
            }
            List<Long> idsComplejos = complejosDelPropietario.stream()
                    .map(Complejo::getId)
                    .collect(Collectors.toList());
            reservasParaEstadisticas = reservaRepositorio.findByComplejoIdIn(idsComplejos);
        } else {
            log.warn("Usuario {} no tiene rol de ADMIN o COMPLEX_OWNER para ver estadísticas.", requesterUsername);
            return new EstadisticasResponse(
                    BigDecimal.ZERO, 0L, 0L, 0L, new HashMap<>(), new HashMap<>()
            );
        }

        List<String> estadosCobrados = List.of("pagada", "pagada_total", "seniada", "confirmada");
        List<String> estadosConfirmados = List.of("pagada", "pagada_total", "seniada", "confirmada", "pendiente_pago_efectivo");
        List<String> estadosPendientes = List.of("pendiente", "pendiente_pago", "pendiente_pago_mp", "bloqueo_temporal");
        List<String> estadosCancelados = List.of("cancelada", "rechazada_pago_mp", "expirada");

        BigDecimal ingresosTotalesConfirmados = reservasParaEstadisticas.stream()
                .filter(reserva -> reserva.getEstado() != null && estadosCobrados.stream().anyMatch(e -> e.equalsIgnoreCase(reserva.getEstado())))
                .map(reserva -> {
                    if (reserva.getMontoPagado() != null && reserva.getMontoPagado().compareTo(BigDecimal.ZERO) > 0) {
                        return reserva.getMontoPagado();
                    }
                    if (reserva.getMontoTotal() != null && reserva.getMontoTotal().compareTo(BigDecimal.ZERO) > 0) {
                        return reserva.getMontoTotal();
                    }
                    return reserva.getPrecio() != null ? reserva.getPrecio() : BigDecimal.ZERO;
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Long totalReservasConfirmadas = reservasParaEstadisticas.stream()
                .filter(reserva -> reserva.getEstado() != null && estadosConfirmados.stream().anyMatch(e -> e.equalsIgnoreCase(reserva.getEstado())))
                .count();

        Long totalReservasPendientes = reservasParaEstadisticas.stream()
                .filter(reserva -> reserva.getEstado() != null && estadosPendientes.stream().anyMatch(e -> e.equalsIgnoreCase(reserva.getEstado())))
                .count();

        Long totalReservasCanceladas = reservasParaEstadisticas.stream()
                .filter(reserva -> reserva.getEstado() != null && estadosCancelados.stream().anyMatch(e -> e.equalsIgnoreCase(reserva.getEstado())))
                .count();

        Map<String, Long> reservasPorTipoCancha = reservasParaEstadisticas.stream()
                .filter(reserva -> reserva.getTipoCanchaReservada() != null && !reserva.getTipoCanchaReservada().isBlank())
                .collect(Collectors.groupingBy(Reserva::getTipoCanchaReservada, Collectors.counting()));

        Map<String, Long> horariosPico = reservasParaEstadisticas.stream()
                .filter(reserva -> reserva.getFechaHora() != null)
                .map(reserva -> reserva.getFechaHora().toLocalTime().truncatedTo(ChronoUnit.HOURS))
                .collect(Collectors.groupingBy(LocalTime::toString, Collectors.counting()));

        return new EstadisticasResponse(
                ingresosTotalesConfirmados,
                totalReservasConfirmadas,
                totalReservasPendientes,
                totalReservasCanceladas,
                reservasPorTipoCancha,
                horariosPico
        );
    }

    @Transactional(readOnly = true)
    public List<Reserva> listarReservasDelPropietario(String username) {
        log.info("Buscando complejos y reservas para propietario: {}", username);
        User propietario = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Propietario no encontrado: " + username));

        List<Complejo> complejosDelPropietario = complejoRepositorio.findByPropietario(propietario);

        if (complejosDelPropietario.isEmpty()) {
            boolean isAdmin = propietario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
            if (isAdmin) {
                return reservaRepositorio.findAll();
            }
            boolean isStaff = propietario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_CLUB_STAFF));
            if (isStaff && propietario.getComplejoAsignadoId() != null) {
                return reservaRepositorio.findByComplejoId(propietario.getComplejoAsignadoId());
            }
            log.warn("El propietario/operario {} no tiene complejos asignados.", username);
            return Collections.emptyList();
        }

        List<Long> idsComplejos = complejosDelPropietario.stream()
                .map(Complejo::getId)
                .collect(Collectors.toList());

        return reservaRepositorio.findByComplejoIdIn(idsComplejos);
    }

    @Transactional
    public Reserva cancelarReserva(Long id, String canceladorUsername) {
        log.info("Intentando cancelar reserva con ID: {} por usuario: {}", id, canceladorUsername);
        Reserva reserva = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User cancelador = usuarioRepositorio.findByUsername(canceladorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + canceladorUsername));

        boolean tienePermiso = ComplejoAccessUtil.tienePermisoGestion(reserva.getComplejo(), cancelador);
        if (!tienePermiso) {
            tienePermiso = reserva.getUsuario() != null && reserva.getUsuario().getId().equals(cancelador.getId());
        }

        if (!tienePermiso) {
            throw new SecurityException("Acceso denegado: No tienes permisos para cancelar esta reserva.");
        }

        if ("cancelada".equalsIgnoreCase(reserva.getEstado())) {
            throw new IllegalStateException("La reserva ya ha sido cancelada.");
        }

        LocalDateTime now = ZonedDateTime.now(ARGENTINA_ZONE_ID).toLocalDateTime();
        if (now.isAfter(reserva.getFechaHora())) {
            throw new IllegalStateException("No se puede cancelar una reserva que ya ha comenzado o pasado.");
        }

        if (reserva.getMontoPagado() != null
                && reserva.getMontoPagado().compareTo(BigDecimal.ZERO) > 0
                && reserva.getUsuario() != null && creditoJugadorServicio != null) {
            long horasFaltantes = java.time.Duration.between(now, reserva.getFechaHora()).toHours();
            if (horasFaltantes >= 4 || ComplejoAccessUtil.tienePermisoGestion(reserva.getComplejo(), cancelador)) {
                creditoJugadorServicio.otorgarCredito(
                        reserva.getUsuario(),
                        reserva.getComplejo(),
                        reserva.getMontoPagado(),
                        "Saldo a favor por cancelación · Reserva #" + reserva.getId(),
                        reserva.getId()
                );
            }
        }

        reserva.setEstado("cancelada");
        Reserva reservaCancelada = reservaRepositorio.save(reserva);

        if (listaEsperaServicio != null) {
            try {
                listaEsperaServicio.notificarSiSeLibera(reservaCancelada);
            } catch (Exception e) {
                log.warn("No se pudo notificar lista de espera al cancelar reserva {}: {}", id, e.getMessage());
            }
        }

        log.info("Reserva con ID {} cancelada exitosamente por {}.", id, canceladorUsername);

        return reservaCancelada;
    }

    @Transactional
    public Reserva subirComprobanteTransferencia(Long id, MultipartFile archivo, String username) throws Exception {
        log.info("Subiendo comprobante de transferencia para reserva ID: {} por usuario: {}", id, username);
        Reserva reserva = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User user = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));

        boolean tienePermiso = ComplejoAccessUtil.tienePermisoGestion(reserva.getComplejo(), user);
        if (!tienePermiso && reserva.getUsuario() != null) {
            tienePermiso = reserva.getUsuario().getId().equals(user.getId());
        }
        if (!tienePermiso) {
            throw new SecurityException("Acceso denegado: No tienes permisos para subir comprobante a esta reserva.");
        }

        if (archivo == null || archivo.isEmpty()) {
            throw new IllegalArgumentException("El archivo del comprobante no puede estar vacío.");
        }

        String comprobanteUrl = s3StorageService.uploadFile(archivo, "comprobantes/");
        reserva.setComprobanteTransferenciaUrl(comprobanteUrl);
        reserva.setEstado(EstadoReserva.PENDIENTE_VERIFICACION_TRANSFERENCIA.name());
        // Extender el bloqueo temporal por 24 horas mientras el admin lo valida
        reserva.setBloqueoTemporalHasta(LocalDateTime.now().plusHours(24));

        return reservaRepositorio.save(reserva);
    }

    @Transactional
    public Reserva aprobarTransferencia(Long id, String approverUsername) {
        log.info("Aprobando transferencia para reserva ID: {} por usuario: {}", id, approverUsername);
        Reserva reserva = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User approver = usuarioRepositorio.findByUsername(approverUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + approverUsername));

        ComplejoAccessUtil.verificarPermisoGestion(reserva.getComplejo(), approver,
                "Acceso denegado: No tienes permisos para aprobar esta transferencia.");

        reserva.setPagada(true);
        reserva.setFechaPago(LocalDateTime.now());
        reserva.setBloqueoTemporalHasta(null);

        if (reserva.getSaldoPendiente() != null && reserva.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0) {
            reserva.setEstado(EstadoReserva.SENIADA.name());
        } else {
            reserva.setEstado(EstadoReserva.PAGADA_TOTAL.name());
        }

        String nota = "Transferencia aprobada por " + approverUsername + " el " + LocalDateTime.now();
        reserva.setNotasAdmin(reserva.getNotasAdmin() == null ? nota : reserva.getNotasAdmin() + " | " + nota);

        Reserva guardada = reservaRepositorio.save(reserva);
        if (whatsAppBotService != null) {
            whatsAppBotService.notificarReservaConfirmada(guardada);
        }
        return guardada;
    }

    @Transactional
    public Reserva rechazarTransferencia(Long id, String reason, String rejectorUsername) {
        log.info("Rechazando transferencia para reserva ID: {} por usuario: {}", id, rejectorUsername);
        Reserva reserva = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User rejector = usuarioRepositorio.findByUsername(rejectorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + rejectorUsername));

        ComplejoAccessUtil.verificarPermisoGestion(reserva.getComplejo(), rejector,
                "Acceso denegado: No tienes permisos para rechazar esta transferencia.");

        reserva.setPagada(false);
        // Conciliación: el monto vuelve automáticamente a figurar como deuda en saldoPendiente
        BigDecimal total = reserva.getMontoTotal() != null ? reserva.getMontoTotal() : reserva.getPrecio();
        reserva.setMontoPagado(BigDecimal.ZERO);
        reserva.setSaldoPendiente(total);
        reserva.setEstado(EstadoReserva.PENDIENTE.name());
        reserva.setComprobanteTransferenciaUrl(null);
        reserva.setBloqueoTemporalHasta(null);

        String motivo = (reason != null && !reason.isBlank()) ? reason : "Comprobante rechazado por administración";
        String nota = "Transferencia rechazada por " + rejectorUsername + " (" + motivo + ") el " + LocalDateTime.now();
        reserva.setNotasAdmin(reserva.getNotasAdmin() == null ? nota : reserva.getNotasAdmin() + " | " + nota);

        return reservaRepositorio.save(reserva);
    }

    @Transactional
    public Reserva registrarCobroCaja(Long id, BigDecimal montoCobrado, String cobradorUsername) {
        return registrarCobroCaja(id, montoCobrado, cobradorUsername, "EFECTIVO", null);
    }

    @Transactional
    public Reserva registrarCobroCaja(Long id, BigDecimal montoCobrado, String cobradorUsername, String metodoPago, String detalle) {
        log.info("Registrando cobro en caja de {} ({}) para reserva ID: {} por usuario: {}", montoCobrado, metodoPago, id, cobradorUsername);
        Reserva reserva = reservaRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada con ID: " + id));

        User cobrador = usuarioRepositorio.findByUsername(cobradorUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + cobradorUsername));

        ComplejoAccessUtil.verificarPermisoGestion(reserva.getComplejo(), cobrador,
                "Acceso denegado: No tienes permisos para registrar cobro en caja.");

        BigDecimal pagadoActual = reserva.getMontoPagado() != null ? reserva.getMontoPagado() : BigDecimal.ZERO;
        BigDecimal nuevoPagado = pagadoActual.add(montoCobrado);
        reserva.setMontoPagado(nuevoPagado);

        BigDecimal total = reserva.getMontoTotal() != null ? reserva.getMontoTotal() : reserva.getPrecio();
        BigDecimal nuevoSaldo = total.subtract(nuevoPagado);
        if (nuevoSaldo.compareTo(BigDecimal.ZERO) <= 0) {
            reserva.setSaldoPendiente(BigDecimal.ZERO);
            reserva.setPagada(true);
            reserva.setFechaPago(LocalDateTime.now());
            reserva.setEstado(EstadoReserva.PAGADA_TOTAL.name());
        } else {
            reserva.setSaldoPendiente(nuevoSaldo);
            reserva.setPagada(true);
            reserva.setFechaPago(LocalDateTime.now());
            reserva.setEstado(EstadoReserva.SENIADA.name());
        }

        reserva.setBloqueoTemporalHasta(null);
        String infoExtra = (detalle != null && !detalle.isBlank()) ? " [" + detalle + "]" : "";
        String metodo = (metodoPago != null && !metodoPago.isBlank()) ? " (" + metodoPago + ")" : "";
        String nota = "Cobro de $" + montoCobrado + metodo + infoExtra + " registrado por " + cobradorUsername + " el " + LocalDateTime.now();
        reserva.setNotasAdmin(reserva.getNotasAdmin() == null ? nota : reserva.getNotasAdmin() + " | " + nota);

        return reservaRepositorio.save(reserva);
    }

    @Transactional
    public Map<String, Object> suspenderReservasPorLluvia(Long complejoId, LocalDate fecha, String tipoCancha, String motivo, String username) {
        log.info("Iniciando suspensión masiva por lluvia para complejo ID: {}, fecha: {}, tipoCancha: {}, por: {}", complejoId, fecha, tipoCancha, username);

        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));

        User operario = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));

        ComplejoAccessUtil.verificarPermisoGestion(complejo, operario,
                "Acceso denegado: No tienes permisos para suspender turnos en este complejo.");

        LocalDate targetFecha = (fecha != null) ? fecha : LocalDate.now();
        String motivoFinal = (motivo != null && !motivo.isBlank())
                ? motivo
                : "Suspensión preventiva por lluvia y mal tiempo";

        List<Reserva> reservasComplejo = reservaRepositorio.findByComplejoId(complejoId);
        List<Reserva> reservasParaSuspender = reservasComplejo.stream()
                .filter(r -> r.getFechaHora() != null && r.getFechaHora().toLocalDate().isEqual(targetFecha))
                .filter(r -> !"cancelada".equalsIgnoreCase(r.getEstado()))
                .filter(r -> tipoCancha == null || tipoCancha.isBlank() || tipoCancha.equalsIgnoreCase(r.getTipoCanchaReservada()))
                .collect(Collectors.toList());

        List<Map<String, Object>> detalles = new ArrayList<>();

        for (Reserva r : reservasParaSuspender) {
            r.setEstado("cancelada");
            String nota = "Cancelado por lluvia/clima el " + LocalDateTime.now() + " por " + username;
            r.setNotasAdmin(r.getNotasAdmin() == null ? nota : r.getNotasAdmin() + " | " + nota);
            Reserva guardada = reservaRepositorio.save(r);

            // Enviar notificación por email
            String emailDestino = r.getUserEmail();
            if (emailDestino == null || emailDestino.isBlank()) {
                if (r.getUsuario() != null) emailDestino = r.getUsuario().getUsername();
            }
            if (emailDestino != null && !emailDestino.isBlank() && emailService != null) {
                try {
                    emailService.sendReservationCancelledNotification(emailDestino, guardada, motivoFinal);
                } catch (Exception e) {
                    log.warn("No se pudo enviar email de suspensión a {}: {}", emailDestino, e.getMessage());
                }
            }

            if (whatsAppBotService != null) {
                whatsAppBotService.notificarSuspensionLluvia(guardada, motivoFinal);
            }

            // Generar enlace WhatsApp
            String whatsAppLink = "";
            String rawPhone = (r.getTelefono() != null) ? r.getTelefono().replaceAll("[^0-9]", "") : "";
            if (!rawPhone.isBlank()) {
                String formattedPhone = rawPhone;
                if (rawPhone.length() == 10 && !rawPhone.startsWith("54")) {
                    formattedPhone = "549" + rawPhone;
                } else if (rawPhone.length() == 11 && rawPhone.startsWith("15")) {
                    formattedPhone = "549" + rawPhone.substring(2);
                } else if (!rawPhone.startsWith("54")) {
                    formattedPhone = "54" + rawPhone;
                }

                String clienteNombre = (r.getCliente() != null && !r.getCliente().isBlank()) ? r.getCliente() : "Jugador";
                String horaStr = (r.getFechaHora() != null) ? r.getFechaHora().toLocalTime().toString() : "";
                String canchaStr = (r.getTipoCanchaReservada() != null) ? r.getTipoCanchaReservada() : "Cancha";

                String textoMensaje = String.format(
                        "¡Hola %s! Te escribimos de *%s*. Lamentamos informarte que debido al mal tiempo/lluvia tuvimos que suspender las actividades de hoy (%s). Tu turno en %s a las %shs (Reserva #%d) fue suspendido. Comunicate con nosotros para coordinar la reprogramación o saldo a favor. ¡Muchas gracias!",
                        clienteNombre, complejo.getNombre(), targetFecha.toString(), canchaStr, horaStr, r.getId()
                );

                try {
                    whatsAppLink = "https://wa.me/" + formattedPhone + "?text=" + java.net.URLEncoder.encode(textoMensaje, "UTF-8");
                } catch (Exception e) {
                    whatsAppLink = "https://wa.me/" + formattedPhone;
                }
            }

            Map<String, Object> item = new HashMap<>();
            item.put("id", guardada.getId());
            item.put("cliente", guardada.getCliente());
            item.put("telefono", guardada.getTelefono());
            item.put("hora", guardada.getFechaHora() != null ? guardada.getFechaHora().toLocalTime().toString() : "");
            item.put("cancha", guardada.getTipoCanchaReservada());
            item.put("monto", guardada.getMontoTotal() != null ? guardada.getMontoTotal() : guardada.getPrecio());
            item.put("pagada", guardada.getPagada());
            item.put("whatsAppLink", whatsAppLink);

            boolean creditoOtorgado = false;
            BigDecimal montoCredito = BigDecimal.ZERO;
            if (creditoJugadorServicio != null && guardada.getUsuario() != null
                    && guardada.getMontoPagado() != null && guardada.getMontoPagado().compareTo(BigDecimal.ZERO) > 0) {
                CreditoJugador cred = creditoJugadorServicio.otorgarCredito(
                        guardada.getUsuario(),
                        complejo,
                        guardada.getMontoPagado(),
                        "Suspensión por lluvia (" + targetFecha + ") · Reserva #" + guardada.getId(),
                        guardada.getId()
                );
                if (cred != null) {
                    creditoOtorgado = true;
                    montoCredito = cred.getMontoOriginal();
                }
            }
            item.put("creditoOtorgado", creditoOtorgado);
            item.put("montoCredito", montoCredito);
            detalles.add(item);
        }

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("status", "success");
        resultado.put("complejoId", complejoId);
        resultado.put("complejoNombre", complejo.getNombre());
        resultado.put("fecha", targetFecha.toString());
        resultado.put("motivo", motivoFinal);
        resultado.put("totalSuspendidas", reservasParaSuspender.size());
        resultado.put("detalles", detalles);
        return resultado;
    }
}
