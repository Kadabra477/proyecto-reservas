package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.DTO.ReservaDetalleDTO;
import com.example.reservafutbol.DTO.ReservaDTO;
import com.example.reservafutbol.payload.request.SuspenderLluviaRequest;
import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Modelo.EstadoReserva;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import org.springframework.web.multipart.MultipartFile;
import com.example.reservafutbol.Servicio.ComplejoAccessUtil;
import com.example.reservafutbol.Servicio.ComplejoServicio;
import com.example.reservafutbol.Servicio.CuponDescuentoServicio;
import com.example.reservafutbol.Servicio.EmailService;
import com.example.reservafutbol.Servicio.PdfGeneratorService;
import com.example.reservafutbol.Servicio.ReservaServicio;
import com.example.reservafutbol.Servicio.UsuarioServicio;
import com.itextpdf.text.DocumentException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/reservas")
public class ReservaControlador {

    private static final Logger log = LoggerFactory.getLogger(ReservaControlador.class);

    @Autowired
    private ReservaServicio reservaServicio;

    @Autowired
    private ComplejoServicio complejoServicio;

    @Autowired
    private UsuarioServicio usuarioServicio;

    @Autowired(required = false)
    private PdfGeneratorService pdfGeneratorService;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    @Autowired(required = false)
    private CuponDescuentoServicio cuponDescuentoServicio;

