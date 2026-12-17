package com.example.reservafutbol.Configuracion;

import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Servicio.UsuarioServicio;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.ResponseStatusException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Autowired
    private JWTUtil jwtUtil;

    @Autowired
    private UsuarioServicio usuarioServicio;

    @Value("${frontend.url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${backend.url:http://localhost:8080}")
    private String backendUrlBase;

    public SecurityConfig(JWTUtil jwtUtil, UsuarioServicio usuarioServicio) {
        this.jwtUtil = jwtUtil;
        this.usuarioServicio = usuarioServicio;
        log.info("SecurityConfig initialized with JWTUtil and UsuarioServicio.");
    }

    @Bean
    public JWTAuthenticationFilter authenticationJwtTokenFilter() {
        return new JWTAuthenticationFilter(jwtUtil, usuarioServicio);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(handler -> handler.authenticationEntryPoint((request, response, authException) -> {
                    log.warn("Acceso no autorizado a '{}': {}", request.getRequestURI(), authException.getMessage());
                    // Responder SIEMPRE con JSON 401 en endpoints de la API
                    String uri = request.getRequestURI();
                    String accept = request.getHeader("Accept");
                    if (uri.startsWith("/api/") || (accept != null && accept.contains("application/json"))) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write("{\"status\": 401, \"error\": \"Unauthorized\", \"message\": \"" + authException.getMessage() + "\"}");
                    } else {
                        response.sendRedirect(frontendUrl + "/login?unauthorized=true");
                    }
                }))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/", "/index.html", "/static/**", "/uploads/**", "/favicon.ico", "/manifest.json",
                                "/logo192.png", "/logo512.png",
                                "/api/auth/**", "/oauth2/**", "/login/oauth2/code/google",
                                "/api/pagos/webhook", "/api/pagos/notification",
                                "/api/whatsapp/webhook",
                                "/error", "/error-404"
                        ).permitAll()

                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        .requestMatchers(HttpMethod.GET, "/api/complejos", "/api/complejos/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/canchas", "/api/canchas/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/torneos", "/api/torneos/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/torneos/*/equipos").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/cupones/validar").permitAll()
                        .requestMatchers("/api/cupones/**").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers(HttpMethod.POST, "/api/lista-espera").authenticated()
                        .requestMatchers("/api/lista-espera/mis-alertas").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/lista-espera/**").authenticated()
                        .requestMatchers("/api/lista-espera/complejo/**").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/creditos/complejo/*/otorgar").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/creditos/**").authenticated()
                        .requestMatchers("/api/caja-turnos/**").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/partidos-comunitarios", "/api/partidos-comunitarios/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/partidos-comunitarios/**").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/partidos-comunitarios/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/reservas/disponibilidad-por-tipo", "/api/reservas/grilla", "/api/reservas/consulta-telefono").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/reservas/crear", "/api/reservas/{id}/comprobante-transferencia", "/api/pagos/crear-preferencia/**", "/api/pagos/cancelar-intento").authenticated()
                        .requestMatchers("/api/complejos/*/empleados", "/api/complejos/*/empleados/**").hasAnyRole("ADMIN", "COMPLEX_OWNER")
                        .requestMatchers("/api/whatsapp/**").hasAnyRole("ADMIN", "COMPLEX_OWNER")
                        .requestMatchers(HttpMethod.POST, "/api/complejos/crear-wizard").permitAll()
                        .requestMatchers("/api/turnos-fijos/**").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/cantina/**").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")

                        .requestMatchers("/api/complejos/mis-complejos").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers(HttpMethod.POST, "/api/complejos").hasAnyRole("ADMIN", "COMPLEX_OWNER")
                        .requestMatchers(HttpMethod.PUT, "/api/complejos/**").hasAnyRole("ADMIN", "COMPLEX_OWNER")
                        .requestMatchers(HttpMethod.DELETE, "/api/complejos/**").hasRole("ADMIN")

                        .requestMatchers("/api/reservas/usuario").authenticated()

                        .requestMatchers("/api/reservas/admin/todas").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/{id}").authenticated()
                        .requestMatchers("/api/reservas/{id}/pdf-comprobante").authenticated()
                        .requestMatchers("/api/reservas/{id}/aprobar-transferencia").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/{id}/rechazar-transferencia").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/{id}/registrar-cobro-caja").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/{id}/confirmar").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/{id}/marcar-pagada").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/{id}/equipos").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers("/api/reservas/suspender-por-lluvia").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers(HttpMethod.DELETE, "/api/reservas/{id}").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/reservas/complejo/**").hasAnyRole("ADMIN", "COMPLEX_OWNER", "CLUB_STAFF")

                        .requestMatchers("/api/users/me").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/users/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/users/me/profile-picture").authenticated()
                        .requestMatchers("/api/users/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/users").hasRole("ADMIN")
                        .requestMatchers("/api/users/**").hasRole("ADMIN")

                        .requestMatchers("/api/estadisticas/admin").hasAnyRole("ADMIN", "COMPLEX_OWNER")

                        .anyRequest().authenticated()
                )
                .addFilterBefore(authenticationJwtTokenFilter(), UsernamePasswordAuthenticationFilter.class)
                .oauth2Login(oauth2 -> oauth2
                        .successHandler(oAuth2AuthenticationSuccessHandler())
                        .failureHandler((request, response, exception) -> {
                            log.error("OAuth2 authentication failure: {}", exception.getMessage());
                            response.sendRedirect(frontendUrl + "/login?error=oauth_failed");
                        })
                );

        log.info("SecurityFilterChain configured successfully.");
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "http://*.localhost:*",
                "http://192.168.*:*",
                "http://10.*:*",
                "https://dondejuego.tech",
                "https://*.dondejuego.tech",
                "http://dondejuego.tech",
                "http://*.dondejuego.tech",
                frontendUrl != null ? frontendUrl : "http://localhost:3000",
                backendUrlBase != null ? backendUrlBase : "http://localhost:8080"
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With", "Origin", "Access-Control-Request-Method", "Access-Control-Request-Headers"));
        config.setExposedHeaders(List.of("Authorization", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public AuthenticationManager authenticationManager(UsuarioServicio usuarioServicio, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(usuarioServicio);
        provider.setPasswordEncoder(passwordEncoder);
        log.info("DaoAuthenticationProvider configured.");
        return new ProviderManager(provider);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationSuccessHandler oAuth2AuthenticationSuccessHandler() {
        return (request, response, authentication) -> {
            log.info("OAuth2 authentication success handler triggered.");

            PasswordEncoder localPasswordEncoder = new BCryptPasswordEncoder();

            if (authentication.getPrincipal() instanceof DefaultOAuth2User oauthUser) {
                String email = oauthUser.getAttribute("email");
                String nombreCompleto = oauthUser.getAttribute("name");

                if (email == null || email.isBlank()) {
                    log.error("OAuth2 user email is null or blank");
                    response.sendRedirect(frontendUrl + "/login?error=email_null");
                    return;
                }

                try {
                    Optional<User> userOptional = usuarioServicio.findByUsername(email);
                    User user;

                    if (userOptional.isPresent()) {
                        user = userOptional.get();
                        log.info("Usuario de Google ya existe: {}. Generando token.", email);
                    } else {
                        log.info("Usuario de Google no encontrado: {}. Registrando nuevo usuario.", email);
                        user = new User();
                        user.setUsername(email);
                        user.setNombreCompleto(nombreCompleto != null ? nombreCompleto : email);
                        user.setPassword(localPasswordEncoder.encode(java.util.UUID.randomUUID().toString()));
                        user.setEnabled(true);
                        user.setCompletoPerfil(true);
                        user = usuarioServicio.registerOAuth2User(user);
                        log.info("Nuevo usuario de Google registrado con éxito: {}", user.getUsername());
                    }

                    List<String> rolesList = user.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .collect(Collectors.toList());

                    String mainRole = "USER";
                    if (rolesList.contains(ERole.ROLE_ADMIN.name())) {
                        mainRole = ERole.ROLE_ADMIN.name().replace("ROLE_", "");
                    } else if (rolesList.contains(ERole.ROLE_COMPLEX_OWNER.name())) {
                        mainRole = ERole.ROLE_COMPLEX_OWNER.name().replace("ROLE_", "");
                    } else if (rolesList.contains(ERole.ROLE_CLUB_STAFF.name())) {
                        mainRole = ERole.ROLE_CLUB_STAFF.name().replace("ROLE_", "");
                    }

                    String token = jwtUtil.generateTokenFromUser(user);

                    String targetUrl = frontendUrl + "/oauth2/redirect?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);

                    targetUrl += "&name=" + URLEncoder.encode(user.getNombreCompleto(), StandardCharsets.UTF_8);
                    targetUrl += "&username=" + URLEncoder.encode(user.getUsername(), StandardCharsets.UTF_8);
                    targetUrl += "&role=" + URLEncoder.encode(mainRole, StandardCharsets.UTF_8);
                    targetUrl += "&userId=" + URLEncoder.encode(String.valueOf(user.getId()), StandardCharsets.UTF_8);

                    log.info("Redirecting OAuth2 user to frontend URL: {}", targetUrl);
                    response.sendRedirect(targetUrl);
                } catch (Exception e) {
                    log.error("Error generating JWT or redirecting: {}", e.getMessage(), e);
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno al procesar el inicio de sesión con Google.", e);
                }
            } else {
                log.warn("OAuth2 principal is not DefaultOAuth2User: {}", authentication.getPrincipal().getClass());
                response.sendRedirect(frontendUrl + "/login?error=principal_invalido");
            }
        };
    }
}
