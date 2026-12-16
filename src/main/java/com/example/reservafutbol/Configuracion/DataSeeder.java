package com.example.reservafutbol.Configuracion;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.ProductoCantina;
import com.example.reservafutbol.Modelo.Role;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.ProductoCantinaRepositorio;
import com.example.reservafutbol.Repositorio.RoleRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import com.example.reservafutbol.Modelo.Torneo;
import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Repositorio.CuponDescuentoRepositorio;
import com.example.reservafutbol.Repositorio.TorneoRepositorio;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Autowired
    private RoleRepositorio roleRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private ProductoCantinaRepositorio productoRepositorio;

    @Autowired
    private TorneoRepositorio torneoRepositorio;

    @Autowired
    private CuponDescuentoRepositorio cuponDescuentoRepositorio;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.seed.demo-data:false}")
    private boolean seedDemoData;

    @Override
    public void run(ApplicationArguments args) {
        log.info("Inicializando roles del sistema en la base de datos...");
        for (ERole roleEnum : ERole.values()) {
            roleRepositorio.findByName(roleEnum).orElseGet(() -> {
                Role newRole = new Role(roleEnum);
                Role saved = roleRepositorio.save(newRole);
                log.info("Rol '{}' registrado en BD.", saved.getName());
                return saved;
            });
        }
        log.info("Inicialización de roles completada con éxito.");

        if (!seedDemoData) {
            log.info("Modo limpio activo (app.seed.demo-data=false): sin cuentas ni complejos de prueba precargados.");
            return;
        }

        // Inicializar o sincronizar administrador del sistema
        User admin = usuarioRepositorio.findByUsername("admin@dondejuego.ar").orElseGet(() -> {
            log.info("Creando cuenta inicial de Administrador: admin@dondejuego.ar");
            return User.builder()
                    .username("admin@dondejuego.ar")
                    .nombreCompleto("Administrador DondeJuego")
                    .completoPerfil(true)
                    .build();
        });

        boolean esNuevoAdmin = (admin.getId() == null);
        Set<Role> adminRoles = new HashSet<>();
        roleRepositorio.findByName(ERole.ROLE_ADMIN).ifPresent(adminRoles::add);
        roleRepositorio.findByName(ERole.ROLE_COMPLEX_OWNER).ifPresent(adminRoles::add);
        roleRepositorio.findByName(ERole.ROLE_USER).ifPresent(adminRoles::add);
        admin.setRoles(adminRoles);
        if (esNuevoAdmin || admin.getPassword() == null || admin.getPassword().isBlank()) {
            String initialAdminPass = System.getenv("ADMIN_INIT_PASSWORD") != null 
                    ? System.getenv("ADMIN_INIT_PASSWORD") 
                    : System.getProperty("admin.init.password", "AdminDondeJuego2026!");
            admin.setPassword(passwordEncoder.encode(initialAdminPass));
            log.info("Contraseña de inicio establecida para cuenta admin@dondejuego.ar.");
        }
        admin.setEnabled(true);
        usuarioRepositorio.save(admin);
        log.info("Administrador admin@dondejuego.ar verificado con roles: {}", adminRoles.stream().map(r -> r.getName().name()).toList());

        // Inicializar o sincronizar cuenta dueño de pruebas de Hernán
        User hernan = usuarioRepositorio.findByUsername("hernandimichele477@gmail.com").orElseGet(() -> {
            log.info("Creando cuenta inicial: hernandimichele477@gmail.com");
            String initialUserPass = System.getenv("USER_INIT_PASSWORD") != null
                    ? System.getenv("USER_INIT_PASSWORD")
                    : System.getProperty("user.init.password", "Hernan1234!");
            return User.builder()
                    .username("hernandimichele477@gmail.com")
                    .password(passwordEncoder.encode(initialUserPass))
                    .nombreCompleto("Hernan Di Michele")
                    .build();
        });
        Set<Role> ownerRoles = new HashSet<>(hernan.getRoles() != null ? hernan.getRoles() : Set.of());
        roleRepositorio.findByName(ERole.ROLE_USER).ifPresent(ownerRoles::add);
        roleRepositorio.findByName(ERole.ROLE_COMPLEX_OWNER).ifPresent(ownerRoles::add);
        hernan.setRoles(ownerRoles);
        hernan.setEnabled(true);
        hernan.setCompletoPerfil(true);
        if (hernan.getPassword() == null || hernan.getPassword().isBlank()) {
            String initialUserPass = System.getenv("USER_INIT_PASSWORD") != null
                    ? System.getenv("USER_INIT_PASSWORD")
                    : System.getProperty("user.init.password", "Hernan1234!");
            hernan.setPassword(passwordEncoder.encode(initialUserPass));
        }
        usuarioRepositorio.save(hernan);
        log.info("Cuenta hernandimichele477@gmail.com verificada con roles: {}", ownerRoles.stream().map(r -> r.getName().name()).toList());

        // Inicializar cuenta de pruebas para Trabajador / Staff
        if (!usuarioRepositorio.existsByUsername("staff@dondejuego.ar")) {
            log.info("Creando cuenta de prueba Staff: staff@dondejuego.ar");
            Set<Role> staffRoles = new HashSet<>();
            roleRepositorio.findByName(ERole.ROLE_CLUB_STAFF).ifPresent(staffRoles::add);
            roleRepositorio.findByName(ERole.ROLE_USER).ifPresent(staffRoles::add);

            User staff = User.builder()
                    .username("staff@dondejuego.ar")
                    .password(passwordEncoder.encode("Staff1234!"))
                    .nombreCompleto("Lucas Recepción (Staff)")
                    .roles(staffRoles)
                    .enabled(true)
                    .completoPerfil(true)
                    .build();

            usuarioRepositorio.save(staff);
            log.info("Cuenta de staff@dondejuego.ar inicializada con éxito.");
        }

        // Inicializar cuenta de pruebas para Jugador / Cliente
        if (!usuarioRepositorio.existsByUsername("jugador@dondejuego.ar")) {
            log.info("Creando cuenta de prueba Jugador: jugador@dondejuego.ar");
            Set<Role> jugadorRoles = new HashSet<>();
            roleRepositorio.findByName(ERole.ROLE_USER).ifPresent(jugadorRoles::add);

            User jugador = User.builder()
                    .username("jugador@dondejuego.ar")
                    .password(passwordEncoder.encode("Jugador1234!"))
                    .nombreCompleto("Martín Jugador")
                    .roles(jugadorRoles)
                    .enabled(true)
                    .completoPerfil(true)
                    .build();

            usuarioRepositorio.save(jugador);
            log.info("Cuenta de jugador@dondejuego.ar inicializada con éxito.");
        }

        // ─── SEMBRAR COMPLEJOS MODELO PARA PRUEBAS Y RESERVAS ONLINE ───
        User propietario = usuarioRepositorio.findByUsername("hernandimichele477@gmail.com")
                .orElse(admin);

        if (!complejoRepositorio.existsBySlug("la-isla")) {
            log.info("Sembrando complejo modelo: La Isla Predio Deportivo...");
            Complejo laIsla = new Complejo();
            laIsla.setNombre("La Isla Predio Deportivo");
            laIsla.setSlug("la-isla");
            laIsla.setDescripcion("Predio multideporte de primer nivel con 3 canchas de Pádel panorámicas de blíndex y 2 canchas de Fútbol 5 con césped sintético pro. Vestuarios climatizados, cantina completa con parrilla, estacionamiento privado y WiFi.");
            laIsla.setDescripcionCorta("Pádel Panorámico & Fútbol 5 con cantina y estacionamiento.");
            laIsla.setTipoDeporte("PADEL");
            laIsla.setColorPrimario("#7c3aed");
            laIsla.setPortadaUrl("/imagenes/la-isla-portada.jpg");
            laIsla.setActivo(true);
            laIsla.setDuracionTurnoMinutos(90);
            laIsla.setPorcentajeSena(50.0);
            laIsla.setPermiteSena(true);
            laIsla.setPermitePagoTotal(true);
            laIsla.setPermiteTransferencia(true);
            laIsla.setPermiteEfectivo(true);
            laIsla.setAliasBancario("LAISLA.DEPORTES.MP");
            laIsla.setCbuBancario("0000003100010002000304");
            laIsla.setBancoNombre("Mercado Pago");
            laIsla.setTitularCuenta("La Isla Predio SRL");
            laIsla.setCuitTitular("30-71829304-8");
            laIsla.setUbicacion("Av. Las Heras 1450, San Martín, Mendoza");
            laIsla.setTelefono("2634200763");
            laIsla.setHorarioApertura(LocalTime.of(8, 0));
            laIsla.setHorarioCierre(LocalTime.of(23, 59));
            laIsla.setPropietario(propietario);

            Map<String, Integer> counts = new HashMap<>();
            counts.put("Padel", 3);
            counts.put("Futbol 5", 2);
            laIsla.setCanchaCounts(counts);

            Map<String, Double> prices = new HashMap<>();
            prices.put("Padel", 32000.0);
            prices.put("Futbol 5", 28000.0);
            laIsla.setCanchaPrices(prices);

            Map<String, Double> pricesPico = new HashMap<>();
            pricesPico.put("Padel", 36000.0);
            pricesPico.put("Futbol 5", 32000.0);
            laIsla.setCanchaPricesPico(pricesPico);
            laIsla.setHoraInicioPico(LocalTime.of(18, 0));
            laIsla.setHoraFinPico(LocalTime.of(23, 59));

            laIsla.setDescuentoHorarioVallePct(20);
            laIsla.setHoraInicioValle(LocalTime.of(13, 0));
            laIsla.setHoraFinValle(LocalTime.of(17, 0));

            Map<String, String> surfaces = new HashMap<>();
            surfaces.put("Padel", "Césped Sintético Azul · Blíndex Panorámico");
            surfaces.put("Futbol 5", "Césped Sintético FIFA Quality");
            laIsla.setCanchaSurfaces(surfaces);

            Map<String, Boolean> ilum = new HashMap<>();
            ilum.put("Padel", true);
            ilum.put("Futbol 5", true);
            laIsla.setCanchaIluminacion(ilum);

            Map<String, Boolean> techo = new HashMap<>();
            techo.put("Padel", true);
            techo.put("Futbol 5", false);
            laIsla.setCanchaTecho(techo);

            laIsla.setServiciosIncluidos(new ArrayList<>(List.of(
                    "Vestuarios Climatizados",
                    "Cantina & Grill",
                    "Estacionamiento Privado",
                    "WiFi Libre",
                    "Parrillas Tercer Tiempo",
                    "Alquiler de Paletas"
            )));

            Map<String, Double> adicionales = new LinkedHashMap<>();
            adicionales.put("Alquiler de Pelota", 2500.0);
            adicionales.put("Alquiler de Paleta Pro", 3500.0);
            adicionales.put("Tubo de Pelotas", 6500.0);
            adicionales.put("Pecheras x10", 2000.0);
            laIsla.setAdicionalesPrecios(adicionales);

            complejoRepositorio.save(laIsla);
            log.info("Complejo 'La Isla Predio Deportivo' registrado con éxito.");
        }

        if (!complejoRepositorio.existsBySlug("el-alargue")) {
            log.info("Sembrando complejo modelo: El Alargue Fútbol Club...");
            Complejo elAlargue = new Complejo();
            elAlargue.setNombre("El Alargue Fútbol Club");
            elAlargue.setSlug("el-alargue");
            elAlargue.setDescripcion("Complejo futbolero por excelencia. Canchas de Fútbol 5 y Fútbol 7 techadas, iluminación LED profesional y parrillas para el tercer tiempo.");
            elAlargue.setDescripcionCorta("Canchas techadas de F5 y F7 con quincho y parrillas.");
            elAlargue.setTipoDeporte("FUTBOL");
            elAlargue.setColorPrimario("#10b981");
            elAlargue.setPortadaUrl("/imagenes/el-alargue-portada.jpg");
            elAlargue.setActivo(true);
            elAlargue.setDuracionTurnoMinutos(60);
            elAlargue.setPorcentajeSena(50.0);
            elAlargue.setPermiteSena(true);
            elAlargue.setPermitePagoTotal(true);
            elAlargue.setPermiteTransferencia(true);
            elAlargue.setPermiteEfectivo(true);
            elAlargue.setAliasBancario("ELALARGUE.FUTBOL");
            elAlargue.setUbicacion("Ruta 50 km 1024, San Martín, Mendoza");
            elAlargue.setTelefono("2634200763");
            elAlargue.setHorarioApertura(LocalTime.of(10, 0));
            elAlargue.setHorarioCierre(LocalTime.of(23, 59));
            elAlargue.setPropietario(propietario);

            Map<String, Integer> counts = new HashMap<>();
            counts.put("Futbol 5", 3);
            counts.put("Futbol 7", 1);
            elAlargue.setCanchaCounts(counts);

            Map<String, Double> prices = new HashMap<>();
            prices.put("Futbol 5", 26000.0);
            prices.put("Futbol 7", 42000.0);
            elAlargue.setCanchaPrices(prices);

            elAlargue.setDescuentoHorarioVallePct(15);
            elAlargue.setHoraInicioValle(LocalTime.of(13, 0));
            elAlargue.setHoraFinValle(LocalTime.of(17, 0));

            Map<String, String> surfacesElAlargue = new HashMap<>();
            surfacesElAlargue.put("Futbol 5", "Césped Sintético Monofilamento Pro");
            surfacesElAlargue.put("Futbol 7", "Césped Sintético FIFA 50mm");
            elAlargue.setCanchaSurfaces(surfacesElAlargue);

            Map<String, Boolean> ilumElAlargue = new HashMap<>();
            ilumElAlargue.put("Futbol 5", true);
            ilumElAlargue.put("Futbol 7", true);
            elAlargue.setCanchaIluminacion(ilumElAlargue);

            Map<String, Boolean> techoElAlargue = new HashMap<>();
            techoElAlargue.put("Futbol 5", true);
            techoElAlargue.put("Futbol 7", false);
            elAlargue.setCanchaTecho(techoElAlargue);

            elAlargue.setServiciosIncluidos(new ArrayList<>(List.of(
                    "Canchas Techadas",
                    "Quincho y Parrillas",
                    "Vestuarios con Duchas",
                    "Cantina y Bebidas",
                    "Estacionamiento Privado"
            )));

            Map<String, Double> adicionalesElAlargue = new LinkedHashMap<>();
            adicionalesElAlargue.put("Pecheras y Pelota Pro", 2500.0);
            adicionalesElAlargue.put("Uso de Parrilla y Carbón", 5500.0);
            elAlargue.setAdicionalesPrecios(adicionalesElAlargue);

            complejoRepositorio.save(elAlargue);
            log.info("Complejo 'El Alargue Fútbol Club' registrado con éxito.");
        }

        // ─── SEMBRAR CATÁLOGO INICIAL DE CANTINA & STOCK PARA LA ISLA ───
        complejoRepositorio.findBySlug("la-isla").ifPresent(laIslaDb -> {
            usuarioRepositorio.findByUsername("staff@dondejuego.ar").ifPresent(staffUser -> {
                if (staffUser.getComplejoAsignadoId() == null) {
                    staffUser.setComplejoAsignadoId(laIslaDb.getId());
                    usuarioRepositorio.save(staffUser);
                    log.info("Cuenta staff@dondejuego.ar vinculada al complejo '{}' (ID {}).", laIslaDb.getNombre(), laIslaDb.getId());
                }
            });

            if (productoRepositorio.findByComplejoId(laIslaDb.getId()).isEmpty()) {
                log.info("Sembrando catálogo oficial de Cantina y Stock para La Isla...");
                productoRepositorio.save(ProductoCantina.builder()
                        .complejo(laIslaDb).nombre("Gatorade 500ml Manzana / Blue")
                        .categoria("bebidas").precioCosto(new BigDecimal("1200"))
                        .precioVenta(new BigDecimal("2200")).stockActual(36).stockMinimo(10)
                        .icono("local_drink").activo(true).build());

                productoRepositorio.save(ProductoCantina.builder()
                        .complejo(laIslaDb).nombre("Agua Mineral Villavicencio 500ml")
                        .categoria("bebidas").precioCosto(new BigDecimal("600"))
                        .precioVenta(new BigDecimal("1300")).stockActual(48).stockMinimo(12)
                        .icono("water_bottle").activo(true).build());

                productoRepositorio.save(ProductoCantina.builder()
                        .complejo(laIslaDb).nombre("Cerveza Quilmes Clásica 1 Litro")
                        .categoria("bebidas").precioCosto(new BigDecimal("1900"))
                        .precioVenta(new BigDecimal("3500")).stockActual(24).stockMinimo(8)
                        .icono("sports_bar").activo(true).build());

                productoRepositorio.save(ProductoCantina.builder()
                        .complejo(laIslaDb).nombre("Alquiler Paleta Pádel Pro Carbono")
                        .categoria("alquileres").precioCosto(BigDecimal.ZERO)
                        .precioVenta(new BigDecimal("3000")).stockActual(8).stockMinimo(2)
                        .icono("sports_tennis").activo(true).build());

                productoRepositorio.save(ProductoCantina.builder()
                        .complejo(laIslaDb).nombre("Tubo Pelotas Pádel Head Pro x3")
                        .categoria("pelotas").precioCosto(new BigDecimal("9500"))
                        .precioVenta(new BigDecimal("14500")).stockActual(15).stockMinimo(4)
                        .icono("sports_tennis").activo(true).build());

                productoRepositorio.save(ProductoCantina.builder()
                        .complejo(laIslaDb).nombre("Barra de Cereal y Proteína Power")
                        .categoria("snacks").precioCosto(new BigDecimal("700"))
                        .precioVenta(new BigDecimal("1500")).stockActual(30).stockMinimo(6)
                        .icono("nutrition").activo(true).build());

                log.info("Catálogo de Cantina sembrado con éxito para La Isla.");
            }
        });

        // ─── SEMBRAR TORNEOS Y COMPETENCIAS OFICIALES ───
        complejoRepositorio.findBySlug("la-isla").ifPresent(laIslaDb -> {
            boolean dirty = false;
            if (laIslaDb.getPropietario() == null || !laIslaDb.getPropietario().getId().equals(propietario.getId())) {
                laIslaDb.setPropietario(propietario);
                dirty = true;
            }
            if (laIslaDb.getPortadaUrl() == null || laIslaDb.getPortadaUrl().isBlank() || laIslaDb.getPortadaUrl().contains("1529900240041")) {
                laIslaDb.setPortadaUrl("/imagenes/portada-default.jpg");
                dirty = true;
            }
            if (laIslaDb.getDescuentoHorarioVallePct() == null || laIslaDb.getHoraInicioValle() == null) {
                laIslaDb.setDescuentoHorarioVallePct(15);
                laIslaDb.setHoraInicioValle(LocalTime.of(13, 0));
                laIslaDb.setHoraFinValle(LocalTime.of(17, 0));
                dirty = true;
            }
            if (laIslaDb.getAdicionalesPrecios() == null || laIslaDb.getAdicionalesPrecios().isEmpty()) {
                Map<String, Double> extras = new HashMap<>();
                extras.put("Alquiler de Pelota", 2500.0);
                extras.put("Juego de Pecheras", 2000.0);
                extras.put("Uso de Parrillero", 8000.0);
                laIslaDb.setAdicionalesPrecios(extras);
                dirty = true;
            }
            if (dirty) {
                complejoRepositorio.save(laIslaDb);
            }

            if (cuponDescuentoRepositorio.findByComplejoIdOrderByIdDesc(laIslaDb.getId()).isEmpty()) {
                cuponDescuentoRepositorio.save(CuponDescuento.builder()
                        .complejo(laIslaDb)
                        .codigo("DONDEJUEGO15")
                        .porcentajeDescuento(15)
                        .descripcion("15% OFF de bienvenida en tu reserva online")
                        .validoDesde(LocalDate.now().minusDays(1))
                        .validoHasta(LocalDate.now().plusMonths(6))
                        .soloHorarioValle(false)
                        .usosMaximos(500)
                        .activo(true)
                        .build());
                log.info("Cupón promocional DONDEJUEGO15 sembrado para La Isla.");
            }

            if (torneoRepositorio.findByComplejoIdOrderByFechaInicioDesc(laIslaDb.getId()).isEmpty()) {
                log.info("Sembrando torneos oficiales para La Isla...");
                torneoRepositorio.save(Torneo.builder()
                        .complejo(laIslaDb)
                        .nombre("Copa Apertura Nocturna 2026")
                        .disciplina("Fútbol 5")
                        .fechaInicio(LocalDate.now().plusDays(5))
                        .fechaFin(LocalDate.now().plusDays(25))
                        .cantidadEquipos(8)
                        .precioInscripcion(new BigDecimal("35000"))
                        .premio("$150.000 + Juego de Camisetas Oficiales")
                        .estado("INSCRIPCION")
                        .build());

                torneoRepositorio.save(Torneo.builder()
                        .complejo(laIslaDb)
                        .nombre("Master Series Pádel Open")
                        .disciplina("Pádel")
                        .fechaInicio(LocalDate.now().plusDays(8))
                        .fechaFin(LocalDate.now().plusDays(15))
                        .cantidadEquipos(16)
                        .precioInscripcion(new BigDecimal("28000"))
                        .premio("2 Paletas Carbono Bullpadel + $80.000")
                        .estado("INSCRIPCION")
                        .build());
                log.info("Torneos oficiales sembrados con éxito.");
            }
        });

        complejoRepositorio.findBySlug("el-alargue").ifPresent(elAlargueDb -> {
            boolean dirty = false;
            if (elAlargueDb.getPropietario() == null || !elAlargueDb.getPropietario().getId().equals(propietario.getId())) {
                elAlargueDb.setPropietario(propietario);
                dirty = true;
            }
            if (elAlargueDb.getPortadaUrl() == null || elAlargueDb.getPortadaUrl().isBlank() || elAlargueDb.getPortadaUrl().contains("1529900240041")) {
                elAlargueDb.setPortadaUrl("/imagenes/default-complejo.png");
                dirty = true;
            }
            if (dirty) {
                complejoRepositorio.save(elAlargueDb);
            }
        });
    }
}
