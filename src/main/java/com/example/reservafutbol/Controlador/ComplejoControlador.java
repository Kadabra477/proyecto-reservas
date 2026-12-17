package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Servicio.ComplejoServicio;
import com.example.reservafutbol.payload.request.CrearComplejoRequest;
import com.example.reservafutbol.payload.request.CrearComplejoWizardRequest;
import com.example.reservafutbol.payload.response.ComplejoResponseDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/complejos")
public class ComplejoControlador {

    private static final Logger log = LoggerFactory.getLogger(ComplejoControlador.class);

    @Autowired
    private ComplejoServicio complejoServicio;

    @GetMapping
    public ResponseEntity<List<ComplejoResponseDTO>> obtenerTodosLosComplejos() {
        log.info("GET /api/complejos - Obteniendo todos los complejos.");
        List<Complejo> complejos = complejoServicio.listarTodosLosComplejos();
        List<ComplejoResponseDTO> dtos = complejos.stream()
                .map(ComplejoResponseDTO::new)
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/activos")
    public ResponseEntity<List<ComplejoResponseDTO>> obtenerComplejosActivos() {
        log.info("GET /api/complejos/activos - Obteniendo complejos activos.");
        List<Complejo> complejos = complejoServicio.listarComplejosActivos();
        List<ComplejoResponseDTO> dtos = complejos.stream()
                .map(ComplejoResponseDTO::new)
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/deporte/{tipoDeporte}")
    public ResponseEntity<List<ComplejoResponseDTO>> obtenerComplejosPorDeporte(@PathVariable String tipoDeporte) {
        log.info("GET /api/complejos/deporte/{} - Obteniendo complejos por deporte.", tipoDeporte);
        List<Complejo> complejos = complejoServicio.listarComplejosPorDeporte(tipoDeporte.toUpperCase());
        List<ComplejoResponseDTO> dtos = complejos.stream()
                .map(ComplejoResponseDTO::new)
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/slug/{slug}")
    public ResponseEntity<ComplejoResponseDTO> obtenerComplejoPorSlug(@PathVariable String slug) {
        log.info("GET /api/complejos/slug/{} - Obteniendo complejo por slug.", slug);
        return complejoServicio.buscarComplejoPorSlug(slug)
                .map(complejo -> ResponseEntity.ok(new ComplejoResponseDTO(complejo)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/mis-complejos")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<List<ComplejoResponseDTO>> obtenerMisComplejos(Authentication authentication) {
        String username = authentication.getName();
        log.info("GET /api/complejos/mis-complejos - Obteniendo complejos para usuario: {}", username);
        List<Complejo> complejos = complejoServicio.listarComplejosPorPropietario(username);
        if (complejos.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        List<ComplejoResponseDTO> dtos = complejos.stream()
                .map(ComplejoResponseDTO::new)
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ComplejoResponseDTO> obtenerComplejoPorId(@PathVariable Long id) {
        log.info("GET /api/complejos/{} - Obteniendo complejo por ID.", id);
        return complejoServicio.buscarComplejoPorId(id)
                .map(complejo -> ResponseEntity.ok(new ComplejoResponseDTO(complejo)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> crearComplejo(
            @RequestPart("complejo") CrearComplejoRequest request,
            @RequestPart(value = "coverPhoto", required = false) MultipartFile coverPhoto,
            @RequestPart(value = "carouselPhotos", required = false) MultipartFile[] carouselPhotos,
            Authentication authentication) {
        String adminUsername = authentication.getName();
        log.info("POST /api/complejos - Creando nuevo complejo '{}' para propietario '{}' por ADMIN: {}",
                request.getNombre(), request.getPropietarioUsername(), adminUsername);
        try {
            Complejo nuevoComplejo = complejoServicio.crearComplejoDesdeRequest(
                    request,
                    coverPhoto,
                    carouselPhotos
            );
            return new ResponseEntity<>(new ComplejoResponseDTO(nuevoComplejo), HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            log.warn("Error al crear complejo: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IOException e) {
            log.error("Error de I/O al procesar la imagen para el complejo:", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Error al procesar la imagen: " + e.getMessage()));
        } catch (Exception e) {
            log.error("Error inesperado al crear complejo:", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Ocurrió un error inesperado al crear el complejo."));
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> actualizarComplejo(
            @PathVariable Long id,
            @RequestPart("complejo") Complejo complejoDetails,
            @RequestPart(value = "coverPhoto", required = false) MultipartFile coverPhoto,
            @RequestPart(value = "carouselPhotos", required = false) MultipartFile[] carouselPhotos,
            Authentication authentication) {
        String username = authentication.getName();
        log.info("PUT /api/complejos/{} - Actualizando complejo: {} por usuario: {}", id, complejoDetails.getNombre(), username);
        try {
            Complejo complejoActualizado = complejoServicio.actualizarComplejo(
                    id,
                    complejoDetails,
                    coverPhoto,
                    carouselPhotos,
                    username
            );
            return new ResponseEntity<>(new ComplejoResponseDTO(complejoActualizado), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            log.warn("Error al actualizar complejo {}: {}", id, e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        } catch (SecurityException e) {
            log.warn("Acceso denegado para actualizar complejo {}: {}", id, e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IOException e) {
            log.error("Error de I/O al procesar la imagen para el complejo ID {}: {}", id, e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Error al procesar la imagen: " + e.getMessage()));
        } catch (Exception e) {
            log.error("Error inesperado al actualizar complejo {}:", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Ocurrió un error inesperado al actualizar el complejo."));
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarComplejo(@PathVariable Long id, Authentication authentication) {
        String username = authentication.getName();
        log.info("DELETE /api/complejos/{} - Eliminando complejo por usuario: {}", id, username);
        try {
            complejoServicio.eliminarComplejo(id, username);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (IllegalArgumentException e) {
            log.warn("Error al eliminar complejo {}: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        } catch (SecurityException e) {
            log.warn("Acceso denegado para eliminar complejo {}: {}", id, e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        } catch (Exception e) {
            log.error("Error inesperado al eliminar complejo {}:", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/crear-wizard")
    public ResponseEntity<?> crearComplejoDesdeWizard(
            @RequestBody CrearComplejoWizardRequest request,
            Authentication authentication) {
        log.info("POST /api/complejos/crear-wizard - Creando complejo '{}' vía Wizard", request.getNombre());
        try {
            Map<String, Object> resultado = complejoServicio.crearComplejoDesdeWizard(request, authentication);
            return ResponseEntity.status(HttpStatus.CREATED).body(resultado);
        } catch (IllegalArgumentException e) {
            log.warn("Error de validación en crear-wizard: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("Error inesperado en crear-wizard: ", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Error al crear el complejo: " + e.getMessage()));
        }
    }

    @PutMapping("/{id}/layout-3d")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER', 'CLUB_STAFF')")
    public ResponseEntity<?> actualizarLayout3d(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        String layoutJson = body.get("layout3dJson");
        log.info("PUT /api/complejos/{}/layout-3d por {}", id, authentication.getName());
        try {
            Complejo actualizado = complejoServicio.actualizarLayout3d(id, layoutJson, authentication.getName());
            return ResponseEntity.ok(Map.of(
                    "message", "Distribución 3D guardada exitosamente en el servidor",
                    "layout3dJson", actualizado.getLayout3dJson() != null ? actualizado.getLayout3dJson() : ""
            ));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{id}/config-operativa")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> actualizarConfigOperativa(
            @PathVariable Long id,
            @RequestBody Map<String, Object> payload,
            Authentication authentication) {
        try {
            Complejo actualizado = complejoServicio.actualizarConfigOperativa(id, payload, authentication.getName());
            return ResponseEntity.ok(new ComplejoResponseDTO(actualizado));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{id}/empleados")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> listarEmpleados(@PathVariable Long id, Authentication authentication) {
        try {
            return ResponseEntity.ok(complejoServicio.listarEmpleadosComplejo(id, authentication.getName()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{id}/empleados")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> asignarOCrearEmpleado(
            @PathVariable Long id,
            @RequestBody Map<String, String> payload,
            Authentication authentication) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(complejoServicio.asignarOCrearEmpleado(id, payload, authentication.getName()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}/empleados/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMPLEX_OWNER')")
    public ResponseEntity<?> desvincularEmpleado(
            @PathVariable Long id,
            @PathVariable Long userId,
            Authentication authentication) {
        try {
            complejoServicio.desvincularEmpleado(id, userId, authentication.getName());
            return ResponseEntity.noContent().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
