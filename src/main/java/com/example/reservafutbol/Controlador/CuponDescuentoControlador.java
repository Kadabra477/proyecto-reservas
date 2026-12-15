package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Servicio.CuponDescuentoServicio;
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
@RequestMapping("/api/cupones")
@CrossOrigin(origins = "*", maxAge = 3600)
public class CuponDescuentoControlador {

    @Autowired
    private CuponDescuentoServicio cuponServicio;

    @GetMapping("/validar")
    public ResponseEntity<?> validarCupon(
            @RequestParam Long complejoId,
            @RequestParam String codigo,
            @RequestParam(required = false) String fecha,
            @RequestParam(required = false) String hora) {
        try {
            LocalDate fechaParsed = (fecha != null && !fecha.isBlank()) ? LocalDate.parse(fecha) : LocalDate.now();
            LocalTime horaParsed = null;
            if (hora != null && !hora.isBlank()) {
                String hs = hora.length() == 5 ? hora + ":00" : hora;
                horaParsed = LocalTime.parse(hs);
            }
            CuponDescuento cupon = cuponServicio.validarCupon(complejoId, codigo, fechaParsed, horaParsed);
            return ResponseEntity.ok(Map.of(
                    "codigo", cupon.getCodigo(),
                    "porcentajeDescuento", cupon.getPorcentajeDescuento(),
                    "descripcion", cupon.getDescripcion() != null ? cupon.getDescripcion() : ("Descuento " + cupon.getPorcentajeDescuento() + "%"),
                    "soloHorarioValle", Boolean.TRUE.equals(cupon.getSoloHorarioValle())
            ));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> listarPorComplejo(@PathVariable Long complejoId, Authentication authentication) {
        try {
            List<CuponDescuento> lista = cuponServicio.listarPorComplejo(complejoId, authentication.getName());
            return ResponseEntity.ok(lista);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> crearCupon(
            @PathVariable Long complejoId,
            @RequestBody CuponDescuento cuponReq,
            Authentication authentication) {
        try {
            CuponDescuento creado = cuponServicio.crearCupon(complejoId, cuponReq, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(creado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> desactivarCupon(@PathVariable Long id, Authentication authentication) {
        try {
            cuponServicio.desactivarCupon(id, authentication.getName());
            return ResponseEntity.noContent().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
