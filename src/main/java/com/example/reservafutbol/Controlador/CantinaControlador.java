package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.ProductoCantina;
import com.example.reservafutbol.Modelo.VentaCantina;
import com.example.reservafutbol.Servicio.CantinaServicio;
import com.example.reservafutbol.payload.request.VentaCantinaRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cantina")
@CrossOrigin(origins = "*", maxAge = 3600)
public class CantinaControlador {

    private static final Logger log = LoggerFactory.getLogger(CantinaControlador.class);

    @Autowired
    private CantinaServicio cantinaServicio;

    @GetMapping("/productos/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> listarProductos(@PathVariable Long complejoId, Authentication authentication) {
        log.info("GET /api/cantina/productos/complejo/{} por {}", complejoId, authentication.getName());
        try {
            List<ProductoCantina> productos = cantinaServicio.listarProductos(complejoId, authentication.getName());
            return ResponseEntity.ok(productos);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/productos/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> crearProducto(@PathVariable Long complejoId, @RequestBody ProductoCantina producto, Authentication authentication) {
        log.info("POST /api/cantina/productos/complejo/{} - Producto: {}", complejoId, producto.getNombre());
        try {
            ProductoCantina creado = cantinaServicio.guardarProducto(complejoId, producto, authentication.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(creado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/productos/{productoId}/stock")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> actualizarStock(@PathVariable Long productoId, @RequestBody Map<String, Integer> body, Authentication authentication) {
        int delta = body.getOrDefault("delta", 0);
        log.info("PUT /api/cantina/productos/{}/stock - delta: {}", productoId, delta);
        try {
            ProductoCantina actualizado = cantinaServicio.actualizarStock(productoId, delta, authentication.getName());
            return ResponseEntity.ok(actualizado);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @DeleteMapping("/productos/{productoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> eliminarProducto(@PathVariable Long productoId, Authentication authentication) {
        log.info("DELETE /api/cantina/productos/{}", productoId);
        try {
            cantinaServicio.eliminarProducto(productoId, authentication.getName());
            return ResponseEntity.noContent().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/ventas/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> registrarVenta(
            @PathVariable Long complejoId,
            @RequestBody VentaCantinaRequest request,
            Authentication authentication) {
        String usuario = authentication.getName();
        log.info("POST /api/cantina/ventas/complejo/{} por {}", complejoId, usuario);
        try {
            VentaCantina venta = cantinaServicio.registrarVenta(complejoId, request, usuario);
            return ResponseEntity.status(HttpStatus.CREATED).body(venta);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("Error al registrar venta de cantina:", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Error al registrar venta: " + e.getMessage()));
        }
    }

    @GetMapping("/ventas/complejo/{complejoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> listarVentas(
            @PathVariable Long complejoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            Authentication authentication) {
        LocalDate targetFecha = fecha != null ? fecha : LocalDate.now();
        log.info("GET /api/cantina/ventas/complejo/{} para fecha {}", complejoId, targetFecha);
        try {
            List<VentaCantina> ventas = cantinaServicio.listarVentasDelDia(complejoId, targetFecha, authentication.getName());
            return ResponseEntity.ok(ventas);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }
}
