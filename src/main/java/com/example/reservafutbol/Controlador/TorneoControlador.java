package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.EquipoTorneo;
import com.example.reservafutbol.Modelo.PartidoTorneo;
import com.example.reservafutbol.Modelo.Torneo;
import com.example.reservafutbol.Servicio.TorneoServicio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/torneos")
@CrossOrigin(origins = "*", maxAge = 3600)
public class TorneoControlador {

    private static final Logger log = LoggerFactory.getLogger(TorneoControlador.class);

    @Autowired
    private TorneoServicio torneoServicio;

    @GetMapping("/activos")
    public ResponseEntity<List<Torneo>> listarActivos() {
        return ResponseEntity.ok(torneoServicio.listarActivos());
    }

    @GetMapping("/complejo/{complejoId}")
    public ResponseEntity<List<Torneo>> listarPorComplejo(@PathVariable Long complejoId) {
        return ResponseEntity.ok(torneoServicio.listarPorComplejo(complejoId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(@PathVariable Long id) {
        return torneoServicio.buscarPorId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/posiciones")
    public ResponseEntity<List<EquipoTorneo>> obtenerPosiciones(@PathVariable Long id) {
        return ResponseEntity.ok(torneoServicio.obtenerTablaPosiciones(id));
    }

    @PostMapping("/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> crearTorneo(@PathVariable Long complejoId, @RequestBody Torneo torneo, Authentication authentication) {
        log.info("POST /api/torneos/complejo/{} - {}", complejoId, torneo.getNombre());
        try {
            Torneo creado = torneoServicio.crearTorneo(complejoId, torneo, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(creado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{torneoId}/equipos")
    public ResponseEntity<?> inscribirEquipo(@PathVariable Long torneoId, @RequestBody EquipoTorneo equipo) {
        log.info("POST /api/torneos/{}/equipos - {}", torneoId, equipo.getNombre());
        try {
            EquipoTorneo inscripto = torneoServicio.inscribirEquipo(torneoId, equipo);
            return ResponseEntity.status(HttpStatus.CREATED).body(inscripto);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PutMapping("/{torneoId}/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> cambiarEstado(@PathVariable Long torneoId, @RequestBody Map<String, String> body, Authentication authentication) {
        String estado = body.get("estado");
        log.info("PUT /api/torneos/{}/estado - nuevo estado: {}", torneoId, estado);
        try {
            Torneo actualizado = torneoServicio.cambiarEstado(torneoId, estado, authentication.getName());
            return ResponseEntity.ok(actualizado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/{torneoId}/fixture")
    public ResponseEntity<List<PartidoTorneo>> listarFixture(@PathVariable Long torneoId) {
        return ResponseEntity.ok(torneoServicio.listarFixture(torneoId));
    }

    @PostMapping("/{torneoId}/generar-fixture")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> generarFixture(@PathVariable Long torneoId, Authentication authentication) {
        try {
            List<PartidoTorneo> fixture = torneoServicio.generarFixtureRoundRobin(torneoId, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(fixture);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{torneoId}/partidos")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> crearPartido(
            @PathVariable Long torneoId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            Long localId = Long.valueOf(String.valueOf(body.get("equipoLocalId")));
            Long visId = Long.valueOf(String.valueOf(body.get("equipoVisitanteId")));
            Integer numFecha = body.get("numeroFecha") != null ? Integer.valueOf(String.valueOf(body.get("numeroFecha"))) : 1;
            LocalDateTime fechaHora = body.get("fechaHoraProgramada") != null && !String.valueOf(body.get("fechaHoraProgramada")).isBlank()
                    ? LocalDateTime.parse(String.valueOf(body.get("fechaHoraProgramada")))
                    : null;
            String canchaNombre = body.get("canchaNombre") != null ? String.valueOf(body.get("canchaNombre")) : null;

            PartidoTorneo partido = torneoServicio.crearPartidoManual(torneoId, localId, visId, numFecha, fechaHora, canchaNombre, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(partido);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/partidos/{partidoId}/resultado")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> cargarResultado(
            @PathVariable Long partidoId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            Integer gl = Integer.valueOf(String.valueOf(body.get("golesLocal")));
            Integer gv = Integer.valueOf(String.valueOf(body.get("golesVisitante")));
            PartidoTorneo actualizado = torneoServicio.registrarResultado(partidoId, gl, gv, authentication.getName());
            return ResponseEntity.ok(actualizado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/equipos/{equipoId}/pago")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> marcarPagoEquipo(
            @PathVariable Long equipoId,
            @RequestBody Map<String, Boolean> body,
            Authentication authentication) {
        try {
            boolean pagada = Boolean.TRUE.equals(body.get("pagada"));
            EquipoTorneo eq = torneoServicio.marcarPagoEquipo(equipoId, pagada, authentication.getName());
            return ResponseEntity.ok(eq);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