    @GetMapping("/complejo/{complejoId}/tipo/{tipoCancha}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<List<ReservaDetalleDTO>> obtenerReservasPorComplejoYTipo(
            @PathVariable Long complejoId, @PathVariable String tipoCancha, Authentication authentication) {
        String username = authentication.getName();
        log.info("GET /api/reservas/complejo/{}/tipo/{} por usuario {}", complejoId, tipoCancha, username);

        try {
            List<Reserva> reservas = reservaServicio.listarReservasPorComplejoYTipo(complejoId, tipoCancha, username);
            List<ReservaDetalleDTO> reservasDTO = reservas.stream()
                    .map(ReservaDetalleDTO::new)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(reservasDTO);
        } catch (SecurityException e) {
            log.warn("Acceso denegado a reservas de complejo {} por {}: {}", complejoId, username, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            log.warn("Error al obtener reservas por complejo y tipo: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al obtener reservas por complejo y tipo para {}: {}", username, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno al obtener reservas.");
        }
    }

    @GetMapping("/admin/todas")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<List<ReservaDetalleDTO>> obtenerTodas(Authentication authentication) {
        String username = authentication.getName();
        log.info("GET /api/reservas/admin/todas - Obteniendo todas las reservas (filtradas por rol si aplica) para: {}", username);
        try {
            List<Reserva> reservas = reservaServicio.listarTodas(username);
            List<ReservaDetalleDTO> reservasDTO = reservas.stream()
                    .map(ReservaDetalleDTO::new)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(reservasDTO);
        } catch (UsernameNotFoundException e) {
            log.error("Usuario no encontrado al listar todas las reservas: {}", username);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al listar todas las reservas para {}: {}", username, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno al listar reservas.");
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReservaDetalleDTO> obtenerPorId(@PathVariable Long id, Authentication authentication) {
        log.info("GET /api/reservas/{} - Obteniendo reserva por ID.", id);
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getName())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Optional<Reserva> reservaOpt = reservaServicio.obtenerReserva(id);
        if (reservaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Reserva reserva = reservaOpt.get();
        String username = authentication.getName();
        User requester = usuarioServicio.findByUsername(username).orElse(null);
        if (requester == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        boolean tienePermisoGestion = ComplejoAccessUtil.tienePermisoGestion(reserva.getComplejo(), requester);
        boolean isUser = reserva.getUsuario() != null && reserva.getUsuario().getId().equals(requester.getId());

        if (!tienePermisoGestion && !isUser) {
            log.warn("Acceso denegado a reserva ID {} por usuario {}", id, username);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        return ResponseEntity.ok(new ReservaDetalleDTO(reserva));
    }

    @GetMapping("/usuario")
    public ResponseEntity<List<ReservaDetalleDTO>> obtenerPorUsuario(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.warn("Intento de acceso a /api/reservas/usuario sin autenticación.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        String username = authentication.getName();
        log.info("GET /api/reservas/usuario para {}", username);
        try {
            List<Reserva> reservas = reservaServicio.obtenerReservasPorUsername(username);
            List<ReservaDetalleDTO> reservasDTO = reservas.stream()
                    .map(ReservaDetalleDTO::new)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(reservasDTO);
        } catch (UsernameNotFoundException e) {
            log.error("Usuario no encontrado al buscar sus reservas: {}", username);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        } catch (Exception e) {
            log.error("Error buscando reservas para usuario {}: {}", username, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/crear")
    public ResponseEntity<?> crearReservaConDTO(@RequestBody ReservaDTO dto, Authentication authentication) {
        log.info("POST /api/reservas/crear por usuario {} para complejo ID: {}, tipoCancha: {} en fecha/hora: {}",
                authentication != null ? authentication.getName() : "desconocido",
                dto.getComplejoId(), dto.getTipoCancha(), dto.getFecha() + " " + dto.getHora());
        if (dto.getFecha() == null || dto.getHora() == null) {
            return ResponseEntity.badRequest().body("La fecha y la hora del turno son obligatorias.");
        }

        // REGLA CRITICA: Bloquear turnos que ya pasaron
        java.time.ZoneId zoneArg = java.time.ZoneId.of("America/Argentina/Buenos_Aires");
        java.time.LocalDate hoy = java.time.LocalDate.now(zoneArg);
        java.time.LocalTime ahora = java.time.LocalTime.now(zoneArg);
        if (dto.getFecha().isBefore(hoy) || (dto.getFecha().isEqual(hoy) && dto.getHora().isBefore(ahora))) {
            log.warn("Rechazo de reserva en horario pasado: {} {}", dto.getFecha(), dto.getHora());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("No es posible reservar en un día u horario que ya pasó.");
        }

        User usuario = null;
        String username = (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName()))
                ? authentication.getName()
                : (dto.getEmail() != null && !dto.getEmail().isBlank() ? dto.getEmail().trim() : "invitado@dondejuego.ar");

        java.util.Optional<User> userOpt = usuarioServicio.findByUsername(username);
        if (userOpt.isPresent()) {
            usuario = userOpt.get();
        } else {
            User guest = new User();
            guest.setUsername(username);
            String fullName = ((dto.getNombre() != null ? dto.getNombre().trim() : "") + " " + (dto.getApellido() != null ? dto.getApellido().trim() : "")).trim();
            guest.setNombreCompleto(!fullName.isEmpty() ? fullName : "Jugador Invitado");
            guest.setPassword(java.util.UUID.randomUUID().toString());
            guest.setEnabled(true);
            try {
                usuario = usuarioServicio.registerNewUser(guest);
            } catch (Exception e) {
                log.warn("Error al registrar usuario invitado '{}': {}", username, e.getMessage());
                usuario = usuarioServicio.findByUsername(username)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo registrar la reserva para el usuario."));
            }
        }

        Complejo complejo = complejoServicio.buscarComplejoPorId(dto.getComplejoId())
                .orElseThrow(() -> {
                    log.warn("Complejo no encontrado con ID: {}", dto.getComplejoId());
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "El complejo seleccionado no existe.");
                });

        Double precioPorHora = complejo.obtenerPrecioParaHorario(dto.getTipoCancha(), dto.getHora());
        if (precioPorHora == null && complejo.getCanchaPrices() != null) {
            precioPorHora = complejo.getCanchaPrices().get(dto.getTipoCancha());
        }
        if (precioPorHora == null) {
            log.error("Precio no configurado para el tipo de cancha '{}' en complejo ID: {}", dto.getTipoCancha(), complejo.getId());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("El precio para este tipo de cancha no está configurado en el complejo.");
        }

        // Calcular descuentos (Horario Valle + Cupón) y Adicionales validados en servidor
        BigDecimal precioCancha = BigDecimal.valueOf(precioPorHora);
        int pctDescTotal = 0;
        if (complejo.esHorarioValle(dto.getHora()) && complejo.getDescuentoHorarioVallePct() != null) {
            pctDescTotal += complejo.getDescuentoHorarioVallePct();
        }
        CuponDescuento cuponValidado = null;
        if (dto.getCodigoCupon() != null && !dto.getCodigoCupon().isBlank() && cuponDescuentoServicio != null) {
            try {
                cuponValidado = cuponDescuentoServicio.validarCupon(complejo.getId(), dto.getCodigoCupon(), dto.getFecha(), dto.getHora());
                pctDescTotal += cuponValidado.getPorcentajeDescuento();
            } catch (IllegalArgumentException | IllegalStateException e) {
                return ResponseEntity.badRequest().body(e.getMessage());
            }
        }
        pctDescTotal = Math.min(80, pctDescTotal);
        BigDecimal descuentoAplicado = precioCancha.multiply(BigDecimal.valueOf(pctDescTotal / 100.0))
                .setScale(0, java.math.RoundingMode.HALF_UP);

        BigDecimal montoAdicionales = BigDecimal.ZERO;
        List<String> adicionalesValidados = new ArrayList<>();
        if (dto.getAdicionales() != null && !dto.getAdicionales().isEmpty() && complejo.getAdicionalesPrecios() != null) {
            for (String adKey : dto.getAdicionales()) {
                if (adKey != null && complejo.getAdicionalesPrecios().containsKey(adKey)) {
                    Double val = complejo.getAdicionalesPrecios().get(adKey);
                    if (val != null && val >= 0) {
                        montoAdicionales = montoAdicionales.add(BigDecimal.valueOf(val));
                        adicionalesValidados.add(adKey);
                    }
                }
            }
        }
        BigDecimal montoFinal = precioCancha.subtract(descuentoAplicado).add(montoAdicionales).max(BigDecimal.ZERO);

        String tel = (dto.getTelefono() != null) ? dto.getTelefono().trim() : "";
        String nom = (dto.getNombre() != null) ? dto.getNombre().trim() : "";
        String ape = (dto.getApellido() != null) ? dto.getApellido().trim() : "";
        String dniVal = (dto.getDni() != null) ? String.valueOf(dto.getDni()).trim() : "";
        String clienteStr = (nom + " " + ape).trim();
        if (clienteStr.isEmpty()) clienteStr = "Jugador DondeJuego";

        Reserva nuevaReserva = new Reserva();
        nuevaReserva.setUsuario(usuario);
        nuevaReserva.setUserEmail(username);
        nuevaReserva.setComplejo(complejo);
        nuevaReserva.setTipoCanchaReservada(dto.getTipoCancha());
        nuevaReserva.setFechaHora(LocalDateTime.of(dto.getFecha(), dto.getHora()));
        nuevaReserva.setMetodoPago(dto.getMetodoPago() != null ? dto.getMetodoPago() : "EFECTIVO");
        nuevaReserva.setTelefono(tel);
        nuevaReserva.setCliente(clienteStr);
        nuevaReserva.setDni(dniVal);
        nuevaReserva.setPrecio(montoFinal);
        nuevaReserva.setMontoTotal(montoFinal);
        nuevaReserva.setDescuentoAplicado(descuentoAplicado);
        if (cuponValidado != null) {
            nuevaReserva.setCodigoCupon(cuponValidado.getCodigo());
        }
        nuevaReserva.setMontoAdicionales(montoAdicionales);
        if (!adicionalesValidados.isEmpty()) {
            nuevaReserva.setAdicionalesSeleccionados(String.join(", ", adicionalesValidados));
        }
        nuevaReserva.setTipoCobro(dto.getTipoCobro() != null ? dto.getTipoCobro() : "TOTAL");

        try {
            Reserva reservaGuardada = reservaServicio.crearReserva(nuevaReserva, cuponValidado, Boolean.TRUE.equals(dto.getUsarCredito()));
            log.info("Reserva creada con ID: {} para complejo '{}' (tipo: '{}'), asignada a: '{}'",
                    reservaGuardada.getId(), complejo.getNombre(), dto.getTipoCancha(), reservaGuardada.getNombreCanchaAsignada());
            return ResponseEntity.status(HttpStatus.CREATED).body(new ReservaDetalleDTO(reservaGuardada));
        } catch (IllegalArgumentException e) {
            log.warn("Error al crear reserva (validación de slot/cancha): {}", e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            log.warn("Conflicto de estado/lógica al crear reserva: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al guardar reserva:", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error interno al guardar la reserva. Por favor, intenta de nuevo.");
        }
    }

    @PostMapping("/manual")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> crearReservaManual(@RequestBody Map<String, Object> payload, Authentication authentication) {
        log.info("POST /api/reservas/manual por usuario {}: {}",
                authentication != null ? authentication.getName() : "desconocido", payload);
        try {
            Long complejoId = Long.valueOf(String.valueOf(payload.get("complejoId")));
            String tipoCancha = (String) payload.get("tipoCancha");
            LocalDate fecha = LocalDate.parse(String.valueOf(payload.get("fecha")));
            String horaStr = String.valueOf(payload.get("hora"));
            if (horaStr.length() == 5) horaStr += ":00";
            LocalTime hora = LocalTime.parse(horaStr);
            String cliente = payload.get("cliente") != null ? String.valueOf(payload.get("cliente")).trim() : "Cliente Mostrador";
            String telefono = payload.get("telefono") != null ? String.valueOf(payload.get("telefono")).trim() : "";
            String dni = payload.get("dni") != null ? String.valueOf(payload.get("dni")).trim() : "0";
            String metodoPago = payload.get("metodoPago") != null ? String.valueOf(payload.get("metodoPago")) : "EFECTIVO";

            Double montoTotal = payload.get("montoTotal") != null ? Double.valueOf(String.valueOf(payload.get("montoTotal"))) : 0.0;
            Double montoPagado = payload.get("montoPagado") != null ? Double.valueOf(String.valueOf(payload.get("montoPagado"))) : montoTotal;
            String tipoCobro = payload.get("tipoCobro") != null ? String.valueOf(payload.get("tipoCobro")) : null;
            String notas = payload.get("notas") != null ? String.valueOf(payload.get("notas")) : null;

            Complejo complejo = complejoServicio.buscarComplejoPorId(complejoId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Complejo no encontrado"));

            if (montoTotal <= 0) {
                Double precioCalc = complejo.obtenerPrecioParaHorario(tipoCancha, hora);
                if (precioCalc == null && complejo.getCanchaPrices() != null) {
                    precioCalc = complejo.getCanchaPrices().get(tipoCancha);
                }
                if (precioCalc != null) {
                    montoTotal = precioCalc;
                }
            }

            String adminUsername = authentication != null ? authentication.getName() : "admin@dondejuego.ar";
            User adminUser = usuarioServicio.findByUsername(adminUsername).orElse(null);

            Reserva reserva = new Reserva();
            reserva.setComplejo(complejo);
            reserva.setUsuario(adminUser);
            reserva.setUserEmail(adminUsername);
            reserva.setTipoCanchaReservada(tipoCancha);
            reserva.setFechaHora(LocalDateTime.of(fecha, hora));
            reserva.setCliente(cliente);
            reserva.setTelefono(telefono);
            reserva.setDni(dni);
            reserva.setMetodoPago(metodoPago);
            reserva.setNotas(notas);
            reserva.setPrecio(BigDecimal.valueOf(montoTotal));
            reserva.setMontoTotal(BigDecimal.valueOf(montoTotal));
            reserva.setMontoPagado(BigDecimal.valueOf(montoPagado));
            reserva.setSaldoPendiente(BigDecimal.valueOf(Math.max(0, montoTotal - montoPagado)));
            if (tipoCobro != null && !tipoCobro.isBlank()) {
                reserva.setTipoCobro(tipoCobro);
            }
            reserva.setEstado("confirmada");
            reserva.setPagada(montoPagado > 0);

            Reserva guardada = reservaServicio.crearReservaManual(reserva, adminUsername);
            return ResponseEntity.status(HttpStatus.CREATED).body(new ReservaDetalleDTO(guardada));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("Error al registrar reserva manual: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage() != null ? e.getMessage() : "Error al registrar reserva manual."));
        }
    }

    @PutMapping("/{id}/confirmar")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<ReservaDetalleDTO> confirmar(@PathVariable Long id, Authentication authentication) {
        String username = authentication.getName();
        log.info("PUT /api/reservas/{}/confirmar por usuario: {}", id, username);
        try {
            Reserva reservaConfirmada = reservaServicio.confirmarReserva(id, username);
            return ResponseEntity.ok(new ReservaDetalleDTO(reservaConfirmada));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            log.warn("Acceso denegado para confirmar reserva {}: {}", id, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            log.error("Error al confirmar reserva {}: {}", id, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al confirmar reserva.");
        }
    }

    @PutMapping("/{id}/marcar-pagada")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<ReservaDetalleDTO> marcarPagada(@PathVariable Long id,
                                                          @RequestParam String metodoPago,
                                                          @RequestParam(required = false) String mercadoPagoPaymentId,
                                                          Authentication authentication) {
        String username = authentication.getName();
        log.info("PUT /api/reservas/{}/marcar-pagada - Metodo: {}, MP ID: {}, por usuario: {}", id, metodoPago, mercadoPagoPaymentId, username);
        try {
            Reserva reservaPagada = reservaServicio.marcarComoPagada(id, metodoPago, mercadoPagoPaymentId, username);
            return ResponseEntity.ok(new ReservaDetalleDTO(reservaPagada));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            log.warn("Acceso denegado para marcar pagada reserva {}: {}", id, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            log.error("Error al marcar reserva {} como pagada: {}", id, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al marcar reserva como pagada.");
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication authentication) {
        String username = authentication.getName();
        log.info("DELETE /api/reservas/{} - Eliminando reserva por usuario: {}", id, username);
        try {
            reservaServicio.eliminarReserva(id, username);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            log.warn("Acceso denegado para eliminar reserva {}: {}", id, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error al eliminar reserva {}: {}", id, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al eliminar reserva.");
        }
    }

    @GetMapping(value = "/{reservaId}/pdf-comprobante", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF', 'USER')")
    public ResponseEntity<InputStreamResource> generarComprobantePdf(@PathVariable Long reservaId, Authentication authentication) {
        String username = authentication.getName();
        log.info("GET /api/reservas/{}/pdf-comprobante por usuario: {}", reservaId, username);
        if (pdfGeneratorService == null) {
            log.error("PdfGeneratorService no está disponible. No se puede generar PDF.");
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "El servicio de generación de PDF no está disponible.");
        }
        try {
            Optional<Reserva> reservaOptional = reservaServicio.obtenerReserva(reservaId);
            if (reservaOptional.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada con ID: " + reservaId);
            }
            Reserva reserva = reservaOptional.get();

            User requester = usuarioServicio.findByUsername(username)
                    .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));

            boolean tienePermisoGestion = ComplejoAccessUtil.tienePermisoGestion(reserva.getComplejo(), requester);
            boolean isOwnerUser = reserva.getUsuario() != null && reserva.getUsuario().getId().equals(requester.getId());

            if (!tienePermisoGestion && !isOwnerUser) {
                throw new SecurityException("Acceso denegado: No tienes permisos para ver este comprobante.");
            }

            ByteArrayInputStream bis = pdfGeneratorService.generarPDFReserva(reserva);

            HttpHeaders headers = new HttpHeaders();
            headers.add("Content-Disposition", "inline; filename=comprobante_reserva_" + reservaId + ".pdf");

            return ResponseEntity
                    .ok()
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(new InputStreamResource(bis));

        } catch (DocumentException e) {
            log.error("Error al generar PDF para reserva ID {}: {}", reservaId, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al generar el comprobante PDF.", e);
        } catch (SecurityException e) {
            log.warn("Acceso denegado para PDF de reserva {}: {}", reservaId, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al generar PDF para reserva ID {}: {}", reservaId, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error inesperado al generar el comprobante.", e);
        }
    }

        @GetMapping("/grilla")
    public ResponseEntity<?> getGrillaTurnos(
            @RequestParam @NotNull Long complejoId,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        log.info("GET /api/reservas/grilla?complejoId={}&fecha={}", complejoId, fecha);
        try {
            Complejo complejo = complejoServicio.buscarComplejoPorId(complejoId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Complejo no encontrado"));

            int duracion = (complejo.getDuracionTurnoMinutos() != null && complejo.getDuracionTurnoMinutos() >= 30)
                    ? complejo.getDuracionTurnoMinutos() : 60;
            LocalTime apertura = complejo.getHorarioApertura() != null ? complejo.getHorarioApertura() : LocalTime.of(14, 0);
            LocalTime cierre = complejo.getHorarioCierre() != null ? complejo.getHorarioCierre() : LocalTime.of(23, 0);
            int aperturaMins = apertura.getHour() * 60 + apertura.getMinute();
            int cierreMins = cierre.getHour() * 60 + cierre.getMinute();
            if (cierre.getHour() == 23 && cierre.getMinute() >= 55) {
                cierreMins = 24 * 60;
            } else if (cierreMins <= aperturaMins) {
                cierreMins += 24 * 60;
            }

            java.time.ZoneId zoneArg = java.time.ZoneId.of("America/Argentina/Buenos_Aires");
            LocalDate hoy = LocalDate.now(zoneArg);
            LocalTime ahora = LocalTime.now(zoneArg);
            boolean esHoy = fecha.isEqual(hoy);
            boolean esPasado = fecha.isBefore(hoy);

            Map<String, Object> response = new HashMap<>();
            response.put("complejoId", complejo.getId());
            response.put("complejoNombre", complejo.getNombre());
            response.put("slug", complejo.getSlug());
            response.put("fecha", fecha.toString());
            response.put("duracionTurnoMinutos", duracion);

            List<Map<String, Object>> canchasList = new ArrayList<>();
            Map<String, Integer> counts = complejo.getCanchaCounts();
            if (counts != null) {
                for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                    String tipo = entry.getKey();
                    int total = entry.getValue() != null ? entry.getValue() : 1;
                    Double precio = complejo.getCanchaPrices() != null ? complejo.getCanchaPrices().get(tipo) : 0.0;

                    List<Map<String, Object>> slots = new ArrayList<>();
                    for (int startMins = aperturaMins; startMins + duracion <= cierreMins; startMins += duracion) {
                        int sHour = (startMins / 60) % 24;
                        int sMin = startMins % 60;
                        int endMins = startMins + duracion;
                        int eHour = (endMins / 60) % 24;
                        int eMin = endMins % 60;

                        LocalTime slotInicio = LocalTime.of(sHour, sMin);
                        LocalTime slotFin = LocalTime.of(eHour, eMin);

                        boolean cruceDia = startMins >= 24 * 60;
                        boolean slotPasado = esPasado || (!cruceDia && esHoy && slotInicio.isBefore(ahora.plusMinutes(15)));

                        int availableCount = 0;
                        if (!slotPasado) {
                            try {
                                availableCount = reservaServicio.countAvailableCanchasForSlot(complejoId, tipo, fecha, slotInicio);
                            } catch (Exception ex) {
                                availableCount = total;
                            }
                        }

                        int disponibles = slotPasado ? 0 : availableCount;
                        int ocupadas = Math.max(0, total - disponibles);
                        String estado = slotPasado ? "pasado" : (disponibles == 0 ? "ocupado" : (ocupadas > 0 ? "parcial" : "disponible"));
                        Double precioSlot = complejo.obtenerPrecioParaHorario(tipo, slotInicio);
                        if (precioSlot == null) precioSlot = precio != null ? precio : 0.0;
                        boolean esValle = complejo.esHorarioValle(slotInicio);
                        int descVallePct = esValle && complejo.getDescuentoHorarioVallePct() != null
                                ? complejo.getDescuentoHorarioVallePct() : 0;
                        Double precioFinalSlot = descVallePct > 0
                                ? Math.round(precioSlot * (1.0 - descVallePct / 100.0)) * 1.0
                                : precioSlot;

                        Map<String, Object> slotMap = new HashMap<>();
                        slotMap.put("horaInicio", String.format("%02d:%02d:00", sHour, sMin));
                        slotMap.put("horaFin", String.format("%02d:%02d:00", eHour, eMin));
                        slotMap.put("disponibles", disponibles);
                        slotMap.put("ocupadas", ocupadas);
                        slotMap.put("total", total);
                        slotMap.put("precio", precioFinalSlot);
                        slotMap.put("precioOriginal", precioSlot);
                        slotMap.put("esHorarioValle", esValle);
                        slotMap.put("descuentoVallePct", descVallePct);
                        slotMap.put("estado", estado);
                        slotMap.put("pasado", slotPasado);
                        slots.add(slotMap);
                    }

                    Map<String, Object> canchaMap = new HashMap<>();
                    canchaMap.put("tipoCancha", tipo);
                    canchaMap.put("totalCanchas", total);
                    canchaMap.put("precioPorHora", precio != null ? precio : 0.0);
                    canchaMap.put("slots", slots);
                    canchasList.add(canchaMap);
                }
            }

            response.put("canchas", canchasList);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error al generar grilla para complejo {}: {}", complejoId, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al generar grilla.");
        }
    }

    @GetMapping("/disponibilidad-por-tipo")
    public ResponseEntity<Integer> getAvailableCanchasCount(
            @RequestParam @NotNull Long complejoId,
            @RequestParam @NotBlank String tipoCancha,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime hora) {
        log.info("GET /api/reservas/disponibilidad-por-tipo?complejoId={}&tipoCancha={}&fecha={}&hora={}",
                complejoId, tipoCancha, fecha, hora);
        try {
            int availableCount = reservaServicio.countAvailableCanchasForSlot(complejoId, tipoCancha, fecha, hora);
            return ResponseEntity.ok(availableCount);
        } catch (IllegalArgumentException e) {
            log.warn("Error de validación al obtener disponibilidad por tipo: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            log.error("Error al obtener cantidad de canchas disponibles para tipo '{}' en complejo ID: {} a {}: {}",
                    tipoCancha, complejoId, fecha + " " + hora, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno al verificar disponibilidad.");
        }
    }

    @GetMapping("/complejo/mis-reservas")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<List<ReservaDetalleDTO>> obtenerReservasDeMiComplejo(Authentication authentication) {
        String username = authentication.getName();
        log.info("GET /api/reservas/complejo/mis-reservas - Obteniendo reservas para el complejo del propietario: {}", username);
        try {
            List<Reserva> reservas = reservaServicio.listarReservasDelPropietario(username);
            List<ReservaDetalleDTO> reservasDTO = reservas.stream()
                    .map(ReservaDetalleDTO::new)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(reservasDTO);
        } catch (UsernameNotFoundException e) {
            log.error("Propietario no encontrado al listar sus reservas: {}", username);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            log.warn("Acceso denegado para obtener reservas del complejo del propietario {}: {}", username, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al obtener reservas del complejo para {}: {}", username, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno al obtener reservas.");
        }
    }

    @PutMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF', 'USER')")
    public ResponseEntity<Void> cancelarReserva(@PathVariable Long id, Authentication authentication) {
        String username = authentication.getName();
        log.info("PUT /api/reservas/{}/cancelar - Cancelando reserva por usuario: {}", id, username);
        try {
            Optional<Reserva> reservaOpt = reservaServicio.obtenerReserva(id);
            reservaServicio.cancelarReserva(id, username);
            if (reservaOpt.isPresent() && emailService != null) {
                Reserva r = reservaOpt.get();
                String email = r.getUserEmail();
                if ((email == null || email.isBlank()) && r.getUsuario() != null) {
                    email = r.getUsuario().getUsername();
                }
                if (email != null && !email.isBlank()) {
                    emailService.sendReservationCancelledNotification(email, r, "Cancelada por " + username);
                }
            }
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            log.warn("Error al cancelar reserva {}: {}", id, e.getMessage());
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            log.warn("Acceso denegado para cancelar reserva {} por usuario {}: {}", id, username, e.getMessage());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al cancelar reserva {} para {}: {}", id, username, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno al cancelar la reserva.");
        }
    }

    @PostMapping(value = "/{id}/comprobante-transferencia", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> subirComprobanteTransferencia(
            @PathVariable Long id,
            @RequestParam("comprobante") MultipartFile archivo,
            @RequestParam(value = "email", required = false) String email,
            Authentication authentication) {
        log.info("POST /api/reservas/{}/comprobante-transferencia", id);
        try {
            Optional<Reserva> reservaOpt = reservaServicio.obtenerReserva(id);
            if (reservaOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            Reserva reserva = reservaOpt.get();

            String username = (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName()))
                    ? authentication.getName()
                    : null;

            if (username == null) {
                String expectedEmail = reserva.getUserEmail();
                if (email == null || expectedEmail == null || !expectedEmail.trim().equalsIgnoreCase(email.trim())) {
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .body("Debés iniciar sesión o verificar el correo de la reserva para adjuntar el comprobante.");
                }
                username = reserva.getUsuario() != null ? reserva.getUsuario().getUsername() : expectedEmail;
            }

            Reserva actualizada = reservaServicio.subirComprobanteTransferencia(id, archivo, username);
            return ResponseEntity.ok(new ReservaDetalleDTO(actualizada));
        } catch (IllegalArgumentException e) {
            log.warn("Error de validación al subir comprobante: {}", e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (SecurityException e) {
            log.warn("Acceso denegado al subir comprobante: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            log.error("Error al procesar comprobante de transferencia para reserva ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error al procesar el comprobante.");
        }
    }

    @PutMapping("/{id}/aprobar-transferencia")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<ReservaDetalleDTO> aprobarTransferencia(@PathVariable Long id, Authentication authentication) {
        String username = authentication.getName();
        log.info("PUT /api/reservas/{}/aprobar-transferencia por {}", id, username);
        try {
            Reserva reserva = reservaServicio.aprobarTransferencia(id, username);
            return ResponseEntity.ok(new ReservaDetalleDTO(reserva));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error al aprobar transferencia {}: {}", id, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al aprobar transferencia.");
        }
    }

    @PutMapping("/{id}/rechazar-transferencia")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<ReservaDetalleDTO> rechazarTransferencia(
            @PathVariable Long id,
            @RequestParam(required = false) String motivo,
            Authentication authentication) {
        String username = authentication.getName();
        log.info("PUT /api/reservas/{}/rechazar-transferencia por {}", id, username);
        try {
            Reserva reserva = reservaServicio.rechazarTransferencia(id, motivo, username);
            return ResponseEntity.ok(new ReservaDetalleDTO(reserva));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error al rechazar transferencia {}: {}", id, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al rechazar transferencia.");
        }
    }

    @PutMapping("/{id}/registrar-cobro-caja")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<ReservaDetalleDTO> registrarCobroCaja(
            @PathVariable Long id,
            @RequestParam(value = "montoCobrado", required = false) BigDecimal montoCobrado,
            @RequestParam(value = "monto", required = false) BigDecimal montoAlias,
            @RequestParam(defaultValue = "EFECTIVO") String metodoPago,
            @RequestParam(required = false) String detalle,
            Authentication authentication) {
        String username = authentication.getName();
        BigDecimal montoFinal = montoCobrado != null ? montoCobrado : montoAlias;
        if (montoFinal == null || montoFinal.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El monto cobrado debe ser mayor a cero.");
        }
        log.info("PUT /api/reservas/{}/registrar-cobro-caja por {} monto {}", id, username, montoFinal);
        try {
            Reserva reserva = reservaServicio.registrarCobroCaja(id, montoFinal, username, metodoPago, detalle);
            return ResponseEntity.ok(new ReservaDetalleDTO(reserva));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (Exception e) {
            log.error("Error al registrar cobro en caja {}: {}", id, e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al registrar cobro en caja.");
        }
    }

    @GetMapping("/consulta-telefono")
    public ResponseEntity<List<Map<String, Object>>> consultarReservasPorTelefono(@RequestParam String telefono) {
        log.info("GET /api/reservas/consulta-telefono para: {}", telefono);
        try {
            String cleanPhone = telefono.replaceAll("\\D", "");
            if (cleanPhone.length() < 6) {
                return ResponseEntity.badRequest().build();
            }
            String phoneSuffix = cleanPhone.substring(Math.max(0, cleanPhone.length() - 8));

            List<Reserva> match = reservaRepositorio.findActivasByTelefonoSuffix(phoneSuffix);

            List<Map<String, Object>> result = match.stream().map(r -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", r.getId());
                item.put("complejoNombre", r.getComplejoNombre() != null ? r.getComplejoNombre() : (r.getComplejo() != null ? r.getComplejo().getNombre() : "DondeJuego"));
                item.put("tipoCanchaReservada", r.getTipoCanchaReservada());
                item.put("fechaHora", r.getFechaHora() != null ? r.getFechaHora().toString() : null);
                item.put("estado", r.getEstado());
                item.put("saldoPendiente", r.getSaldoPendiente() != null ? r.getSaldoPendiente() : BigDecimal.ZERO);
                item.put("montoTotal", r.getMontoTotal() != null ? r.getMontoTotal() : r.getPrecio());
                return item;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Error en consulta de reservas por teléfono: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/suspender-por-lluvia")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> suspenderPorLluvia(
            @RequestBody @jakarta.validation.Valid SuspenderLluviaRequest request,
            Authentication authentication) {
        log.warn("POST /api/reservas/suspender-por-lluvia para complejo ID: {}, fecha: {}", request.getComplejoId(), request.getFecha());
        try {
            String username = authentication != null ? authentication.getName() : "admin";
            Map<String, Object> resultado = reservaServicio.suspenderReservasPorLluvia(
                    request.getComplejoId(),
                    request.getFecha(),
                    request.getTipoCancha(),
                    request.getMotivo(),
                    username
            );
            return ResponseEntity.ok(resultado);
        } catch (IllegalArgumentException e) {
            log.warn("Parámetros inválidos para suspender por lluvia: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (SecurityException e) {
            log.warn("Acceso denegado para suspender por lluvia: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Error al suspender reservas por lluvia: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "Error interno al procesar la suspensión por lluvia."));
        }
    }
}
