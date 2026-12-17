package com.example.reservafutbol.Configuracion;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CuponDescuento;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.Role;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.CuponDescuentoRepositorio;
import com.example.reservafutbol.Repositorio.RoleRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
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
    private CuponDescuentoRepositorio cuponDescuentoRepositorio;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Environment environment;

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

        boolean isTestProfile = environment != null && environment.acceptsProfiles(Profiles.of("test"));
        if (!seedDemoData || isTestProfile) {
            log.info("Seeder de datos iniciales omitido (seedDemoData={}, isTestProfile={}).", seedDemoData, isTestProfile);
            return;
        }

        Role roleUser = roleRepositorio.findByName(ERole.ROLE_USER).orElseThrow();
        Role roleOwner = roleRepositorio.findByName(ERole.ROLE_COMPLEX_OWNER).orElseThrow();
        Role roleStaff = roleRepositorio.findByName(ERole.ROLE_CLUB_STAFF).orElseThrow();

        // 1. Dueño único inicial: Complejo Alargue
        User ownerAlargue = usuarioRepositorio.findByUsername("elalarguecomplejo@gmail.com").orElseGet(() -> {
            log.info("Creando cuenta de dueño inicial: elalarguecomplejo@gmail.com");
            String initPass = System.getenv("ALARGUE_INIT_PASSWORD") != null
                    ? System.getenv("ALARGUE_INIT_PASSWORD")
                    : System.getProperty("alargue.init.password", "Alargue2026!");
            return User.builder()
                    .username("elalarguecomplejo@gmail.com")
                    .password(passwordEncoder.encode(initPass))
                    .nombreCompleto("Complejo Alargue")
                    .telefono("2634200763")
                    .build();
        });
        ownerAlargue.setRoles(new HashSet<>(Set.of(roleUser, roleOwner)));
        ownerAlargue.setComplejoAsignadoId(null);
        ownerAlargue.setEnabled(true);
        ownerAlargue.setCompletoPerfil(true);
        usuarioRepositorio.save(ownerAlargue);

        // 2. Usuario común (Jugador): Hernán Di Michele
        User jugadorComun = usuarioRepositorio.findByUsername("hernandimichele477@gmail.com").orElseGet(() -> {
            log.info("Creando cuenta de jugador común: hernandimichele477@gmail.com");
            String initUserPass = System.getenv("USER_INIT_PASSWORD") != null
                    ? System.getenv("USER_INIT_PASSWORD")
                    : System.getProperty("user.init.password", "Hernan1234!");
            return User.builder()
                    .username("hernandimichele477@gmail.com")
                    .password(passwordEncoder.encode(initUserPass))
                    .nombreCompleto("Hernan Di Michele")
                    .build();
        });
        jugadorComun.setRoles(new HashSet<>(Set.of(roleUser)));
        jugadorComun.setComplejoAsignadoId(null);
        jugadorComun.setEnabled(true);
        jugadorComun.setCompletoPerfil(true);
        usuarioRepositorio.save(jugadorComun);

        // 3. Complejo único inicial: El Alargue Fútbol Club (8 canchas de Fútbol 5)
        Complejo elAlargueDb = complejoRepositorio.findBySlug("el-alargue").orElseGet(() -> {
            log.info("Sembrando complejo único inicial: El Alargue Fútbol Club (8 canchas de Fútbol 5)...");
            Complejo elAlargue = new Complejo();
            elAlargue.setNombre("El Alargue Fútbol Club");
            elAlargue.setSlug("el-alargue");
            elAlargue.setDescripcion("Complejo futbolero con 8 canchas de Fútbol 5, césped sintético monofilamento profesional, iluminación LED y tercer tiempo con cantina y parrillas.");
            elAlargue.setDescripcionCorta("8 canchas de Fútbol 5 profesionales con cantina y parrillas.");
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
            elAlargue.setPropietario(ownerAlargue);

            Map<String, Integer> counts = new LinkedHashMap<>();
            counts.put("Futbol 5", 8);
            elAlargue.setCanchaCounts(counts);

            Map<String, Double> prices = new LinkedHashMap<>();
            prices.put("Futbol 5", 26000.0);
            elAlargue.setCanchaPrices(prices);

            elAlargue.setDescuentoHorarioVallePct(15);
            elAlargue.setHoraInicioValle(LocalTime.of(13, 0));
            elAlargue.setHoraFinValle(LocalTime.of(17, 0));

            Map<String, String> surfaces = new LinkedHashMap<>();
            surfaces.put("Futbol 5", "Césped Sintético Monofilamento Pro");
            elAlargue.setCanchaSurfaces(surfaces);

            Map<String, Boolean> ilum = new LinkedHashMap<>();
            ilum.put("Futbol 5", true);
            elAlargue.setCanchaIluminacion(ilum);

            Map<String, Boolean> techo = new LinkedHashMap<>();
            techo.put("Futbol 5", true);
            elAlargue.setCanchaTecho(techo);

            elAlargue.setServiciosIncluidos(new ArrayList<>(List.of(
                    "Canchas Techadas",
                    "Quincho y Parrillas",
                    "Vestuarios con Duchas",
                    "Cantina y Bebidas",
                    "Estacionamiento Privado"
            )));

            Map<String, Double> adicionales = new LinkedHashMap<>();
            adicionales.put("Pecheras y Pelota Pro", 2500.0);
            adicionales.put("Uso de Parrilla y Carbón", 5500.0);
            elAlargue.setAdicionalesPrecios(adicionales);

            return complejoRepositorio.save(elAlargue);
        });

        // 4. Empleado inicial asignado directamente a El Alargue (via complejoAsignadoId)
        User empleadoAlargue = usuarioRepositorio.findByUsername("empleadoalargue@gmail.com").orElseGet(() -> {
            log.info("Creando cuenta de empleado inicial: empleadoalargue@gmail.com");
            String initEmpPass = System.getenv("EMPLEADO_INIT_PASSWORD") != null
                    ? System.getenv("EMPLEADO_INIT_PASSWORD")
                    : System.getProperty("empleado.init.password", "Empleado2026!");
            return User.builder()
                    .username("empleadoalargue@gmail.com")
                    .password(passwordEncoder.encode(initEmpPass))
                    .nombreCompleto("Empleado El Alargue")
                    .build();
        });
        empleadoAlargue.setRoles(new HashSet<>(Set.of(roleUser, roleStaff)));
        empleadoAlargue.setComplejoAsignadoId(elAlargueDb.getId());
        empleadoAlargue.setEnabled(true);
        empleadoAlargue.setCompletoPerfil(true);
        usuarioRepositorio.save(empleadoAlargue);

        // 5. Cupón promocional inicial para El Alargue si todavía no tiene
        if (cuponDescuentoRepositorio.findByComplejoIdOrderByIdDesc(elAlargueDb.getId()).isEmpty()) {
            cuponDescuentoRepositorio.save(CuponDescuento.builder()
                    .complejo(elAlargueDb)
                    .codigo("DONDEJUEGO15")
                    .porcentajeDescuento(15)
                    .descripcion("15% OFF de bienvenida en El Alargue")
                    .validoDesde(LocalDate.now().minusDays(1))
                    .validoHasta(LocalDate.now().plusMonths(6))
                    .soloHorarioValle(false)
                    .usosMaximos(500)
                    .activo(true)
                    .build());
        }

        log.info("Seed inicial completado: Complejo Alargue ({} - {} canchas F5), Empleado asignado (ID {}), Jugador común.",
                elAlargueDb.getNombre(),
                elAlargueDb.getCanchaCounts() != null ? elAlargueDb.getCanchaCounts().get("Futbol 5") : 0,
                elAlargueDb.getId());
    }
}
