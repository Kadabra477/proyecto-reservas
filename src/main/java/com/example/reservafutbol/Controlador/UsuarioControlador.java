package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.DTO.PerfilDTO;
import com.example.reservafutbol.Modelo.ERole; // Mantenido si se usa en otras partes
import com.example.reservafutbol.Modelo.Role; // Mantenido si se usa en otras partes
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.AvisoPartidoRepositorio;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.CreditoJugadorRepositorio;
import com.example.reservafutbol.Repositorio.CuponDescuentoRepositorio;
import com.example.reservafutbol.Repositorio.EquipoTorneoRepositorio;
import com.example.reservafutbol.Repositorio.ListaEsperaRepositorio;
import com.example.reservafutbol.Repositorio.PartidoTorneoRepositorio;
import com.example.reservafutbol.Repositorio.ProductoCantinaRepositorio;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import com.example.reservafutbol.Repositorio.RoleRepositorio;
import com.example.reservafutbol.Repositorio.TorneoRepositorio;
import com.example.reservafutbol.Repositorio.TurnoCajaRepositorio;
import com.example.reservafutbol.Repositorio.TurnoFijoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import com.example.reservafutbol.Repositorio.VentaCantinaRepositorio;
import com.example.reservafutbol.Servicio.EmailService;
import com.example.reservafutbol.Servicio.S3StorageService;
import com.example.reservafutbol.Servicio.UsuarioServicio;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile; // Mantenido si se usa para otros uploads (ej. Complejo)
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/users")
public class UsuarioControlador {

    private static final Logger log = LoggerFactory.getLogger(UsuarioControlador.class);

    @Autowired
    private UsuarioServicio usuarioServicio;

    @Autowired
    private S3StorageService s3StorageService; // Inyectado porque lo usas en el controlador de Complejos

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private RoleRepositorio roleRepositorio;

    @Autowired(required = false)
    private ComplejoRepositorio complejoRepositorio;

    @Autowired(required = false)
    private ReservaRepositorio reservaRepositorio;

    @Autowired(required = false)
    private TurnoFijoRepositorio turnoFijoRepositorio;

    @Autowired(required = false)
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired(required = false)
    private AvisoPartidoRepositorio avisoPartidoRepositorio;

    @Autowired(required = false)
    private VentaCantinaRepositorio ventaCantinaRepositorio;

    @Autowired(required = false)
    private ProductoCantinaRepositorio productoCantinaRepositorio;

    @Autowired(required = false)
    private EquipoTorneoRepositorio equipoTorneoRepositorio;

    @Autowired(required = false)
    private TorneoRepositorio torneoRepositorio;

    @Autowired(required = false)
    private PartidoTorneoRepositorio partidoTorneoRepositorio;

    @Autowired(required = false)
    private CreditoJugadorRepositorio creditoJugadorRepositorio;

    @Autowired(required = false)
    private ListaEsperaRepositorio listaEsperaRepositorio;

    @Autowired(required = false)
    private CuponDescuentoRepositorio cuponDescuentoRepositorio;

    @Autowired(required = false)
    private TurnoCajaRepositorio turnoCajaRepositorio;

    @Value("${app.security.allow-db-reset:false}")
    private boolean allowDbReset;

    @GetMapping("/me")
    public ResponseEntity<?> obtenerPerfil(Authentication auth) {
        Optional<User> optUser = obtenerUsuarioAutenticado(auth);
        if (optUser.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Debe iniciar sesión.");
        }

        User user = optUser.get();
        List<String> roles = user.getAuthorities().stream()
                .map(item -> item.getAuthority())
                .collect(Collectors.toList());

        String nombre = "";
        String apellido = "";
        if (user.getNombreCompleto() != null && !user.getNombreCompleto().isBlank()) {
            String[] partesNombre = user.getNombreCompleto().trim().split("\\s+", 2);
            nombre = partesNombre[0];
            if (partesNombre.length > 1) {
                apellido = partesNombre[1];
            }
        }

        PerfilDTO perfilDTO = new PerfilDTO(
                user.getId(),
                user.getNombreCompleto(),
                nombre,
                apellido,
                user.getUbicacion(),
                user.getEdad(),
                user.getBio(),
                user.getUsername(),
                user.getTelefono(),
                user.getDni(),
                user.getPosicionHabitual(),
                user.getAvatarUrl(),
                roles
        );

        return ResponseEntity.ok(perfilDTO);
    }

    @PutMapping("/me")
    public ResponseEntity<?> actualizarPerfil(@RequestBody PerfilDTO perfilDTO, Authentication auth) {
        Optional<User> optUser = obtenerUsuarioAutenticado(auth);
        if (optUser.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Debe iniciar sesión.");
        }

        User user = optUser.get();
        usuarioServicio.updateUserProfile(
                user,
                perfilDTO.getNombreCompleto(),
                perfilDTO.getUbicacion(),
                perfilDTO.getEdad(),
                perfilDTO.getBio(),
                perfilDTO.getTelefono(),
                perfilDTO.getDni(),
                perfilDTO.getPosicionHabitual(),
                perfilDTO.getAvatarUrl()
        );

        return ResponseEntity.ok("Perfil actualizado correctamente.");
    }

    // ¡Endpoint 'subirFotoPerfil' ELIMINADO!

