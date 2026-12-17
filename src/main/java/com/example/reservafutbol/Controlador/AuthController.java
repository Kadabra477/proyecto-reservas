package com.example.reservafutbol.Controlador;

import com.example.reservafutbol.Configuracion.JWTUtil;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.Role;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.RoleRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import com.example.reservafutbol.Servicio.EmailService;
import com.example.reservafutbol.Servicio.LoginRateLimiterService;
import com.example.reservafutbol.Servicio.UsuarioServicio;
import com.example.reservafutbol.payload.request.LoginRequest;
import com.example.reservafutbol.payload.request.PasswordResetRequest;
import com.example.reservafutbol.payload.request.RegisterRequest;
import com.example.reservafutbol.payload.response.JwtResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ConcurrentHashMap;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.GrantedAuthority;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    UsuarioRepositorio usuarioRepositorio;

    @Autowired
    RoleRepositorio roleRepositorio;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JWTUtil jwtUtil;

    @Autowired(required = false)
    EmailService emailService;

    @Autowired(required = false)
    UsuarioServicio usuarioServicio;

    @Autowired(required = false)
    LoginRateLimiterService loginRateLimiterService;

    // Almacenamiento en memoria para códigos 2FA temporales (Email -> Código OTP)
    private static final Map<String, String> twoFactorCodes = new ConcurrentHashMap<>();

    @PostMapping("/login")
    public ResponseEntity<?> authenticateUser(@RequestBody LoginRequest loginRequest, HttpServletRequest request) {
        String email = loginRequest.getUsername() != null ? loginRequest.getUsername().trim().toLowerCase() : "";
        log.info("POST /api/auth/login - Intento de login para: {}", email);

        // ─── PROTECCIÓN CONTRA ATAQUES DE FUERZA BRUTA (RATE LIMITING) ───
        String clientIp = "127.0.0.1";
        if (request != null) {
            String forwarded = request.getHeader("X-Forwarded-For");
            clientIp = (forwarded != null && !forwarded.isBlank())
                    ? forwarded.split(",")[0].trim()
                    : request.getRemoteAddr();
        }

        if (loginRateLimiterService != null && loginRateLimiterService.isBlocked(clientIp)) {
            long remainingSeconds = loginRateLimiterService.getRemainingLockoutSeconds(clientIp);
            long minutes = Math.max(1, (remainingSeconds + 59) / 60);
            log.warn("Login rechazado por Rate Limiting para IP {}. Minutos restantes: {}", clientIp, minutes);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
                "code", "TOO_MANY_ATTEMPTS",
                "message", "Demasiados intentos fallidos. Por seguridad, tu acceso está suspendido por " + minutes + " minutos."
            ));
        }

        if (email.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                "code", "EMPTY_EMAIL",
                "message", "El correo electrónico es obligatorio."
            ));
        }

        if (loginRequest.getPassword() == null || loginRequest.getPassword().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                "code", "EMPTY_PASSWORD",
                "message", "La contraseña es obligatoria."
            ));
        }

        // 1. Verificar si la cuenta existe en la base de datos
        Optional<User> userOpt = usuarioRepositorio.findByUsername(email);
        if (userOpt.isEmpty()) {
            if (loginRateLimiterService != null) loginRateLimiterService.recordFailedAttempt(clientIp);
            log.warn("Login fallido: Usuario '{}' no encontrado.", email);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "code", "INVALID_CREDENTIALS",
                "message", "Correo electrónico o contraseña inválidos."
            ));
        }

        User userFound = userOpt.get();

        // 2. Verificar si la cuenta está suspendida o inactiva
        if (!userFound.isEnabled()) {
            log.warn("Login fallido para {}: cuenta no activada o suspendida.", email);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "code", "ACCOUNT_SUSPENDED",
                "message", "Cuenta suspendida o inactiva."
            ));
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, loginRequest.getPassword()));

            SecurityContextHolder.getContext().setAuthentication(authentication);
            String jwt = jwtUtil.generateJwtToken(authentication);

            User userDetails = (User) authentication.getPrincipal();

            List<String> roles = userDetails.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toList());

            String mainRole = "USER";
            if (roles.contains(ERole.ROLE_ADMIN.name())) {
                mainRole = ERole.ROLE_ADMIN.name().replace("ROLE_", "");
            } else if (roles.contains(ERole.ROLE_COMPLEX_OWNER.name())) {
                mainRole = ERole.ROLE_COMPLEX_OWNER.name().replace("ROLE_", "");
            } else if (roles.contains(ERole.ROLE_CLUB_STAFF.name())) {
                mainRole = ERole.ROLE_CLUB_STAFF.name().replace("ROLE_", "");
            }

            if ("complejo".equalsIgnoreCase(loginRequest.getTipoCuenta())
                    && !roles.contains(ERole.ROLE_ADMIN.name())
                    && !roles.contains(ERole.ROLE_COMPLEX_OWNER.name())
                    && !roles.contains(ERole.ROLE_CLUB_STAFF.name())) {
                SecurityContextHolder.clearContext();
                if (loginRateLimiterService != null) loginRateLimiterService.recordFailedAttempt(clientIp);
                log.warn("Intento de login en pestaña complejo bloqueado sin revelar rol para {}", email);
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "code", "INVALID_CREDENTIALS",
                    "message", "Correo electrónico o contraseña inválidos."
                ));
            }

            log.info("Login exitoso para {}. Rol principal: {}. Todos los roles: {}", userDetails.getUsername(), mainRole, roles);

            if (loginRateLimiterService != null) {
                loginRateLimiterService.recordSuccessfulLogin(clientIp);
            }

            // Enviar alerta de seguridad por correo
            try {
                String userAgent = request != null ? request.getHeader("User-Agent") : "Navegador Web";
                emailService.sendLoginAlertEmail(userDetails.getUsername(), userDetails.getNombreCompleto(), clientIp, userAgent);
            } catch (Exception ex) {
                log.warn("No se pudo despachar alerta de login por email: {}", ex.getMessage());
            }

            return ResponseEntity.ok(new JwtResponse(jwt,
                    userDetails.getId(),
                    userDetails.getUsername(),
                    userDetails.getNombreCompleto(),
                    mainRole,
                    roles));
        } catch (org.springframework.security.core.AuthenticationException e) {
            if (loginRateLimiterService != null) loginRateLimiterService.recordFailedAttempt(clientIp);
            log.warn("Contraseña incorrecta para {}: {}", email, e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "code", "INVALID_CREDENTIALS",
                "message", "Correo electrónico o contraseña inválidos."
            ));
        } catch (Exception e) {
            log.error("Error inesperado durante el login para {}: {}", email, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "code", "INTERNAL_ERROR",
                "message", "Error interno al intentar iniciar sesión. Por favor, intentá nuevamente."
            ));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@RequestBody RegisterRequest signUpRequest) {
        String cleanEmail = signUpRequest.getEmail() != null ? signUpRequest.getEmail().trim().toLowerCase() : "";
        String cleanNombre = signUpRequest.getNombreCompleto() != null ? signUpRequest.getNombreCompleto().trim() : "";
        String password = signUpRequest.getPassword();

        log.info("POST /api/auth/register - Intento de registro para email: {}", cleanEmail);

        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return ResponseEntity.badRequest().body(Map.of(
                "code", "INVALID_EMAIL",
                "message", "Ingresá un correo electrónico válido (ej: usuario@dondejuego.tech)."
            ));
        }

        if (cleanNombre.length() < 3) {
            return ResponseEntity.badRequest().body(Map.of(
                "code", "INVALID_NAME",
                "message", "El nombre completo debe tener al menos 3 caracteres."
            ));
        }

        if (password == null || password.length() < 6) {
            return ResponseEntity.badRequest().body(Map.of(
                "code", "WEAK_PASSWORD",
                "message", "La contraseña debe tener al menos 6 caracteres."
            ));
        }

        if (usuarioRepositorio.existsByUsername(cleanEmail)) {
            log.warn("Registro fallido: Email '{}' ya está en uso.", cleanEmail);
            return ResponseEntity.badRequest().body(Map.of(
                "code", "EMAIL_ALREADY_EXISTS",
                "message", "Ya existe una cuenta registrada con el correo " + cleanEmail + ". Probá iniciando sesión o recuperando tu contraseña."
            ));
        }

        User nuevoUsuario = new User(
                cleanEmail,
                encoder.encode(password),
                cleanNombre);
        if (signUpRequest.getTelefono() != null && !signUpRequest.getTelefono().isBlank()) {
            nuevoUsuario.setTelefono(signUpRequest.getTelefono().trim());
        }
        if (signUpRequest.getDni() != null && !signUpRequest.getDni().isBlank()) {
            nuevoUsuario.setDni(signUpRequest.getDni().trim());
        }
        if (signUpRequest.getPosicionHabitual() != null && !signUpRequest.getPosicionHabitual().isBlank()) {
            nuevoUsuario.setPosicionHabitual(signUpRequest.getPosicionHabitual().trim());
        }
        if (signUpRequest.getUbicacion() != null && !signUpRequest.getUbicacion().isBlank()) {
            nuevoUsuario.setUbicacion(signUpRequest.getUbicacion().trim());
        }
        if (signUpRequest.getEdad() != null) {
            nuevoUsuario.setEdad(signUpRequest.getEdad());
        }
        if (signUpRequest.getBio() != null && !signUpRequest.getBio().isBlank()) {
            nuevoUsuario.setBio(signUpRequest.getBio().trim());
        }

        Set<Role> roles = new HashSet<>();
        Role userRole = roleRepositorio.findByName(ERole.ROLE_USER)
                .orElseGet(() -> roleRepositorio.save(new Role(ERole.ROLE_USER)));
        roles.add(userRole);

        boolean isOwner = signUpRequest.getRol() != null && 
                (signUpRequest.getRol().contains("COMPLEX_OWNER") || signUpRequest.getRol().contains("OWNER"));

        if (isOwner) {
            Role ownerRole = roleRepositorio.findByName(ERole.ROLE_COMPLEX_OWNER)
                    .orElseGet(() -> roleRepositorio.save(new Role(ERole.ROLE_COMPLEX_OWNER)));
            roles.add(ownerRole);
        }

        nuevoUsuario.setRoles(roles);
        try {
            User saved = usuarioServicio.registerNewUser(nuevoUsuario);
            if (isOwner) {
                Set<ERole> desired = new HashSet<>();
                desired.add(ERole.ROLE_USER);
                desired.add(ERole.ROLE_COMPLEX_OWNER);
                usuarioServicio.updateUserRoles(saved.getId(), desired);
                saved = usuarioServicio.findById(saved.getId()).orElse(saved);
            }
            log.info("Usuario '{}' registrado exitosamente como {}", cleanEmail, isOwner ? "COMPLEX_OWNER" : "USER");

            // Enviar email de bienvenida
            try {
                emailService.sendWelcomeEmail(saved.getUsername(), saved.getNombreCompleto(), isOwner ? "COMPLEX_OWNER" : "USER");
            } catch (Exception ex) {
                log.warn("No se pudo despachar email de bienvenida: {}", ex.getMessage());
            }

            String token = jwtUtil.generateTokenFromUser(saved);
            String mainRole = isOwner ? "COMPLEX_OWNER" : "USER";
            List<String> rolesList = isOwner ? List.of("ROLE_USER", "ROLE_COMPLEX_OWNER") : List.of("ROLE_USER");

            return ResponseEntity.ok(Map.of(
                    "token", token,
                    "id", saved.getId(),
                    "username", saved.getUsername(),
                    "nombreCompleto", saved.getNombreCompleto(),
                    "role", mainRole,
                    "roles", rolesList,
                    "message", "¡Cuenta creada exitosamente! Bienvenido a DondeJuego."
            ));
        } catch (Exception e) {
            log.error("Error durante el registro de usuario {}: {}", cleanEmail, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Error: No se pudo registrar el usuario. Intentá de nuevo más tarde."));
        }
    }

    // ─── ENDPOINTS DE VERIFICACIÓN 2FA (OTP) ───
    @PostMapping("/2fa/send")
    public ResponseEntity<?> sendTwoFactorCode(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        if (email == null || email.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Email obligatorio."));
        }
        int codeNum = (int) (100000 + Math.random() * 900000);
        String code = String.valueOf(codeNum);
        twoFactorCodes.put(email.trim().toLowerCase(), code);
        emailService.sendTwoFactorCodeEmail(email.trim().toLowerCase(), code);
        return ResponseEntity.ok(Map.of("message", "Código 2FA enviado al correo electrónico."));
    }

    @PostMapping("/2fa/verify")
    public ResponseEntity<?> verifyTwoFactorCode(@RequestBody Map<String, String> body) {
        String email = body.get("email") != null ? body.get("email").trim().toLowerCase() : "";
        String code = body.get("code") != null ? body.get("code").trim() : "";
        String stored = twoFactorCodes.get(email);
        if (stored != null && stored.equals(code)) {
            twoFactorCodes.remove(email);
            return ResponseEntity.ok(Map.of("valid", true, "message", "Código 2FA verificado correctamente."));
        }
        return ResponseEntity.badRequest().body(Map.of("valid", false, "message", "Código de seguridad incorrecto o expirado."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @RequestParam(value = "email", required = false) String emailParam,
            @RequestBody(required = false) Map<String, String> body) {
        String email = "";
        if (body != null && body.containsKey("email")) {
            email = body.get("email");
        } else if (emailParam != null) {
            email = emailParam;
        }

        if (email != null) {
            email = email.trim().toLowerCase();
        }

        if (email == null || email.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "El correo electrónico es obligatorio."));
        }

        log.info("POST /api/auth/forgot-password - Solicitud de reseteo de contraseña para email: {}", email);
        try {
            if (usuarioServicio != null) {
                usuarioServicio.createPasswordResetTokenForUser(email);
            }
            log.info("Link de reseteo de contraseña enviado a: {}", email);
            return ResponseEntity.ok(Map.of("message", "Si tu email está registrado, recibirás un enlace para restablecer tu contraseña."));
        } catch (UsernameNotFoundException e) {
            log.warn("Intento de reseteo de contraseña para email no registrado: {}", email);
            return ResponseEntity.ok(Map.of("message", "Si tu email está registrado, recibirás un enlace para restablecer tu contraseña."));
        } catch (Exception e) {
            log.error("Error al solicitar reseteo de contraseña para {}: {}", email, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Error al procesar la solicitud de reseteo de contraseña."));
        }
    }

    @PostMapping("/reset-password")
    public ResponseEntity<String> resetPassword(@RequestBody PasswordResetRequest request) {
        log.info("POST /api/auth/reset-password - Intentando restablecer contraseña con token.");
        try {
            Optional<User> userOptional = usuarioServicio.validatePasswordResetToken(request.getToken());
            if (userOptional.isEmpty()) {
                log.warn("Intento de reseteo de contraseña con token inválido o expirado.");
                return ResponseEntity.badRequest().body("Token de restablecimiento de contraseña inválido o expirado.");
            }
            User usuario = userOptional.get();
            usuarioServicio.updatePassword(usuario, encoder.encode(request.getNewPassword()));
            log.info("Contraseña restablecida exitosamente para usuario: {}", usuario.getUsername());
            return ResponseEntity.ok("Contraseña restablecida exitosamente.");
        } catch (Exception e) {
            log.error("Error al restablecer contraseña: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error interno al restablecer la contraseña.");
        }
    }

    @GetMapping("/validate-token")
    public ResponseEntity<String> validateJwtToken(@RequestHeader("Authorization") String authorizationHeader) {
        log.info("GET /api/auth/validate-token - Validando token JWT.");
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            log.warn("Intento de validación de token sin cabecera Authorization válida.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token no proporcionado.");
        }
        String token = authorizationHeader.substring(7);

        if (jwtUtil.validateJwtToken(token)) {
            log.info("Token JWT válido.");
            return ResponseEntity.ok("Token JWT válido.");
        } else {
            log.warn("Token JWT inválido o expirado.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token inválido o expirado.");
        }
    }

    public static class UpdateRolesRequest {
        private Set<String> roles;
        public Set<String> getRoles() {
            return roles;
        }
        public void setRoles(Set<String> roles) {
            this.roles = roles;
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/users/{userId}/roles")
    public ResponseEntity<?> updateUserRoles(@PathVariable Long userId, @RequestBody UpdateRolesRequest request) {
        log.info("PUT /api/auth/admin/users/{}/roles - Intentando actualizar roles para usuario ID: {}", userId, request.getRoles());
        try {
            Set<ERole> newRolesEnum = request.getRoles().stream()
                    .map(roleName -> {
                        try {
                            return ERole.valueOf(roleName);
                        } catch (IllegalArgumentException e) {
                            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rol inválido proporcionado: " + roleName);
                        }
                    })
                    .collect(Collectors.toSet());

            User updatedUser = usuarioServicio.updateUserRoles(userId, newRolesEnum);
            return ResponseEntity.ok("Roles de usuario " + updatedUser.getUsername() + " actualizados exitosamente a: " + updatedUser.getRoles().stream().map(r -> r.getName().name()).collect(Collectors.joining(", ")));
        } catch (IllegalArgumentException e) {
            log.warn("Error al actualizar roles para usuario {}: {}", userId, e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (UsernameNotFoundException e) {
            log.warn("Usuario no encontrado al actualizar roles para ID {}: {}", userId, e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Error: Usuario no encontrado.");
        } catch (ResponseStatusException e) {
            log.warn("Error de validación de rol al actualizar roles para usuario {}: {}", userId, e.getReason());
            return ResponseEntity.status(e.getStatusCode()).body(e.getReason());
        } catch (Exception e) {
            log.error("Error inesperado al actualizar roles para usuario ID {}: {}", userId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error interno al actualizar roles.");
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/users/{userId}/activate")
    public ResponseEntity<?> activateUserByAdmin(@PathVariable Long userId) {
        log.info("PUT /api/auth/admin/users/{}/activate - Solicitud de activación de usuario para ID: {}", userId, userId);
        try {
            boolean activated = usuarioServicio.activateUser(userId);
            if (activated) {
                log.info("Usuario con ID {} activado exitosamente por admin.", userId);
                return ResponseEntity.ok("Usuario activado exitosamente.");
            } else {
                log.warn("Fallo en la activación de usuario ID {}: no encontrado o ya activo.", userId);
                return ResponseEntity.badRequest().body("Error: Usuario no encontrado o ya activo.");
            }
        } catch (UsernameNotFoundException e) {
            log.warn("Usuario con ID {} no encontrado para activación por admin.", userId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Error: Usuario no encontrado.");
        } catch (Exception e) {
            log.error("Error inesperado al activar usuario ID {}: {}", userId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error interno al activar usuario.");
        }
    }

    private Optional<User> obtenerUsuarioAutenticado(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return Optional.empty();
        }
        return usuarioServicio.findByUsername(auth.getName());
    }
}
