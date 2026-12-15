package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.ListaEsperaTurno;
import com.example.reservafutbol.Servicio.ListaEsperaServicio;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/lista-espera")
@CrossOrigin(origins = "*", maxAge = 3600)
public class ListaEsperaControlador {

    @Autowired
    private ListaEsperaServicio listaEsperaServicio;

    @PostMapping
    public ResponseEntity<?> anotarse(@RequestBody Map<String, Object> body, Authentication authentication) {
        try {
            Long complejoId = Long.valueOf(String.valueOf(body.get("complejoId")));
            String tipoCancha = String.valueOf(body.get("tipoCancha"));
            LocalDate fecha = LocalDate.parse(String.valueOf(body.get("fecha")));
            String horaStr = String.valueOf(body.get("hora"));
            if (horaStr.length() == 5) horaStr += ":00";
            LocalTime hora = LocalTime.parse(horaStr);

            String nombre = body.get("nombre") != null ? String.valueOf(body.get("nombre")) : null;
            String email = body.get("email") != null ? String.valueOf(body.get("email")) : null;
            String telefono = body.get("telefono") != null ? String.valueOf(body.get("telefono")) : null;
            String username = (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName()))
                    ? authentication.getName() : null;

            ListaEsperaTurno guardado = listaEsperaServicio.anotar(complejoId, tipoCancha, fecha, hora, nombre, email, telefono, username);
            return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/mis-alertas")
    public ResponseEntity<List<ListaEsperaTurno>> misAlertas(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(listaEsperaServicio.listarMisAlertas(authentication.getName()));
    }

    @GetMapping("/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> listarPorComplejo(@PathVariable Long complejoId, Authentication authentication) {
        try {
            return ResponseEntity.ok(listaEsperaServicio.listarPorComplejo(complejoId, authentication.getName()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> cancelarAlerta(@PathVariable Long id, Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            listaEsperaServicio.cancelarAlerta(id, authentication.getName());
            return ResponseEntity.noContent().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
