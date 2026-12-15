package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.TurnoCaja;
import com.example.reservafutbol.Servicio.TurnoCajaServicio;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/caja-turnos")
@CrossOrigin(origins = "*", maxAge = 3600)
public class TurnoCajaControlador {

    @Autowired
    private TurnoCajaServicio turnoCajaServicio;

    @GetMapping("/complejo/{complejoId}/actual")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> obtenerTurnoActual(@PathVariable Long complejoId, Authentication authentication) {
        try {
            return turnoCajaServicio.obtenerTurnoActual(complejoId, authentication.getName())
                    .<ResponseEntity<?>>map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.ok(Map.of("abierto", false)));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/complejo/{complejoId}/historial")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> listarHistorial(@PathVariable Long complejoId, Authentication authentication) {
        try {
            return ResponseEntity.ok(turnoCajaServicio.listarHistorial(complejoId, authentication.getName()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/complejo/{complejoId}/abrir")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> abrirTurno(
            @PathVariable Long complejoId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            BigDecimal inicial = body.get("montoInicialEfectivo") != null
                    ? new BigDecimal(String.valueOf(body.get("montoInicialEfectivo")))
                    : BigDecimal.ZERO;
            String obs = body.get("observaciones") != null ? String.valueOf(body.get("observaciones")) : null;
            TurnoCaja abierto = turnoCajaServicio.abrirTurno(complejoId, inicial, obs, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(abierto);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{turnoId}/cerrar")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> cerrarTurno(
            @PathVariable Long turnoId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            BigDecimal declarado = body.get("efectivoDeclaradoCierre") != null
                    ? new BigDecimal(String.valueOf(body.get("efectivoDeclaradoCierre")))
                    : null;
            BigDecimal ingEfec = body.get("ingresosEfectivoSistema") != null
                    ? new BigDecimal(String.valueOf(body.get("ingresosEfectivoSistema")))
                    : BigDecimal.ZERO;
            BigDecimal ingDig = body.get("ingresosDigitalSistema") != null
                    ? new BigDecimal(String.valueOf(body.get("ingresosDigitalSistema")))
                    : BigDecimal.ZERO;
            BigDecimal egr = body.get("egresosSistema") != null
                    ? new BigDecimal(String.valueOf(body.get("egresosSistema")))
                    : BigDecimal.ZERO;
            String obs = body.get("observaciones") != null ? String.valueOf(body.get("observaciones")) : null;

            TurnoCaja cerrado = turnoCajaServicio.cerrarTurno(turnoId, declarado, ingEfec, ingDig, egr, obs, authentication.getName());
            return ResponseEntity.ok(cerrado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
