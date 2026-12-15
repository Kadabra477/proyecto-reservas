package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.TurnoFijo;
import com.example.reservafutbol.Servicio.TurnoFijoServicio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/turnos-fijos")
public class TurnoFijoControlador {

    private static final Logger log = LoggerFactory.getLogger(TurnoFijoControlador.class);

    @Autowired
    private TurnoFijoServicio turnoFijoServicio;

    @GetMapping("/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<List<TurnoFijo>> listarPorComplejo(@PathVariable Long complejoId, Authentication authentication) {
        log.info("GET /api/turnos-fijos/complejo/{} por {}", complejoId, authentication.getName());
        try {
            List<TurnoFijo> turnos = turnoFijoServicio.listarPorComplejo(complejoId, authentication.getName());
            return ResponseEntity.ok(turnos);
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> crear(@RequestBody TurnoFijo turnoFijo, Authentication authentication) {
        log.info("POST /api/turnos-fijos por {}", authentication.getName());
        try {
            TurnoFijo creado = turnoFijoServicio.crear(turnoFijo, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(creado);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("Error al crear turno fijo:", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Error interno al crear el turno fijo."));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> actualizar(@PathVariable Long id, @RequestBody TurnoFijo datos, Authentication authentication) {
        log.info("PUT /api/turnos-fijos/{} por {}", id, authentication.getName());
        try {
            TurnoFijo actualizado = turnoFijoServicio.actualizar(id, datos, authentication.getName());
            return ResponseEntity.ok(actualizado);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication authentication) {
        log.info("DELETE /api/turnos-fijos/{} por {}", id, authentication.getName());
        try {
            turnoFijoServicio.eliminar(id, authentication.getName());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (SecurityException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        }
    }
}
