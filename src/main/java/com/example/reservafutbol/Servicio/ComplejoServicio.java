package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import com.example.reservafutbol.payload.request.CrearComplejoRequest;
import com.example.reservafutbol.payload.request.CrearComplejoWizardRequest;
import com.example.reservafutbol.payload.response.ComplejoResponseDTO;
import com.example.reservafutbol.Configuracion.JWTUtil;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.Authentication;

@Service
public class ComplejoServicio {

    private static final Logger log = LoggerFactory.getLogger(ComplejoServicio.class);

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioServicio usuarioServicio;

    @Autowired
    private S3StorageService s3StorageService;

    @Autowired
    private JWTUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    public String generarSlug(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "complejo-" + UUID.randomUUID().toString().substring(0, 8);
        }
        String normalized = Normalizer.normalize(nombre, Normalizer.Form.NFD);
        Pattern pattern = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        String noAccents = pattern.matcher(normalized).replaceAll("");
        String baseSlug = noAccents.toLowerCase().trim()
                .replaceAll("[^a-z0-9\\s-]", "")
                .replaceAll("\\s+", "-")
                .replaceAll("-+", "-");

        if (baseSlug.isBlank()) {
            baseSlug = "complejo";
        }

        String candidate = baseSlug;
        int counter = 1;
        while (complejoRepositorio.existsBySlug(candidate)) {
            candidate = baseSlug + "-" + counter;
            counter++;
        }
        return candidate;
    }

    @Transactional
    public Complejo crearComplejo(Complejo complejo, String propietarioUsername) {
        log.info("Creando nuevo complejo (detallado): {} para propietario: {}", complejo.getNombre(), propietarioUsername);

        if (complejo.getNombre() == null || complejo.getNombre().isBlank()) {
            throw new IllegalArgumentException("El nombre del complejo es obligatorio.");
        }
        if (complejo.getSlug() == null || complejo.getSlug().isBlank()) {
            complejo.setSlug(generarSlug(complejo.getNombre()));
        }
        if (complejo.getHorarioApertura() == null) complejo.setHorarioApertura(LocalTime.of(8, 0));
        if (complejo.getHorarioCierre() == null) complejo.setHorarioCierre(LocalTime.of(22, 0));
        if (complejo.getActivo() == null) complejo.setActivo(true);
        if (complejo.getDuracionTurnoMinutos() == null) complejo.setDuracionTurnoMinutos(60);
        if (complejo.getColorPrimario() == null) complejo.setColorPrimario("#16a34a");
        if (complejo.getTipoDeporte() == null) complejo.setTipoDeporte("FUTBOL");

        User propietario = usuarioServicio.findByUsername(propietarioUsername)
                .orElseThrow(() -> new IllegalArgumentException("Propietario no encontrado con username: " + propietarioUsername));
        complejo.setPropietario(propietario);

        if (complejo.getCanchaCounts() == null) complejo.setCanchaCounts(new HashMap<>());
        if (complejo.getCanchaPrices() == null) complejo.setCanchaPrices(new HashMap<>());
        if (complejo.getCanchaPricesPico() == null) complejo.setCanchaPricesPico(new HashMap<>());
        if (complejo.getCanchaSurfaces() == null) complejo.setCanchaSurfaces(new HashMap<>());
        if (complejo.getCanchaIluminacion() == null) complejo.setCanchaIluminacion(new HashMap<>());
        if (complejo.getCanchaTecho() == null) complejo.setCanchaTecho(new HashMap<>());

        return complejoRepositorio.save(complejo);
    }

    @Transactional
    public Complejo crearComplejoParaAdmin(String nombreComplejo, String slug, String propietarioUsername,
                                           String descripcion, String descripcionCorta, String tipoDeporte,
                                           String colorPrimario, Boolean activo, Integer duracionTurnoMinutos,
                                           String ubicacion, String telefono,
                                           MultipartFile coverPhoto, MultipartFile[] carouselPhotos,
                                           LocalTime horarioApertura, LocalTime horarioCierre,
                                           Map<String, Integer> canchaCounts,
                                           Map<String, Double> canchaPrices,
                                           Map<String, String> canchaSurfaces,
                                           Map<String, Boolean> canchaIluminacion,
                                           Map<String, Boolean> canchaTecho) throws IOException {
        log.info("ADMIN creando complejo '{}' para propietario '{}'", nombreComplejo, propietarioUsername);

        if (nombreComplejo == null || nombreComplejo.isBlank()) {
            throw new IllegalArgumentException("El nombre del complejo es obligatorio.");
        }
        if (complejoRepositorio.findByNombre(nombreComplejo).isPresent()) {
            throw new IllegalArgumentException("Ya existe un complejo con el nombre: " + nombreComplejo);
        }

        User propietario = usuarioServicio.findByUsername(propietarioUsername)
                .orElseThrow(() -> new IllegalArgumentException("Propietario no encontrado con username: " + propietarioUsername));

        Set<ERole> desiredRoles = new HashSet<>();
        desiredRoles.add(ERole.ROLE_USER);
        desiredRoles.add(ERole.ROLE_COMPLEX_OWNER);
        usuarioServicio.updateUserRoles(propietario.getId(), desiredRoles);

        Complejo nuevoComplejo = new Complejo();
        nuevoComplejo.setNombre(nombreComplejo);
        nuevoComplejo.setPropietario(propietario);

        if (slug == null || slug.isBlank()) {
            nuevoComplejo.setSlug(generarSlug(nombreComplejo));
        } else {
            if (complejoRepositorio.existsBySlug(slug)) {
                throw new IllegalArgumentException("El slug '" + slug + "' ya está en uso.");
            }
            nuevoComplejo.setSlug(slug);
        }

        nuevoComplejo.setDescripcion(descripcion);
        nuevoComplejo.setDescripcionCorta(descripcionCorta);
        nuevoComplejo.setTipoDeporte(tipoDeporte != null ? tipoDeporte : "FUTBOL");
        nuevoComplejo.setColorPrimario(colorPrimario != null ? colorPrimario : "#16a34a");
        nuevoComplejo.setActivo(activo != null ? activo : true);
        nuevoComplejo.setDuracionTurnoMinutos(duracionTurnoMinutos != null ? duracionTurnoMinutos : 60);

        nuevoComplejo.setUbicacion(ubicacion);
        nuevoComplejo.setTelefono(telefono);

        Map<String, String> fotoUrlsPorResolucion = new HashMap<>();

        if (coverPhoto != null && !coverPhoto.isEmpty()) {
            Map<String, String> coverPhotoUrls = s3StorageService.uploadImageWithResolutions(coverPhoto, "cover/");
            fotoUrlsPorResolucion.putAll(coverPhotoUrls);
        }

        if (carouselPhotos != null && carouselPhotos.length > 0) {
            List<Map<String, String>> uploadedCarouselImages = s3StorageService.uploadMultipleImagesWithResolutions(carouselPhotos, "carousel/");
            uploadedCarouselImages.forEach(imgMap -> {
                fotoUrlsPorResolucion.put("carousel_" + UUID.randomUUID().toString(), imgMap.get("original"));
            });
        }
        nuevoComplejo.setFotoUrlsPorResolucion(fotoUrlsPorResolucion);

        nuevoComplejo.setHorarioApertura(horarioApertura != null ? horarioApertura : LocalTime.of(8, 0));
        nuevoComplejo.setHorarioCierre(horarioCierre != null ? horarioCierre : LocalTime.of(22, 0));

        nuevoComplejo.setCanchaCounts(canchaCounts != null ? new HashMap<>(canchaCounts) : new HashMap<>());
        nuevoComplejo.setCanchaPrices(canchaPrices != null ? new HashMap<>(canchaPrices) : new HashMap<>());
        nuevoComplejo.setCanchaSurfaces(canchaSurfaces != null ? new HashMap<>(canchaSurfaces) : new HashMap<>());
        nuevoComplejo.setCanchaIluminacion(canchaIluminacion != null ? new HashMap<>(canchaIluminacion) : new HashMap<>());
        nuevoComplejo.setCanchaTecho(canchaTecho != null ? new HashMap<>(canchaTecho) : new HashMap<>());

        return complejoRepositorio.save(nuevoComplejo);
    }

    // Sobrecarga para mantener retrocompatibilidad
    @Transactional
    public Complejo crearComplejoParaAdmin(String nombreComplejo, String propietarioUsername,
                                           String descripcion, String ubicacion, String telefono,
                                           MultipartFile coverPhoto, MultipartFile[] carouselPhotos,
                                           LocalTime horarioApertura, LocalTime horarioCierre,
                                           Map<String, Integer> canchaCounts,
                                           Map<String, Double> canchaPrices,
                                           Map<String, String> canchaSurfaces,
                                           Map<String, Boolean> canchaIluminacion,
                                           Map<String, Boolean> canchaTecho) throws IOException {
        return crearComplejoParaAdmin(
                nombreComplejo, null, propietarioUsername,
                descripcion, null, "FUTBOL",
                "#16a34a", true, 60,
                ubicacion, telefono,
                coverPhoto, carouselPhotos,
                horarioApertura, horarioCierre,
                canchaCounts, canchaPrices, canchaSurfaces, canchaIluminacion, canchaTecho
        );
    }

    @Transactional
    public Complejo crearComplejoDesdeRequest(CrearComplejoRequest request,
                                              MultipartFile coverPhoto,
                                              MultipartFile[] carouselPhotos) throws IOException {
        log.info("ADMIN creando complejo '{}' para propietario '{}'", request.getNombre(), request.getPropietarioUsername());

        if (request.getNombre() == null || request.getNombre().isBlank()) {
            throw new IllegalArgumentException("El nombre del complejo es obligatorio.");
        }
        if (complejoRepositorio.findByNombre(request.getNombre()).isPresent()) {
            throw new IllegalArgumentException("Ya existe un complejo con el nombre: " + request.getNombre());
        }

        User propietario = usuarioServicio.findByUsername(request.getPropietarioUsername())
                .orElseThrow(() -> new IllegalArgumentException("Propietario no encontrado con username: " + request.getPropietarioUsername()));

        Set<ERole> desiredRoles = new HashSet<>();
        desiredRoles.add(ERole.ROLE_USER);
        desiredRoles.add(ERole.ROLE_COMPLEX_OWNER);
        usuarioServicio.updateUserRoles(propietario.getId(), desiredRoles);

        Complejo nuevoComplejo = new Complejo();
        nuevoComplejo.setNombre(request.getNombre());
        nuevoComplejo.setPropietario(propietario);

        if (request.getSlug() == null || request.getSlug().isBlank()) {
            nuevoComplejo.setSlug(generarSlug(request.getNombre()));
        } else {
            if (complejoRepositorio.existsBySlug(request.getSlug())) {
                throw new IllegalArgumentException("El slug '" + request.getSlug() + "' ya está en uso.");
            }
            nuevoComplejo.setSlug(request.getSlug());
        }

        nuevoComplejo.setDescripcion(request.getDescripcion());
        nuevoComplejo.setDescripcionCorta(request.getDescripcionCorta());
        nuevoComplejo.setTipoDeporte(request.getTipoDeporte() != null ? request.getTipoDeporte() : "FUTBOL");
        nuevoComplejo.setColorPrimario(request.getColorPrimario() != null ? request.getColorPrimario() : "#16a34a");
        nuevoComplejo.setActivo(request.getActivo() != null ? request.getActivo() : true);
        nuevoComplejo.setDuracionTurnoMinutos(request.getDuracionTurnoMinutos() != null ? request.getDuracionTurnoMinutos() : 60);

        nuevoComplejo.setUbicacion(request.getUbicacion());
        nuevoComplejo.setLatitud(request.getLatitud());
        nuevoComplejo.setLongitud(request.getLongitud());
        nuevoComplejo.setGoogleMapsUrl(request.getGoogleMapsUrl());
        sincronizarCoordsDesdeGoogleMapsUrl(nuevoComplejo, true);
        nuevoComplejo.setTelefono(request.getTelefono());
        if (request.getDescuentoHorarioVallePct() != null) {
            nuevoComplejo.setDescuentoHorarioVallePct(Math.max(0, Math.min(80, request.getDescuentoHorarioVallePct())));
        }
        nuevoComplejo.setHoraInicioValle(request.getHoraInicioValle());
        nuevoComplejo.setHoraFinValle(request.getHoraFinValle());
        nuevoComplejo.setAdicionalesPrecios(request.getAdicionalesPrecios() != null ? new HashMap<>(request.getAdicionalesPrecios()) : new HashMap<>());

        // Políticas de seña y cobro
        nuevoComplejo.setPorcentajeSena(request.getPorcentajeSena() != null ? request.getPorcentajeSena() : 50.0);
        nuevoComplejo.setPermiteSena(request.getPermiteSena() != null ? request.getPermiteSena() : true);
        nuevoComplejo.setPermitePagoTotal(request.getPermitePagoTotal() != null ? request.getPermitePagoTotal() : true);
        nuevoComplejo.setPermiteTransferencia(request.getPermiteTransferencia() != null ? request.getPermiteTransferencia() : true);
        nuevoComplejo.setPermiteEfectivo(request.getPermiteEfectivo() != null ? request.getPermiteEfectivo() : true);

        // Datos bancarios
        nuevoComplejo.setAliasBancario(request.getAliasBancario());
        nuevoComplejo.setCbuBancario(request.getCbuBancario());
        nuevoComplejo.setBancoNombre(request.getBancoNombre());
        nuevoComplejo.setTitularCuenta(request.getTitularCuenta());
        nuevoComplejo.setCuitTitular(request.getCuitTitular());

        Map<String, String> fotoUrlsPorResolucion = new HashMap<>();

        if (coverPhoto != null && !coverPhoto.isEmpty()) {
            Map<String, String> coverPhotoUrls = s3StorageService.uploadImageWithResolutions(coverPhoto, "cover/");
            fotoUrlsPorResolucion.putAll(coverPhotoUrls);
        }

        if (carouselPhotos != null && carouselPhotos.length > 0) {
            List<Map<String, String>> uploadedCarouselImages = s3StorageService.uploadMultipleImagesWithResolutions(carouselPhotos, "carousel/");
            uploadedCarouselImages.forEach(imgMap -> {
                fotoUrlsPorResolucion.put("carousel_" + UUID.randomUUID().toString(), imgMap.get("original"));
            });
        }
        nuevoComplejo.setFotoUrlsPorResolucion(fotoUrlsPorResolucion);

        nuevoComplejo.setHorarioApertura(request.getHorarioApertura() != null ? request.getHorarioApertura() : LocalTime.of(8, 0));
        nuevoComplejo.setHorarioCierre(request.getHorarioCierre() != null ? request.getHorarioCierre() : LocalTime.of(22, 0));

        nuevoComplejo.setCanchaCounts(request.getCanchaCounts() != null ? new HashMap<>(request.getCanchaCounts()) : new HashMap<>());
        nuevoComplejo.setCanchaPrices(request.getCanchaPrices() != null ? new HashMap<>(request.getCanchaPrices()) : new HashMap<>());
        nuevoComplejo.setCanchaDurations(normalizarMapaDuraciones(request.getCanchaDurations()));
        nuevoComplejo.setCanchaSurfaces(request.getCanchaSurfaces() != null ? new HashMap<>(request.getCanchaSurfaces()) : new HashMap<>());
        nuevoComplejo.setCanchaIluminacion(request.getCanchaIluminacion() != null ? new HashMap<>(request.getCanchaIluminacion()) : new HashMap<>());
        nuevoComplejo.setCanchaTecho(request.getCanchaTecho() != null ? new HashMap<>(request.getCanchaTecho()) : new HashMap<>());
        if (request.getDescripcion() != null && !request.getDescripcion().isBlank()) {
            nuevoComplejo.setDescripcion(request.getDescripcion().trim());
        }
        if (request.getServiciosIncluidos() != null) {
            nuevoComplejo.setServiciosIncluidos(limpiarServicios(request.getServiciosIncluidos()));
        }

        return complejoRepositorio.save(nuevoComplejo);
    }

    @Transactional
    public Map<String, Object> crearComplejoDesdeWizard(CrearComplejoWizardRequest request, Authentication authentication) {
        log.info("Iniciando creación de complejo desde Wizard: {}", request.getNombre());

        User propietario = null;

        // 1. Resolver Propietario mediante sesión autenticada o credenciales
        if (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName())) {
            String currentUsername = authentication.getName();
            propietario = usuarioServicio.findByUsername(currentUsername).orElse(null);
        }

        // Si no está autenticado previamente, autenticar o registrar con email y contraseña provistos en el wizard
        if (propietario == null) {
            String email = request.getEmail();
            String password = request.getPassword();

            if (email == null || email.isBlank()) {
                throw new IllegalArgumentException("Debe ingresar su correo electrónico para crear y vincular el complejo.");
            }
            if (password == null || password.length() < 6) {
                throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres.");
            }

            Optional<User> existingUserOpt = usuarioServicio.findByUsername(email);
            if (existingUserOpt.isPresent()) {
                User existing = existingUserOpt.get();
                if (!passwordEncoder.matches(password, existing.getPassword())) {
                    throw new IllegalArgumentException("El correo " + email + " ya está registrado. Por favor verificá la contraseña o iniciá sesión.");
                }
                propietario = existing;
            } else {
                String nombreProp = (request.getNombrePropietario() != null && !request.getNombrePropietario().isBlank())
                        ? request.getNombrePropietario()
                        : (request.getNombre() != null ? "Dueño de " + request.getNombre() : "Dueño Complejo");

                User nuevoUsuario = new User(email, passwordEncoder.encode(password), nombreProp);
                nuevoUsuario.setEnabled(true);
                nuevoUsuario = usuarioServicio.registerNewUser(nuevoUsuario);
                propietario = nuevoUsuario;
            }
        }

        // 2. Asignar rol COMPLEX_OWNER preservando ROLE_ADMIN si ya es administrador
        boolean yaEsAdmin = propietario.getRoles().stream()
                .anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        if (!yaEsAdmin) {
            Set<ERole> roles = new HashSet<>();
            roles.add(ERole.ROLE_USER);
            roles.add(ERole.ROLE_COMPLEX_OWNER);
            usuarioServicio.updateUserRoles(propietario.getId(), roles);
            propietario = usuarioServicio.findById(propietario.getId()).orElse(propietario);
        }

        // 3. Crear entidad Complejo
        String nombreComplejo = (request.getNombre() != null && !request.getNombre().isBlank())
                ? request.getNombre().trim()
                : "Mi Complejo Deportivo";

        Complejo nuevoComplejo = new Complejo();
        nuevoComplejo.setNombre(nombreComplejo);
        nuevoComplejo.setPropietario(propietario);

        // Slug personalizado o autogenerado
        String slug = request.getSlug();
        if (slug == null || slug.isBlank()) {
            slug = generarSlug(nombreComplejo);
        } else {
            slug = slug.toLowerCase().trim()
                    .replaceAll("[^a-z0-9-]", "-")
                    .replaceAll("-+", "-");
            if (complejoRepositorio.existsBySlug(slug)) {
                slug = generarSlug(slug);
            }
        }
        nuevoComplejo.setSlug(slug);

        nuevoComplejo.setUbicacion(request.getDireccion() != null && !request.getDireccion().isBlank()
                ? request.getDireccion()
                : "Dirección a definir");
        nuevoComplejo.setLatitud(request.getLatitud());
        nuevoComplejo.setLongitud(request.getLongitud());
        nuevoComplejo.setGoogleMapsUrl(request.getGoogleMapsUrl());
        sincronizarCoordsDesdeGoogleMapsUrl(nuevoComplejo, true);
        nuevoComplejo.setTelefono(request.getTelefono() != null && !request.getTelefono().isBlank()
                ? request.getTelefono()
                : "2634200763");

        // Horarios de apertura y cierre
        try {
            nuevoComplejo.setHorarioApertura(request.getHoraApertura() != null
                    ? LocalTime.parse(request.getHoraApertura())
                    : LocalTime.of(8, 0));
        } catch (Exception e) {
            nuevoComplejo.setHorarioApertura(LocalTime.of(8, 0));
        }

        try {
            nuevoComplejo.setHorarioCierre(request.getHoraCierre() != null
                    ? LocalTime.parse(request.getHoraCierre())
                    : LocalTime.of(23, 0));
        } catch (Exception e) {
            nuevoComplejo.setHorarioCierre(LocalTime.of(23, 0));
        }

        nuevoComplejo.setDuracionTurnoMinutos(request.getDuracionTurnoMinutos() != null ? request.getDuracionTurnoMinutos() : 60);
        nuevoComplejo.setPorcentajeSena(request.getPorcentajeSena() != null ? request.getPorcentajeSena() : 50.0);
        nuevoComplejo.setPermiteSena(request.getPermiteSena() != null ? request.getPermiteSena() : true);
        nuevoComplejo.setPermitePagoTotal(request.getPermitePagoTotal() != null ? request.getPermitePagoTotal() : true);
        nuevoComplejo.setPermiteTransferencia(request.getPermiteTransferencia() != null ? request.getPermiteTransferencia() : true);
        nuevoComplejo.setPermiteEfectivo(true);
        nuevoComplejo.setAliasBancario(request.getAliasBancario() != null && !request.getAliasBancario().isBlank()
                ? request.getAliasBancario()
                : "dondejuego." + slug);
        nuevoComplejo.setCbuBancario(request.getCbuBancario());

        nuevoComplejo.setColorPrimario("#7c3aed");
        nuevoComplejo.setActivo(true);

        // Determinar Tipo de Deporte real (no asumir PADEL si es de FÚTBOL)
        String tipoDep = request.getTipoDeporte();
        if (tipoDep == null || tipoDep.isBlank()) {
            boolean tieneFutbol = request.getCanchaCounts() != null && (
                    request.getCanchaCounts().getOrDefault("Fútbol 5", 0) > 0 ||
                    request.getCanchaCounts().getOrDefault("Fútbol 7", 0) > 0
            );
            boolean tienePadel = request.getCanchaCounts() != null && request.getCanchaCounts().getOrDefault("Pádel", 0) > 0;
            boolean tieneTenis = request.getCanchaCounts() != null && request.getCanchaCounts().getOrDefault("Tenis", 0) > 0;

            int cantDeportes = (tieneFutbol ? 1 : 0) + (tienePadel ? 1 : 0) + (tieneTenis ? 1 : 0);
            if (cantDeportes > 1) {
                tipoDep = "MULTIDEPORTE";
            } else if (tieneFutbol) {
                tipoDep = "FUTBOL";
            } else if (tieneTenis) {
                tipoDep = "TENIS";
            } else {
                tipoDep = "PADEL";
            }
        }
        nuevoComplejo.setTipoDeporte(tipoDep);

        if (request.getPortadaUrl() != null && !request.getPortadaUrl().isBlank()) {
            nuevoComplejo.setPortadaUrl(request.getPortadaUrl());
        }

        // Canchas maps
        nuevoComplejo.setCanchaCounts(request.getCanchaCounts() != null ? new HashMap<>(request.getCanchaCounts()) : new HashMap<>());
        nuevoComplejo.setCanchaPrices(request.getCanchaPrices() != null ? new HashMap<>(request.getCanchaPrices()) : new HashMap<>());
        Map<String, Integer> wizardDurations = normalizarMapaDuraciones(request.getCanchaDurations());
        if (wizardDurations.isEmpty() && !nuevoComplejo.getCanchaCounts().isEmpty()) {
            for (String tipoKey : nuevoComplejo.getCanchaCounts().keySet()) {
                String kNorm = tipoKey != null ? tipoKey.toLowerCase() : "";
                if (kNorm.contains("padel") || kNorm.contains("pádel")) {
                    wizardDurations.put(tipoKey, 90);
                } else {
                    wizardDurations.put(tipoKey, 60);
                }
            }
        }
        nuevoComplejo.setCanchaDurations(wizardDurations);
        nuevoComplejo.setCanchaPricesPico(request.getCanchaPricesPico() != null ? new HashMap<>(request.getCanchaPricesPico()) : new HashMap<>());
        if (request.getHoraInicioPico() != null && !request.getHoraInicioPico().isBlank()) {
            try { nuevoComplejo.setHoraInicioPico(LocalTime.parse(request.getHoraInicioPico())); } catch (Exception ignored) {}
        }
        if (request.getHoraFinPico() != null && !request.getHoraFinPico().isBlank()) {
            try { nuevoComplejo.setHoraFinPico(LocalTime.parse(request.getHoraFinPico())); } catch (Exception ignored) {}
        }
        nuevoComplejo.setCanchaSurfaces(request.getCanchaSurfaces() != null ? new HashMap<>(request.getCanchaSurfaces()) : new HashMap<>());
        nuevoComplejo.setCanchaIluminacion(request.getCanchaIluminacion() != null ? new HashMap<>(request.getCanchaIluminacion()) : new HashMap<>());
        nuevoComplejo.setCanchaTecho(request.getCanchaTecho() != null ? new HashMap<>(request.getCanchaTecho()) : new HashMap<>());
        if (request.getDescripcion() != null && !request.getDescripcion().isBlank()) {
            nuevoComplejo.setDescripcion(request.getDescripcion().trim());
        }
        if (request.getServiciosIncluidos() != null) {
            nuevoComplejo.setServiciosIncluidos(limpiarServicios(request.getServiciosIncluidos()));
        }

        Complejo guardado = complejoRepositorio.save(nuevoComplejo);
        log.info("Complejo guardado exitosamente desde Wizard con ID {} y slug {}", guardado.getId(), guardado.getSlug());

        // Generar JWT Token para el propietario
        String token = jwtUtil.generateTokenFromUser(propietario);
        String rolPrincipal = yaEsAdmin ? "ADMIN" : "COMPLEX_OWNER";

        Map<String, Object> response = new HashMap<>();
        response.put("token", token);
        response.put("usuario", Map.of(
                "id", propietario.getId(),
                "username", propietario.getUsername(),
                "nombreCompleto", propietario.getNombreCompleto(),
                "role", rolPrincipal
        ));
        response.put("complejo", new ComplejoResponseDTO(guardado));
        response.put("message", "¡Complejo creado exitosamente! Bienvenido a DondeJuego.");

        return response;
    }

    @Transactional(readOnly = true)
    public List<Complejo> listarTodosLosComplejos() {
        log.info("Listando todos los complejos.");
        return complejoRepositorio.findAll();
    }

    @Transactional(readOnly = true)
    public List<Complejo> listarComplejosActivos() {
        log.info("Listando complejos activos.");
        return complejoRepositorio.findByActivoTrue();
    }

    @Transactional(readOnly = true)
    public List<Complejo> listarComplejosPorDeporte(String tipoDeporte) {
        log.info("Listando complejos para deporte: {}", tipoDeporte);
        return complejoRepositorio.findByTipoDeporteAndActivoTrue(tipoDeporte);
    }

    @Transactional(readOnly = true)
    public Optional<Complejo> buscarComplejoPorSlug(String slug) {
        log.info("Buscando complejo por slug: {}", slug);
        return complejoRepositorio.findBySlug(slug);
    }

    /**
     * Verifica de forma centralizada si un usuario puede gestionar/operar un complejo.
     * ADMIN: acceso global; COMPLEX_OWNER: solo sus propios complejos;
     * CLUB_STAFF: solo su complejo asignado (complejoAsignadoId).
     */
    public boolean tienePermisoGestion(Complejo complejo, User usuario) {
        if (complejo == null || usuario == null) return false;
        boolean isAdmin = usuario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        if (isAdmin) return true;

        boolean isOwner = usuario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_COMPLEX_OWNER))
                && complejo.getPropietario() != null
                && complejo.getPropietario().getId().equals(usuario.getId());
        if (isOwner) return true;

        boolean isStaff = usuario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_CLUB_STAFF));
        if (isStaff) {
            return usuario.getComplejoAsignadoId() != null
                    && usuario.getComplejoAsignadoId().equals(complejo.getId());
        }
        return false;
    }

    public void verificarPermisoGestion(Complejo complejo, User usuario, String mensajeError) {
        if (!tienePermisoGestion(complejo, usuario)) {
            throw new SecurityException(mensajeError != null ? mensajeError : "Acceso denegado: No tenés permisos para gestionar este complejo.");
        }
    }

    @Transactional(readOnly = true)
    public List<Complejo> listarComplejosPorPropietario(String propietarioUsername) {
        log.info("Listando complejos para propietario/operario: {}.", propietarioUsername);
        User usuario = usuarioServicio.findByUsername(propietarioUsername)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + propietarioUsername));

        boolean isAdmin = usuario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        if (isAdmin) {
            return complejoRepositorio.findAll();
        }

        List<Complejo> complejos = complejoRepositorio.findByPropietario(usuario);
        if (!complejos.isEmpty()) {
            return complejos;
        }

        boolean isStaff = usuario.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_CLUB_STAFF));
        if (isStaff && usuario.getComplejoAsignadoId() != null) {
            return complejoRepositorio.findById(usuario.getComplejoAsignadoId())
                    .map(List::of)
                    .orElse(Collections.emptyList());
        }
        return Collections.emptyList();
    }

    @Transactional(readOnly = true)
    public Optional<Complejo> buscarComplejoPorId(Long id) {
        log.info("Buscando complejo por ID: {}.", id);
        return complejoRepositorio.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Complejo> buscarComplejoPorIdWithPropietario(Long id) {
        log.info("Buscando complejo por ID: {} (con propietario cargado explícitamente para controlador/seguridad).", id);
        return complejoRepositorio.findById(id);
    }

    @Transactional
    public Complejo actualizarComplejo(Long id, Complejo complejoDetails,
                                       MultipartFile coverPhoto, MultipartFile[] carouselPhotos,
                                       String editorUsername) throws IOException {
        log.info("Actualizando complejo con ID: {} por usuario: {}", id, editorUsername);

        Complejo complejoExistente = complejoRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + id));

        User editor = usuarioServicio.findByUsername(editorUsername)
                .orElseThrow(() -> new IllegalArgumentException("Usuario editor no encontrado: " + editorUsername));

        boolean isAdmin = editor.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        boolean isOwner = complejoExistente.getPropietario() != null && complejoExistente.getPropietario().getId().equals(editor.getId());

        if (!isAdmin && !isOwner) {
            throw new SecurityException("Acceso denegado: No tienes permisos para actualizar este complejo.");
        }

        complejoExistente.setNombre(complejoDetails.getNombre());
        if (complejoDetails.getSlug() != null && !complejoDetails.getSlug().isBlank()) {
            if (!complejoDetails.getSlug().equalsIgnoreCase(complejoExistente.getSlug())
                    && complejoRepositorio.existsBySlug(complejoDetails.getSlug())) {
                throw new IllegalArgumentException("El slug ya está en uso por otro complejo.");
            }
            complejoExistente.setSlug(complejoDetails.getSlug());
        } else if (complejoExistente.getSlug() == null || complejoExistente.getSlug().isBlank()) {
            complejoExistente.setSlug(generarSlug(complejoDetails.getNombre()));
        }

        complejoExistente.setDescripcion(complejoDetails.getDescripcion());
        if (complejoDetails.getDescripcionCorta() != null) complejoExistente.setDescripcionCorta(complejoDetails.getDescripcionCorta());
        if (complejoDetails.getTipoDeporte() != null) complejoExistente.setTipoDeporte(complejoDetails.getTipoDeporte());
        if (complejoDetails.getColorPrimario() != null) complejoExistente.setColorPrimario(complejoDetails.getColorPrimario());
        if (complejoDetails.getActivo() != null) complejoExistente.setActivo(complejoDetails.getActivo());
        if (complejoDetails.getDuracionTurnoMinutos() != null) complejoExistente.setDuracionTurnoMinutos(complejoDetails.getDuracionTurnoMinutos());

        String urlAnterior = complejoExistente.getGoogleMapsUrl();
        complejoExistente.setUbicacion(complejoDetails.getUbicacion());
        if (complejoDetails.getLatitud() != null) complejoExistente.setLatitud(complejoDetails.getLatitud());
        if (complejoDetails.getLongitud() != null) complejoExistente.setLongitud(complejoDetails.getLongitud());
        if (complejoDetails.getGoogleMapsUrl() != null) complejoExistente.setGoogleMapsUrl(complejoDetails.getGoogleMapsUrl());
        boolean urlCambio = complejoDetails.getGoogleMapsUrl() != null && !complejoDetails.getGoogleMapsUrl().equals(urlAnterior);
        sincronizarCoordsDesdeGoogleMapsUrl(complejoExistente, urlCambio);
        if (complejoDetails.getCanchaDurations() != null) {
            complejoExistente.setCanchaDurations(normalizarMapaDuraciones(complejoDetails.getCanchaDurations()));
        }
        complejoExistente.setTelefono(complejoDetails.getTelefono());
        if (complejoDetails.getDescuentoHorarioVallePct() != null) {
            complejoExistente.setDescuentoHorarioVallePct(Math.max(0, Math.min(80, complejoDetails.getDescuentoHorarioVallePct())));
        }
        if (complejoDetails.getHoraInicioValle() != null) complejoExistente.setHoraInicioValle(complejoDetails.getHoraInicioValle());
        if (complejoDetails.getHoraFinValle() != null) complejoExistente.setHoraFinValle(complejoDetails.getHoraFinValle());
        if (complejoDetails.getAdicionalesPrecios() != null) {
            complejoExistente.setAdicionalesPrecios(new HashMap<>(complejoDetails.getAdicionalesPrecios()));
        }

        Map<String, String> fotoUrlsActualizadas = complejoExistente.getFotoUrlsPorResolucion() != null ? new HashMap<>(complejoExistente.getFotoUrlsPorResolucion()) : new HashMap<>();

        if (coverPhoto != null && !coverPhoto.isEmpty()) {
            if (fotoUrlsActualizadas.containsKey("original")) {
                s3StorageService.deleteFile(fotoUrlsActualizadas.get("original"));
                fotoUrlsActualizadas.remove("original");
            }
            if (fotoUrlsActualizadas.containsKey("thumbnail")) {
                s3StorageService.deleteFile(fotoUrlsActualizadas.get("thumbnail"));
                fotoUrlsActualizadas.remove("thumbnail");
            }
            Map<String, String> newCoverUrls = s3StorageService.uploadImageWithResolutions(coverPhoto, "cover/");
            fotoUrlsActualizadas.putAll(newCoverUrls);
        } else if (complejoDetails.getFotoUrlsPorResolucion() != null && !complejoDetails.getFotoUrlsPorResolucion().containsKey("original")) {
            if (fotoUrlsActualizadas.containsKey("original")) {
                s3StorageService.deleteFile(fotoUrlsActualizadas.get("original"));
                fotoUrlsActualizadas.remove("original");
                fotoUrlsActualizadas.remove("thumbnail");
            }
        }

        if (carouselPhotos != null && carouselPhotos.length > 0) {
            List<String> keysToRemove = fotoUrlsActualizadas.keySet().stream()
                    .filter(key -> key.startsWith("carousel_"))
                    .collect(Collectors.toList());
            for (String key : keysToRemove) {
                s3StorageService.deleteFile(fotoUrlsActualizadas.get(key));
                fotoUrlsActualizadas.remove(key);
            }

            List<Map<String, String>> uploadedCarouselImages = s3StorageService.uploadMultipleImagesWithResolutions(carouselPhotos, "carousel/");
            uploadedCarouselImages.forEach(imgMap -> {
                fotoUrlsActualizadas.put("carousel_" + UUID.randomUUID().toString(), imgMap.get("original"));
            });
        } else if (complejoDetails.getFotoUrlsPorResolucion() != null && complejoDetails.getFotoUrlsPorResolucion().keySet().stream().noneMatch(key -> key.startsWith("carousel_"))) {
            List<String> keysToRemove = fotoUrlsActualizadas.keySet().stream()
                    .filter(key -> key.startsWith("carousel_"))
                    .collect(Collectors.toList());
            for (String key : keysToRemove) {
                s3StorageService.deleteFile(fotoUrlsActualizadas.get(key));
                fotoUrlsActualizadas.remove(key);
            }
        }

        complejoExistente.setFotoUrlsPorResolucion(fotoUrlsActualizadas);

        complejoExistente.setHorarioApertura(complejoDetails.getHorarioApertura());
        complejoExistente.setHorarioCierre(complejoDetails.getHorarioCierre());

        complejoExistente.setCanchaCounts(complejoDetails.getCanchaCounts() != null ? new HashMap<>(complejoDetails.getCanchaCounts()) : new HashMap<>());
        complejoExistente.setCanchaPrices(complejoDetails.getCanchaPrices() != null ? new HashMap<>(complejoDetails.getCanchaPrices()) : new HashMap<>());
        if (complejoDetails.getHoraInicioPico() != null) complejoExistente.setHoraInicioPico(complejoDetails.getHoraInicioPico());
        if (complejoDetails.getHoraFinPico() != null) complejoExistente.setHoraFinPico(complejoDetails.getHoraFinPico());
        if (complejoDetails.getCanchaPricesPico() != null) {
            complejoExistente.setCanchaPricesPico(new HashMap<>(complejoDetails.getCanchaPricesPico()));
        }
        complejoExistente.setCanchaSurfaces(complejoDetails.getCanchaSurfaces() != null ? new HashMap<>(complejoDetails.getCanchaSurfaces()) : new HashMap<>());
        complejoExistente.setCanchaIluminacion(complejoDetails.getCanchaIluminacion() != null ? new HashMap<>(complejoDetails.getCanchaIluminacion()) : new HashMap<>());
        complejoExistente.setCanchaTecho(complejoDetails.getCanchaTecho() != null ? new HashMap<>(complejoDetails.getCanchaTecho()) : new HashMap<>());

        // Políticas de pago y seña
        if (complejoDetails.getPorcentajeSena() != null) complejoExistente.setPorcentajeSena(complejoDetails.getPorcentajeSena());
        if (complejoDetails.getPermiteSena() != null) complejoExistente.setPermiteSena(complejoDetails.getPermiteSena());
        if (complejoDetails.getPermitePagoTotal() != null) complejoExistente.setPermitePagoTotal(complejoDetails.getPermitePagoTotal());
        if (complejoDetails.getPermiteTransferencia() != null) complejoExistente.setPermiteTransferencia(complejoDetails.getPermiteTransferencia());
        if (complejoDetails.getPermiteEfectivo() != null) complejoExistente.setPermiteEfectivo(complejoDetails.getPermiteEfectivo());

        // Datos bancarios
        if (complejoDetails.getAliasBancario() != null) complejoExistente.setAliasBancario(complejoDetails.getAliasBancario());
        if (complejoDetails.getCbuBancario() != null) complejoExistente.setCbuBancario(complejoDetails.getCbuBancario());
        if (complejoDetails.getBancoNombre() != null) complejoExistente.setBancoNombre(complejoDetails.getBancoNombre());
        if (complejoDetails.getTitularCuenta() != null) complejoExistente.setTitularCuenta(complejoDetails.getTitularCuenta());
        if (complejoDetails.getCuitTitular() != null) complejoExistente.setCuitTitular(complejoDetails.getCuitTitular());

        return complejoRepositorio.save(complejoExistente);
    }

    @Transactional
    public void eliminarComplejo(Long id, String eliminadorUsername) {
        log.info("Eliminando complejo con ID: {} por usuario: {}", id, eliminadorUsername);

        Complejo complejoExistente = complejoRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + id));

        User eliminador = usuarioServicio.findByUsername(eliminadorUsername)
                .orElseThrow(() -> new IllegalArgumentException("Usuario eliminador no encontrado: " + eliminadorUsername));

        boolean isAdmin = eliminador.getRoles().stream().anyMatch(r -> r.getName().equals(ERole.ROLE_ADMIN));
        boolean isOwner = complejoExistente.getPropietario() != null && complejoExistente.getPropietario().getId().equals(eliminador.getId());

        if (!isAdmin && !isOwner) {
            throw new SecurityException("Acceso denegado: No tienes permisos para eliminar este complejo.");
        }

        if (complejoExistente.getFotoUrlsPorResolucion() != null && !complejoExistente.getFotoUrlsPorResolucion().isEmpty()) {
            try {
                for (String url : complejoExistente.getFotoUrlsPorResolucion().values()) {
                    s3StorageService.deleteFile(url);
                }
            } catch (Exception e) {
                log.error("Error al intentar eliminar las fotos de S3 para el complejo ID {}: {}", id, e.getMessage());
            }
        }

        complejoRepositorio.deleteById(id);
        log.info("Complejo con ID {} eliminado exitosamente.", id);
    }

    @Transactional
    public Complejo actualizarLayout3d(Long id, String layout3dJson, String username) {
        log.info("Actualizando layout 3D del complejo ID {} por {}", id, username);
        Complejo complejoExistente = complejoRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + id));

        User user = usuarioServicio.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + username));

        verificarPermisoGestion(complejoExistente, user, "No tienes permisos para modificar la distribución 3D de este complejo.");

        complejoExistente.setLayout3dJson(layout3dJson);
        return complejoRepositorio.save(complejoExistente);
    }

    /**
     * Permite actualizar ubicación exacta de Google Maps, promociones Horario Valle
     * y catálogo de adicionales del complejo directamente desde el Dashboard.
     */
    @Transactional
    public Complejo actualizarConfigOperativa(Long id, Map<String, Object> payload, String username) {
        Complejo c = complejoRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + id));
        User user = usuarioServicio.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + username));
        verificarPermisoGestion(c, user, "No tenés permisos para configurar este complejo.");

        if (payload.containsKey("ubicacion") && payload.get("ubicacion") != null) {
            c.setUbicacion(String.valueOf(payload.get("ubicacion")).trim());
        }
        if (payload.containsKey("descripcion")) {
            Object descObj = payload.get("descripcion");
            c.setDescripcion(descObj != null && !String.valueOf(descObj).isBlank() ? String.valueOf(descObj).trim() : null);
        }
        if (payload.containsKey("descripcionCorta")) {
            Object dcObj = payload.get("descripcionCorta");
            c.setDescripcionCorta(dcObj != null && !String.valueOf(dcObj).isBlank() ? String.valueOf(dcObj).trim() : null);
        }
        if (payload.containsKey("telefono")) {
            Object telObj = payload.get("telefono");
            c.setTelefono(telObj != null && !String.valueOf(telObj).isBlank() ? String.valueOf(telObj).trim() : null);
        }
        if (payload.containsKey("horarioApertura") && payload.get("horarioApertura") != null && !String.valueOf(payload.get("horarioApertura")).isBlank()) {
            c.setHorarioApertura(LocalTime.parse(String.valueOf(payload.get("horarioApertura"))));
        }
        if (payload.containsKey("horarioCierre") && payload.get("horarioCierre") != null && !String.valueOf(payload.get("horarioCierre")).isBlank()) {
            c.setHorarioCierre(LocalTime.parse(String.valueOf(payload.get("horarioCierre"))));
        }
        String urlPrevia = c.getGoogleMapsUrl();
        Double prevLat = c.getLatitud();
        Double prevLon = c.getLongitud();
        boolean mapsUrlActualizada = false;
        if (payload.containsKey("googleMapsUrl")) {
            Object rawUrl = payload.get("googleMapsUrl");
            String cleanUrl = (rawUrl != null && !String.valueOf(rawUrl).isBlank()) ? String.valueOf(rawUrl).trim() : null;
            mapsUrlActualizada = cleanUrl != null && !cleanUrl.equals(urlPrevia);
            c.setGoogleMapsUrl(cleanUrl);
        }
        boolean explicitLat = payload.containsKey("latitud") && payload.get("latitud") != null && !String.valueOf(payload.get("latitud")).isBlank();
        boolean explicitLon = payload.containsKey("longitud") && payload.get("longitud") != null && !String.valueOf(payload.get("longitud")).isBlank();
        if (payload.containsKey("latitud")) {
            Object latObj = payload.get("latitud");
            c.setLatitud(latObj != null && !String.valueOf(latObj).isBlank() ? Double.valueOf(String.valueOf(latObj)) : null);
        }
        if (payload.containsKey("longitud")) {
            Object lonObj = payload.get("longitud");
            c.setLongitud(lonObj != null && !String.valueOf(lonObj).isBlank() ? Double.valueOf(String.valueOf(lonObj)) : null);
        }
        boolean coordsEditadasManualmente = !mapsUrlActualizada
                && ((explicitLat && !Objects.equals(c.getLatitud(), prevLat))
                || (explicitLon && !Objects.equals(c.getLongitud(), prevLon)));
        sincronizarCoordsDesdeGoogleMapsUrl(c, !coordsEditadasManualmente);

        if (payload.containsKey("descuentoHorarioVallePct")) {
            Object pctObj = payload.get("descuentoHorarioVallePct");
            int pct = (pctObj != null && !String.valueOf(pctObj).isBlank()) ? Integer.parseInt(String.valueOf(pctObj)) : 0;
            c.setDescuentoHorarioVallePct(Math.max(0, Math.min(80, pct)));
        }
        if (payload.containsKey("horaInicioValle")) {
            Object hi = payload.get("horaInicioValle");
            c.setHoraInicioValle(hi != null && !String.valueOf(hi).isBlank() ? LocalTime.parse(String.valueOf(hi)) : null);
        }
        if (payload.containsKey("horaFinValle")) {
            Object hf = payload.get("horaFinValle");
            c.setHoraFinValle(hf != null && !String.valueOf(hf).isBlank() ? LocalTime.parse(String.valueOf(hf)) : null);
        }
        if (payload.containsKey("adicionalesPrecios") && payload.get("adicionalesPrecios") instanceof Map<?, ?> rawMap) {
            Map<String, Double> cleanMap = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    String k = String.valueOf(entry.getKey()).trim();
                    double v = Double.parseDouble(String.valueOf(entry.getValue()));
                    if (!k.isEmpty() && v >= 0) {
                        cleanMap.put(k, v);
                    }
                }
            }
            c.setAdicionalesPrecios(cleanMap);
        }
        if (payload.containsKey("serviciosIncluidos") && payload.get("serviciosIncluidos") instanceof Collection<?> rawList) {
            c.setServiciosIncluidos(limpiarServicios(rawList));
        }
        if (payload.containsKey("canchaSurfaces") && payload.get("canchaSurfaces") instanceof Map<?, ?> rawSurfaces) {
            Map<String, String> surfaces = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawSurfaces.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    String k = String.valueOf(entry.getKey()).trim();
                    String v = String.valueOf(entry.getValue()).trim();
                    if (!k.isEmpty() && !v.isEmpty()) surfaces.put(k, v);
                }
            }
            c.setCanchaSurfaces(surfaces);
        }
        if (payload.containsKey("canchaIluminacion") && payload.get("canchaIluminacion") instanceof Map<?, ?> rawIlum) {
            c.setCanchaIluminacion(extraerMapaBoolean(rawIlum));
        }
        if (payload.containsKey("canchaTecho") && payload.get("canchaTecho") instanceof Map<?, ?> rawTecho) {
            c.setCanchaTecho(extraerMapaBoolean(rawTecho));
        }
        if (payload.containsKey("canchaDurations") && payload.get("canchaDurations") instanceof Map<?, ?> rawDurations) {
            c.setCanchaDurations(normalizarMapaDuraciones(rawDurations));
        }
        return complejoRepositorio.save(c);
    }

    private List<String> limpiarServicios(Collection<?> raw) {
        Set<String> unicos = new LinkedHashSet<>();
        for (Object item : raw) {
            if (item != null) {
                String limpio = String.valueOf(item).trim();
                if (!limpio.isEmpty()) unicos.add(limpio);
            }
        }
        return new ArrayList<>(unicos);
    }

    private Map<String, Boolean> extraerMapaBoolean(Map<?, ?> rawMap) {
        Map<String, Boolean> clean = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                String k = String.valueOf(entry.getKey()).trim();
                if (!k.isEmpty()) clean.put(k, Boolean.parseBoolean(String.valueOf(entry.getValue())));
            }
        }
        return clean;
    }

    private Map<String, Integer> normalizarMapaDuraciones(Map<?, ?> rawMap) {
        Map<String, Integer> clean = new LinkedHashMap<>();
        if (rawMap == null) return clean;
        for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                String k = String.valueOf(entry.getKey()).trim();
                try {
                    int mins = Integer.parseInt(String.valueOf(entry.getValue()).trim());
                    if (!k.isEmpty() && mins >= 30 && mins <= 240) {
                        clean.put(k, mins);
                    }
                } catch (NumberFormatException ignored) {}
            }
        }
        return clean;
    }

    private final HttpClient mapsRedirectClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private void sincronizarCoordsDesdeGoogleMapsUrl(Complejo c, boolean forceOverwriteFromUrl) {
        if (c == null || c.getGoogleMapsUrl() == null || c.getGoogleMapsUrl().isBlank()) {
            return;
        }
        boolean necesita = forceOverwriteFromUrl || c.getLatitud() == null || c.getLongitud() == null;
        if (!necesita) {
            return;
        }

        String rawUrl = c.getGoogleMapsUrl().trim();
        Matcher shareUrlMatcher = Pattern.compile("https?://\\S+").matcher(rawUrl);
        if (shareUrlMatcher.find()) {
            rawUrl = shareUrlMatcher.group();
            c.setGoogleMapsUrl(rawUrl);
        }
        String urlParaParsear = resolverShortUrlMaps(rawUrl);

        double[] coords = extraerCoordenadasDeMapsUrl(urlParaParsear);
        if (coords == null) {
            try {
                String decoded = URLDecoder.decode(urlParaParsear, StandardCharsets.UTF_8);
                coords = extraerCoordenadasDeMapsUrl(decoded);
            } catch (IllegalArgumentException ignored) {}
        }
        if (coords != null) {
            c.setLatitud(coords[0]);
            c.setLongitud(coords[1]);
        }
    }

    private String resolverShortUrlMaps(String url) {
        String current = url;
        for (int hop = 0; hop < 4; hop++) {
            try {
                URI uri = URI.create(current);
                String host = uri.getHost() != null ? uri.getHost().toLowerCase() : "";
                boolean isShortGoogleHost = "https".equalsIgnoreCase(uri.getScheme())
                        && (host.equals("maps.app.goo.gl") || host.equals("goo.gl") || host.equals("g.co"));
                if (!isShortGoogleHost) {
                    return current;
                }
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(uri)
                        .timeout(Duration.ofSeconds(3))
                        .header("User-Agent", "Mozilla/5.0")
                        .GET()
                        .build();
                HttpResponse<Void> resp = mapsRedirectClient.send(req, HttpResponse.BodyHandlers.discarding());
                Optional<String> loc = resp.headers().firstValue("Location");
                if (loc.isPresent() && !loc.get().isBlank()) {
                    current = uri.resolve(loc.get()).toString();
                } else {
                    return current;
                }
            } catch (Exception e) {
                return current;
            }
        }
        return current;
    }

    private double[] extraerCoordenadasDeMapsUrl(String url) {
        if (url == null || url.isBlank()) return null;
        // 1. Prioridad máxima: pin exacto del lugar (!3dLAT!4dLON) por encima de la cámara (@LAT,LON)
        Matcher pinMatcher = Pattern.compile("!3d(-?\\d+\\.\\d+)!4d(-?\\d+\\.\\d+)").matcher(url);
        double[] lastPin = null;
        while (pinMatcher.find()) {
            try {
                lastPin = new double[]{
                        Double.parseDouble(pinMatcher.group(1)),
                        Double.parseDouble(pinMatcher.group(2))
                };
            } catch (NumberFormatException ignored) {}
        }
        if (lastPin != null) return lastPin;

        // 2. Parámetros explícitos q= / ll= / center=
        Matcher queryMatcher = Pattern.compile("(?:q=|ll=|center=)(-?\\d+\\.\\d+)(?:,|%2C)\\s*(-?\\d+\\.\\d+)", Pattern.CASE_INSENSITIVE).matcher(url);
        if (queryMatcher.find()) {
            try {
                return new double[]{
                        Double.parseDouble(queryMatcher.group(1)),
                        Double.parseDouble(queryMatcher.group(2))
                };
            } catch (NumberFormatException ignored) {}
        }

        // 3. Fallback: centro de cámara @LAT,LON
        Matcher atMatcher = Pattern.compile("@(-?\\d+\\.\\d+),\\s*(-?\\d+\\.\\d+)").matcher(url);
        if (atMatcher.find()) {
            try {
                return new double[]{
                        Double.parseDouble(atMatcher.group(1)),
                        Double.parseDouble(atMatcher.group(2))
                };
            } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    private Complejo verificarPropietarioOAdmin(Long complejoId, String callerUsername) {
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado."));
        User caller = usuarioServicio.findByUsername(callerUsername)
                .orElseThrow(() -> new SecurityException("Usuario no encontrado."));
        boolean isAdmin = caller.getRoles().stream().anyMatch(r -> r.getName() == ERole.ROLE_ADMIN);
        boolean isOwner = caller.getRoles().stream().anyMatch(r -> r.getName() == ERole.ROLE_COMPLEX_OWNER)
                && complejo.getPropietario() != null
                && complejo.getPropietario().getId().equals(caller.getId());
        if (!isAdmin && !isOwner) {
            throw new SecurityException("Solo el propietario del complejo o un administrador puede gestionar el personal.");
        }
        return complejo;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listarEmpleadosComplejo(Long complejoId, String callerUsername) {
        verificarPropietarioOAdmin(complejoId, callerUsername);
        return usuarioServicio.findUsersByComplejoAsignado(complejoId).stream()
                .map(u -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", u.getId());
                    item.put("email", u.getUsername());
                    item.put("nombreCompleto", u.getNombreCompleto());
                    item.put("telefono", u.getTelefono() != null ? u.getTelefono() : "");
                    item.put("activo", u.isEnabled());
                    return item;
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> asignarOCrearEmpleado(Long complejoId, Map<String, String> payload, String callerUsername) {
        Complejo complejo = verificarPropietarioOAdmin(complejoId, callerUsername);
        String email = payload != null ? payload.get("email") : null;
        String nombreCompleto = payload != null ? payload.get("nombreCompleto") : null;
        String rawPassword = payload != null ? payload.get("password") : null;
        String telefono = payload != null ? payload.get("telefono") : null;

        String cleanEmail = email != null ? email.trim().toLowerCase() : "";
        boolean exists = !cleanEmail.isBlank() && usuarioServicio.findByUsername(cleanEmail).isPresent();
        String encodedPass = null;
        if (!exists) {
            if (rawPassword == null || rawPassword.length() < 6) {
                throw new IllegalArgumentException("La contraseña inicial del empleado debe tener al menos 6 caracteres.");
            }
            encodedPass = passwordEncoder.encode(rawPassword);
        }

        User assigned = usuarioServicio.assignUserAsComplexStaff(cleanEmail, nombreCompleto, encodedPass, telefono, complejo.getId());
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", assigned.getId());
        resp.put("email", assigned.getUsername());
        resp.put("nombreCompleto", assigned.getNombreCompleto());
        resp.put("complejoId", complejo.getId());
        resp.put("message", exists
                ? "Empleado vinculado correctamente a " + complejo.getNombre() + "."
                : "Cuenta de empleado creada y asignada a " + complejo.getNombre() + ".");
        return resp;
    }

    @Transactional
    public void desvincularEmpleado(Long complejoId, Long empleadoId, String callerUsername) {
        verificarPropietarioOAdmin(complejoId, callerUsername);
        usuarioServicio.removeUserFromComplexStaff(empleadoId, complejoId);
    }
}
