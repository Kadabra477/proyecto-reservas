package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CreditoJugador;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Servicio.ComplejoAccessUtil;
import com.example.reservafutbol.Servicio.ComplejoServicio;
import com.example.reservafutbol.Servicio.CreditoJugadorServicio;
import com.example.reservafutbol.Servicio.UsuarioServicio;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/creditos")
@CrossOrigin(origins = "*", maxAge = 3600)
public class CreditoJugadorControlador {

    @Autowired
    private CreditoJugadorServicio creditoServicio;

    @Autowired
    private UsuarioServicio usuarioServicio;

    @Autowired
    private ComplejoServicio complejoServicio;

    @GetMapping("/mis-creditos")
    public ResponseEntity<List<CreditoJugador>> misCreditos(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(creditoServicio.listarCreditosUsuario(authentication.getName()));
    }

    @GetMapping("/complejo/{complejoId}/disponible")
    public ResponseEntity<Map<String, Object>> saldoDisponibleEnComplejo(
            @PathVariable Long complejoId,
            Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getName())) {
            return ResponseEntity.ok(Map.of("saldoDisponible", BigDecimal.ZERO));
        }
        BigDecimal saldo = creditoServicio.consultarSaldoDisponiblePorUsername(authentication.getName(), complejoId);
        return ResponseEntity.ok(Map.of("saldoDisponible", saldo));
    }

    @PostMapping("/complejo/{complejoId}/otorgar")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> otorgarCreditoManual(
            @PathVariable Long complejoId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            Complejo complejo = complejoServicio.buscarComplejoPorId(complejoId)
                    .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado"));
            User operario = usuarioServicio.findByUsername(authentication.getName())
                    .orElseThrow(() -> new IllegalArgumentException("Usuario operario no encontrado"));
            ComplejoAccessUtil.verificarPermisoGestion(complejo, operario, "Sin permisos en este complejo.");

            String emailJugador = String.valueOf(body.getOrDefault("emailJugador", "")).trim();
            User jugador = usuarioServicio.findByUsername(emailJugador)
                    .orElseThrow(() -> new IllegalArgumentException("No existe jugador registrado con el email " + emailJugador));
            BigDecimal monto = new BigDecimal(String.valueOf(body.getOrDefault("monto", "0")));
            String motivo = String.valueOf(body.getOrDefault("motivo", "Crédito otorgado por el club"));

            CreditoJugador creado = creditoServicio.otorgarCredito(jugador, complejo, monto, motivo, null);
            return ResponseEntity.status(HttpStatus.CREATED).body(creado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
