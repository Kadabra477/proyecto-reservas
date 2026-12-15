package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.AvisoPartido;
import com.example.reservafutbol.Servicio.AvisoPartidoServicio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/partidos-comunitarios")
@CrossOrigin(origins = "*", maxAge = 3600)
public class AvisoPartidoControlador {

    private static final Logger log = LoggerFactory.getLogger(AvisoPartidoControlador.class);

    @Autowired
    private AvisoPartidoServicio avisoServicio;

    @GetMapping("/proximos")
    public ResponseEntity<List<AvisoPartido>> listarProximos() {
        return ResponseEntity.ok(avisoServicio.listarProximos());
    }

    @GetMapping("/complejo/{complejoId}")
    public ResponseEntity<List<AvisoPartido>> listarPorComplejo(@PathVariable Long complejoId) {
        return ResponseEntity.ok(avisoServicio.listarPorComplejo(complejoId));
    }

    @PostMapping("/complejo/{complejoId}")
    public ResponseEntity<?> crearAviso(
            @PathVariable Long complejoId,
            @RequestBody AvisoPartido aviso,
            Authentication authentication) {
        String username = (authentication != null && authentication.isAuthenticated()) ? authentication.getName() : null;
        log.info("POST /api/partidos-comunitarios/complejo/{} por {}", complejoId, username);
        try {
            AvisoPartido creado = avisoServicio.crearAviso(complejoId, aviso, username);
            return ResponseEntity.status(HttpStatus.CREATED).body(creado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{avisoId}/cerrar")
    public ResponseEntity<?> cerrarAviso(@PathVariable Long avisoId, Authentication authentication) {
        String username = (authentication != null && authentication.isAuthenticated()) ? authentication.getName() : null;
        log.info("PUT /api/partidos-comunitarios/{}/cerrar por {}", avisoId, username);
        try {
            avisoServicio.cerrarAviso(avisoId, username);
            return ResponseEntity.ok(Map.of("message", "Aviso cerrado con éxito"));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