    // LISTAR TODOS LOS USUARIOS (Solo ADMIN) - Este está bien y es necesario
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<User>> getAllUsers() {
        log.info("GET /api/users - Obteniendo todos los usuarios (solo ADMIN).");
        List<User> users = usuarioServicio.findAllUsers();
        return ResponseEntity.ok(users);
    }
    // ACTIVAR CUENTA (Solo Admin)
    @PutMapping("/admin/users/{userId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> activateUser(@PathVariable Long userId) {
        log.info("PUT /api/users/admin/users/{}/activate - Activando usuario.", userId);
        boolean activated = usuarioServicio.activateUser(userId);
        if (activated) {
            return ResponseEntity.ok("Usuario " + userId + " activado exitosamente.");
        } else {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Error: Usuario con ID " + userId + " no encontrado.");
        }
    }

    @PutMapping("/admin/users/{userId}/toggle-status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> toggleUserStatus(@PathVariable Long userId) {
        log.info("PUT /api/users/admin/users/{}/toggle-status por admin.", userId);
        Optional<User> uOpt = usuarioServicio.findById(userId);
        if (uOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Usuario no encontrado"));
        }
        boolean nowEnabled = usuarioServicio.toggleUserStatus(userId);
        User u = uOpt.get();
        if (emailService != null) {
            try {
                emailService.sendAccountStatusNotification(u.getUsername(), u.getNombreCompleto(), nowEnabled);
            } catch (Exception ex) {
                log.warn("No se pudo notificar cambio de estado por email: {}", ex.getMessage());
            }
        }
        return ResponseEntity.ok(Map.of(
            "id", userId,
            "enabled", nowEnabled,
            "message", nowEnabled ? "Cuenta de usuario activada con éxito." : "Cuenta de usuario suspendida."
        ));
    }

    // 🆕 NUEVO ENDPOINT PARA ACTUALIZAR ROLES 🆕
    @PutMapping("/{userId}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateRoles(@PathVariable Long userId, @RequestBody List<String> roleNames) {
        log.info("PUT /api/users/{}/roles - Actualizando roles para el usuario.", userId);
        try {
            // Convertir la List<String> a un Set<ERole>
            Set<ERole> desiredRoles = roleNames.stream()
                    .map(ERole::valueOf)
                    .collect(Collectors.toSet());

            // Llamar al método del servicio con el tipo de dato correcto
            usuarioServicio.updateUserRoles(userId, desiredRoles);

            return ResponseEntity.ok("Roles actualizados exitosamente.");
        } catch (IllegalArgumentException e) {
            log.error("Error al actualizar roles: Rol inválido proporcionado", e);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (Exception e) {
            log.error("Error inesperado al actualizar roles:", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error al procesar la solicitud.");
        }
    }

    @PostMapping("/admin/reset-database")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<?> resetDatabase() {
        if (!allowDbReset) {
            log.warn("Intento de reset de base de datos denegado: app.security.allow-db-reset está deshabilitado.");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "status", "error",
                "message", "La función de restablecimiento de base de datos está desactivada en la configuración del servidor por seguridad."
            ));
        }

        log.warn("=== RESET DE BASE DE DATOS INICIADO POR ADMIN ===");
        if (creditoJugadorRepositorio != null) creditoJugadorRepositorio.deleteAll();
        if (listaEsperaRepositorio != null) listaEsperaRepositorio.deleteAll();
        if (cuponDescuentoRepositorio != null) cuponDescuentoRepositorio.deleteAll();
        if (turnoCajaRepositorio != null) turnoCajaRepositorio.deleteAll();
        if (partidoTorneoRepositorio != null) partidoTorneoRepositorio.deleteAll();
        if (avisoPartidoRepositorio != null) {
            avisoPartidoRepositorio.deleteAll();
        }
        if (ventaCantinaRepositorio != null) {
            ventaCantinaRepositorio.deleteAll();
        }
        if (productoCantinaRepositorio != null) {
            productoCantinaRepositorio.deleteAll();
        }
        if (equipoTorneoRepositorio != null) {
            equipoTorneoRepositorio.deleteAll();
        }
        if (torneoRepositorio != null) {
            torneoRepositorio.deleteAll();
        }
        if (reservaRepositorio != null) {
            reservaRepositorio.deleteAll();
            log.info("Todas las reservas eliminadas.");
        }
        if (turnoFijoRepositorio != null) {
            turnoFijoRepositorio.deleteAll();
            log.info("Todos los turnos fijos eliminados.");
        }
        if (complejoRepositorio != null) {
            complejoRepositorio.deleteAll();
            log.info("Todos los complejos eliminados.");
        }
        if (usuarioRepositorio != null) {
            List<User> allUsers = usuarioRepositorio.findAll();
            int eliminados = 0;
            for (User u : allUsers) {
                String uname = u.getUsername() != null ? u.getUsername().toLowerCase().trim() : "";
                if (!uname.equals("elalarguecomplejo@gmail.com") && !uname.contains("hernandimichele")) {
                    usuarioRepositorio.delete(u);
                    eliminados++;
                }
            }
            log.info("Usuarios de prueba eliminados: {}. Conservados: elalarguecomplejo@gmail.com y hernandimichele.", eliminados);
        }
        return ResponseEntity.ok(Map.of(
            "status", "success",
            "message", "Base de datos reseteada con éxito. Solo se conservaron la cuenta de admin y la cuenta de hernandimichele."
        ));
    }

    private Optional<User> obtenerUsuarioAutenticado(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return Optional.empty();
        }
        return usuarioServicio.findByUsername(auth.getName());
    }

}