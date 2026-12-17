package com.example.reservafutbol;

import com.example.reservafutbol.Modelo.AvisoPartido;
import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ERole;
import com.example.reservafutbol.Modelo.Role;
import com.example.reservafutbol.Modelo.Torneo;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.AvisoPartidoRepositorio;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import com.example.reservafutbol.Repositorio.RoleRepositorio;
import com.example.reservafutbol.Repositorio.TorneoRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import com.example.reservafutbol.Servicio.ScheduledJobsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SecurityAndBookingTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired
    private RoleRepositorio roleRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private AvisoPartidoRepositorio avisoPartidoRepositorio;

    @Autowired
    private TorneoRepositorio torneoRepositorio;

    @Autowired
    private ScheduledJobsService scheduledJobsService;

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    void setupTestFixtures() {
        Role userRole = roleRepositorio.findByName(ERole.ROLE_USER).orElseThrow();
        Role ownerRole = roleRepositorio.findByName(ERole.ROLE_COMPLEX_OWNER).orElseThrow();
        Role staffRole = roleRepositorio.findByName(ERole.ROLE_CLUB_STAFF).orElseThrow();
        Role adminRole = roleRepositorio.findByName(ERole.ROLE_ADMIN).orElseThrow();

        User admin = usuarioRepositorio.findByUsername("admin@dondejuego.ar").orElseGet(() ->
                usuarioRepositorio.save(User.builder()
                        .username("admin@dondejuego.ar")
                        .password(passwordEncoder.encode("AdminDondeJuego2026!"))
                        .nombreCompleto("Admin Test")
                        .roles(new HashSet<>(Set.of(adminRole, ownerRole, userRole)))
                        .enabled(true)
                        .completoPerfil(true)
                        .build()));

        User owner = usuarioRepositorio.findByUsername("hernandimichele477@gmail.com").orElseGet(() ->
                usuarioRepositorio.save(User.builder()
                        .username("hernandimichele477@gmail.com")
                        .password(passwordEncoder.encode("Hernan1234!"))
                        .nombreCompleto("Owner Test")
                        .roles(new HashSet<>(Set.of(ownerRole, userRole)))
                        .enabled(true)
                        .completoPerfil(true)
                        .build()));

        User jugador = usuarioRepositorio.findByUsername("jugador@dondejuego.ar").orElseGet(() ->
                usuarioRepositorio.save(User.builder()
                        .username("jugador@dondejuego.ar")
                        .password(passwordEncoder.encode("Jugador1234!"))
                        .nombreCompleto("Jugador Test")
                        .roles(new HashSet<>(Set.of(userRole)))
                        .enabled(true)
                        .completoPerfil(true)
                        .build()));

        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseGet(() -> {
            Complejo c = new Complejo();
            c.setNombre("La Isla Predio Deportivo");
            c.setSlug("la-isla");
            c.setTipoDeporte("PADEL");
            c.setActivo(true);
            c.setDuracionTurnoMinutos(90);
            c.setPorcentajeSena(50.0);
            c.setPermiteSena(true);
            c.setPermitePagoTotal(true);
            c.setPermiteTransferencia(true);
            c.setPermiteEfectivo(true);
            c.setUbicacion("Av. Las Heras 1450, San Martín, Mendoza");
            c.setTelefono("2634200763");
            c.setHorarioApertura(LocalTime.of(8, 0));
            c.setHorarioCierre(LocalTime.of(23, 59));
            c.setPropietario(owner);
            c.setCanchaCounts(new HashMap<>(Map.of("Padel", 3, "Futbol 5", 2)));
            c.setCanchaPrices(new HashMap<>(Map.of("Padel", 32000.0, "Futbol 5", 28000.0)));
            c.setCanchaPricesPico(new HashMap<>(Map.of("Padel", 36000.0, "Futbol 5", 32000.0)));
            c.setHoraInicioPico(LocalTime.of(18, 0));
            c.setHoraFinPico(LocalTime.of(23, 59));
            c.setDescuentoHorarioVallePct(15);
            c.setHoraInicioValle(LocalTime.of(13, 0));
            c.setHoraFinValle(LocalTime.of(17, 0));
            c.setAdicionalesPrecios(new LinkedHashMap<>(Map.of("Alquiler de Pelota", 2500.0)));
            c.setServiciosIncluidos(new ArrayList<>(List.of("Estacionamiento Privado")));
            c.setCanchaIluminacion(new HashMap<>(Map.of("Padel", true, "Futbol 5", true)));
            c.setCanchaTecho(new HashMap<>(Map.of("Padel", true, "Futbol 5", false)));
            return complejoRepositorio.save(c);
        });

        complejoRepositorio.findBySlug("el-alargue").orElseGet(() -> {
            Complejo c = new Complejo();
            c.setNombre("El Alargue Fútbol Club");
            c.setSlug("el-alargue");
            c.setTipoDeporte("FUTBOL");
            c.setActivo(true);
            c.setDuracionTurnoMinutos(60);
            c.setPorcentajeSena(50.0);
            c.setPermiteSena(true);
            c.setPermitePagoTotal(true);
            c.setPermiteEfectivo(true);
            c.setUbicacion("Ruta 50 km 1024, San Martín, Mendoza");
            c.setHorarioApertura(LocalTime.of(10, 0));
            c.setHorarioCierre(LocalTime.of(23, 59));
            c.setPropietario(owner);
            c.setCanchaCounts(new HashMap<>(Map.of("Futbol 5", 8)));
            c.setCanchaPrices(new HashMap<>(Map.of("Futbol 5", 26000.0)));
            return complejoRepositorio.save(c);
        });

        usuarioRepositorio.findByUsername("staff@dondejuego.ar").orElseGet(() ->
                usuarioRepositorio.save(User.builder()
                        .username("staff@dondejuego.ar")
                        .password(passwordEncoder.encode("Staff1234!"))
                        .nombreCompleto("Staff Test")
                        .complejoAsignadoId(laIsla.getId())
                        .roles(new HashSet<>(Set.of(staffRole, userRole)))
                        .enabled(true)
                        .completoPerfil(true)
                        .build()));

        if (torneoRepositorio.findByComplejoIdOrderByFechaInicioDesc(laIsla.getId()).isEmpty()) {
            torneoRepositorio.save(Torneo.builder()
                    .complejo(laIsla)
                    .nombre("Copa Test")
                    .disciplina("Fútbol 5")
                    .fechaInicio(LocalDate.now().plusDays(5))
                    .cantidadEquipos(8)
                    .precioInscripcion(new BigDecimal("35000"))
                    .estado("INSCRIPCION")
                    .build());
        }
    }

    private String obtenerJwt(String email, String password) throws Exception {
        Map<String, String> body = Map.of("username", email, "password", password);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void loginErrorIsGenericWithoutRoleLeak() throws Exception {
        Map<String, String> body = Map.of("username", "jugador@dondejuego.ar", "password", "ClaveIncorrecta123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Correo electrónico o contraseña inválidos.")));

        Map<String, String> crossRoleBody = Map.of(
                "username", "jugador@dondejuego.ar",
                "password", "Jugador1234!",
                "tipoCuenta", "complejo"
        );
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossRoleBody)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Correo electrónico o contraseña inválidos.")))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void registerAndProfilePersistPhoneDniAndPosicion() throws Exception {
        String email = "nuevo.jugador." + System.currentTimeMillis() + "@dondejuego.ar";
        Map<String, Object> regBody = Map.of(
                "nombreCompleto", "Carlos Tevez Test",
                "email", email,
                "password", "TestPass123!",
                "telefono", "2615001122",
                "posicion", "Delantero",
                "rol", "ROLE_USER"
        );

        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        String token = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefono", is("2615001122")))
                .andExpect(jsonPath("$.posicionHabitual", is("Delantero")));

        Map<String, Object> updateBody = Map.of(
                "nombreCompleto", "Carlos Tevez Actualizado",
                "telefono", "2615998877",
                "dni", "35111222",
                "posicionHabitual", "Otro / Polifuncional"
        );

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dni", is("35111222")))
                .andExpect(jsonPath("$.posicionHabitual", is("Otro / Polifuncional")));
    }

    @Test
    void grillaTurnosRespects90MinDurationAndPicoPrice() throws Exception {
        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseThrow();
        String tomorrow = LocalDate.now().plusDays(2).toString();

        mockMvc.perform(get("/api/reservas/grilla")
                        .param("complejoId", String.valueOf(laIsla.getId()))
                        .param("fecha", tomorrow))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duracionTurnoMinutos", is(90)))
                .andExpect(jsonPath("$.canchas[0].slots[0].horaInicio", is("08:00:00")))
                .andExpect(jsonPath("$.canchas[0].slots[1].horaInicio", is("09:30:00")));
    }

    @Test
    void manualBookingAndStateMachineTransitionsPersistCorrectly() throws Exception {
        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseThrow();
        String ownerToken = obtenerJwt("hernandimichele477@gmail.com", "Hernan1234!");
        String fecha = LocalDate.now().plusDays(3).toString();

        // 1. Reserva manual con seña (pagada=true, estado=seniada)
        Map<String, Object> manualPayload = Map.of(
                "complejoId", laIsla.getId(),
                "tipoCancha", "Padel",
                "fecha", fecha,
                "hora", "09:30",
                "cliente", "Juan Manual",
                "telefono", "2634112233",
                "montoTotal", 32000,
                "montoPagado", 16000,
                "tipoCobro", "SENA",
                "metodoPago", "EFECTIVO"
        );

        MvcResult manualRes = mockMvc.perform(post("/api/reservas/manual")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(manualPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado", is("seniada")))
                .andExpect(jsonPath("$.pagada", is(true)))
                .andReturn();

        long idSeniada = objectMapper.readTree(manualRes.getResponse().getContentAsString()).get("id").asLong();

        // 2. Registrar cobro de saldo pendiente -> pagada_total (RegistrarCobroCaja usa EstadoReserva.PAGADA_TOTAL.name())
        mockMvc.perform(put("/api/reservas/" + idSeniada + "/registrar-cobro-caja")
                        .header("Authorization", "Bearer " + ownerToken)
                        .param("montoCobrado", "16000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", equalToIgnoringCase("pagada_total")))
                .andExpect(jsonPath("$.saldoPendiente", closeTo(0.0, 0.01)));

        // 3. Cancelar reserva YA PAGADA -> debe quedar cancelada (regresión @PreUpdate)
        mockMvc.perform(put("/api/reservas/" + idSeniada + "/cancelar")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/reservas/" + idSeniada)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("cancelada")));

        // 4. Confirmar reserva pendiente efectivo -> estado debe persistir como 'confirmada'
        Map<String, Object> onlinePayload = Map.of(
                "complejoId", laIsla.getId(),
                "tipoCancha", "Futbol 5",
                "fecha", fecha,
                "hora", "11:00",
                "nombre", "Pedro",
                "apellido", "Online",
                "email", "jugador@dondejuego.ar",
                "telefono", "2634556677",
                "metodoPago", "EFECTIVO",
                "tipoCobro", "TOTAL"
        );

        MvcResult onlineRes = mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(onlinePayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado", is("pendiente_pago_efectivo")))
                .andReturn();

        long idPendiente = objectMapper.readTree(onlineRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/reservas/" + idPendiente + "/confirmar")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("confirmada")));
    }

    @Test
    void crossTenantIdorProtectionBlocksUnauthorizedOwnersStaffAndPlayers() throws Exception {
        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseThrow();
        Complejo elAlargue = complejoRepositorio.findBySlug("el-alargue").orElseThrow();

        // Crear un segundo propietario sin complejos en la isla
        Role ownerRole = roleRepositorio.findByName(ERole.ROLE_COMPLEX_OWNER).orElseThrow();
        Role userRole = roleRepositorio.findByName(ERole.ROLE_USER).orElseThrow();
        String owner2Email = "owner2." + System.currentTimeMillis() + "@dondejuego.ar";
        User owner2 = User.builder()
                .username(owner2Email)
                .password(passwordEncoder.encode("Owner2Pass123!"))
                .nombreCompleto("Propietario Dos")
                .roles(Set.of(ownerRole, userRole))
                .enabled(true)
                .build();
        usuarioRepositorio.save(owner2);

        String owner2Token = obtenerJwt(owner2Email, "Owner2Pass123!");
        String staffToken = obtenerJwt("staff@dondejuego.ar", "Staff1234!");
        String jugadorToken = obtenerJwt("jugador@dondejuego.ar", "Jugador1234!");
        String adminToken = obtenerJwt("admin@dondejuego.ar", "AdminDondeJuego2026!");

        // Owner2 NO puede ver ni crear productos de cantina de La Isla
        mockMvc.perform(get("/api/cantina/productos/complejo/" + laIsla.getId())
                        .header("Authorization", "Bearer " + owner2Token))
                .andExpect(status().isForbidden());

        // Owner2 NO puede crear torneos en La Isla
        mockMvc.perform(post("/api/torneos/complejo/" + laIsla.getId())
                        .header("Authorization", "Bearer " + owner2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Torneo Ilegal\",\"disciplina\":\"Fútbol 5\"}"))
                .andExpect(status().isForbidden());

        // Staff de La Isla PUEDE ver cantina de La Isla, pero NO de El Alargue
        mockMvc.perform(get("/api/cantina/productos/complejo/" + laIsla.getId())
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/cantina/productos/complejo/" + elAlargue.getId())
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // Estadísticas: Admin y Owner pueden acceder, Jugador NO
        mockMvc.perform(get("/api/estadisticas/admin")
                        .header("Authorization", "Bearer " + owner2Token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/estadisticas/admin")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/estadisticas/admin")
                        .header("Authorization", "Bearer " + jugadorToken))
                .andExpect(status().isForbidden());

        // Me Falta 1: Owner2 no puede cerrar aviso ajeno
        User owner1 = usuarioRepositorio.findByUsername("hernandimichele477@gmail.com").orElseThrow();
        AvisoPartido aviso = avisoPartidoRepositorio.save(AvisoPartido.builder()
                .complejo(laIsla)
                .creador(owner1)
                .creadorNombre(owner1.getNombreCompleto())
                .fecha(LocalDate.now().plusDays(1))
                .hora(LocalTime.of(20, 0))
                .deporte("Fútbol 5")
                .telefonoContacto("2634200763")
                .activo(true)
                .build());

        mockMvc.perform(put("/api/partidos-comunitarios/" + aviso.getId() + "/cerrar")
                        .header("Authorization", "Bearer " + owner2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/partidos-comunitarios/" + aviso.getId() + "/cerrar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void torneoPosicionesInscripcionYContadorSinError500Test() throws Exception {
        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseThrow();
        List<Torneo> torneos = torneoRepositorio.findByComplejoIdOrderByFechaInicioDesc(laIsla.getId());
        Torneo torneo = torneos.get(0);

        String equipoJson = objectMapper.writeValueAsString(Map.of(
                "nombre", "Equipo Regresión QA",
                "capitanNombre", "Martín Test",
                "capitanTelefono", "2634112233"
        ));

        mockMvc.perform(post("/api/torneos/" + torneo.getId() + "/equipos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(equipoJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre", is("Equipo Regresión QA")));

        // /posiciones NO debe lanzar LazyInitializationException (HTTP 500)
        mockMvc.perform(get("/api/torneos/" + torneo.getId() + "/posiciones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre", is("Equipo Regresión QA")));

        // /activos debe incluir equiposInscriptos >= 1 en el torneo recién inscripto
        mockMvc.perform(get("/api/torneos/activos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + torneo.getId() + ")].equiposInscriptos", contains(greaterThanOrEqualTo(1))));
    }

    @Test
    void mejorasComercialesFixtureCreditosEsperaCuponesYCajaTest() throws Exception {
        String ownerToken = obtenerJwt("hernandimichele477@gmail.com", "Hernan1234!");
        String staffToken = obtenerJwt("staff@dondejuego.ar", "Staff1234!");
        String jugadorToken = obtenerJwt("jugador@dondejuego.ar", "Jugador1234!");

        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseThrow();
        Long complejoId = laIsla.getId();

        // 1. Config operativa: Google Maps link con coordenadas + servicios incluidos y specs -> persisten en DTO
        mockMvc.perform(put("/api/complejos/" + complejoId + "/config-operativa")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "googleMapsUrl", "https://www.google.com/maps/@-33.0819,-68.4701,16z",
                                "descuentoHorarioVallePct", 15,
                                "horaInicioValle", "13:00",
                                "horaFinValle", "17:00",
                                "serviciosIncluidos", List.of("Vestuarios Climatizados", "Cantina & Grill", "Estacionamiento Privado"),
                                "canchaIluminacion", Map.of("Padel", true, "Futbol 5", true)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitud", is(-33.0819)))
                .andExpect(jsonPath("$.longitud", is(-68.4701)))
                .andExpect(jsonPath("$.descuentoHorarioVallePct", is(15)))
                .andExpect(jsonPath("$.serviciosIncluidos", hasItem("Estacionamiento Privado")))
                .andExpect(jsonPath("$.canchaIluminacion.Padel", is(true)));

        // 2. Cupones + Horario Valle + Adicionales en reserva
        String cuponCode = "QA20";
        mockMvc.perform(post("/api/cupones/complejo/" + complejoId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "codigo", cuponCode,
                                "porcentajeDescuento", 20,
                                "descripcion", "Promo QA",
                                "soloHorarioValle", false
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo", is(cuponCode)));

        mockMvc.perform(get("/api/cupones/validar")
                        .param("complejoId", String.valueOf(complejoId))
                        .param("codigo", cuponCode)
                        .param("fecha", LocalDate.now().plusDays(4).toString())
                        .param("hora", "14:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porcentajeDescuento", is(20)));

        // Reserva en horario valle (14:00 -> espera 11:00/12:30/14:00 o 90m -> usar 14:00) con cupón 20% + Alquiler de Pelota ($2500)
        // Futbol 5 base = 28000, desc = 15% + 20% = 35% (9800) => 18200 + 2500 = 20700
        LocalDate fechaReserva = LocalDate.now().plusDays(4);
        Map<String, Object> req1 = new HashMap<>();
        req1.put("complejoId", complejoId);
        req1.put("tipoCancha", "Futbol 5");
        req1.put("nombre", "Martín");
        req1.put("apellido", "QA");
        req1.put("email", "jugador@dondejuego.ar");
        req1.put("telefono", "2634111111");
        req1.put("fecha", fechaReserva.toString());
        req1.put("hora", "14:00");
        req1.put("metodoPago", "EFECTIVO");
        req1.put("tipoCobro", "TOTAL");
        req1.put("codigoCupon", cuponCode);
        req1.put("adicionales", List.of("Alquiler de Pelota"));
        String crearResJson = objectMapper.writeValueAsString(req1);
        MvcResult resReserva = mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crearResJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigoCupon", is(cuponCode)))
                .andExpect(jsonPath("$.descuentoAplicado").value(9800.0))
                .andExpect(jsonPath("$.montoAdicionales").value(2500.0))
                .andExpect(jsonPath("$.montoTotal").value(20700.0))
                .andReturn();
        long reservaId = objectMapper.readTree(resReserva.getResponse().getContentAsString()).get("id").asLong();

        // 3. Cobrar seña y suspender por lluvia -> otorga CreditoJugador y re-usa crédito en nuevo turno
        mockMvc.perform(put("/api/reservas/" + reservaId + "/registrar-cobro-caja")
                        .header("Authorization", "Bearer " + staffToken)
                        .param("montoCobrado", "10000")
                        .param("metodoPago", "EFECTIVO"))
                .andExpect(status().isOk());

        // Anotarse en lista de espera para ese slot ocupando la otra cancha primero
        mockMvc.perform(post("/api/lista-espera")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "complejoId", complejoId,
                                "tipoCancha", "Futbol 5",
                                "fecha", fechaReserva.toString(),
                                "hora", "14:00",
                                "nombre", "Espera QA",
                                "email", "jugador@dondejuego.ar",
                                "telefono", "2634000999"
                        ))))
                .andExpect(status().isCreated());

        // Cancelar esa reserva libera el slot y debe notificar lista de espera + otorgar crédito por $10.000 pagados
        mockMvc.perform(put("/api/reservas/" + reservaId + "/cancelar")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/creditos/complejo/" + complejoId + "/disponible")
                        .header("Authorization", "Bearer " + jugadorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldoDisponible").value(10000.0));

        mockMvc.perform(get("/api/lista-espera/complejo/" + complejoId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].notificado", is(true)));

        // Consumir crédito al crear nueva reserva
        Map<String, Object> reqCred = new HashMap<>();
        reqCred.put("complejoId", complejoId);
        reqCred.put("tipoCancha", "Futbol 5");
        reqCred.put("nombre", "Martín");
        reqCred.put("apellido", "QA");
        reqCred.put("email", "jugador@dondejuego.ar");
        reqCred.put("telefono", "2634111111");
        reqCred.put("fecha", LocalDate.now().plusDays(5).toString());
        reqCred.put("hora", "18:30");
        reqCred.put("metodoPago", "EFECTIVO");
        reqCred.put("tipoCobro", "TOTAL");
        reqCred.put("usarCredito", true);
        String resConCredito = objectMapper.writeValueAsString(reqCred);
        mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resConCredito))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creditoAplicado").value(10000.0))
                .andExpect(jsonPath("$.montoPagado").value(10000.0));

        // 4. Torneo: crear torneo, inscribir 2 equipos, generar fixture y cargar resultado
        MvcResult tRes = mockMvc.perform(post("/api/torneos/complejo/" + complejoId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Torneo Fixture QA",
                                "disciplina", "Fútbol 5",
                                "fechaInicio", LocalDate.now().plusDays(10).toString(),
                                "cantidadEquipos", 4
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long tId = objectMapper.readTree(tRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/torneos/" + tId + "/equipos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Equipo A\",\"capitanNombre\":\"Cap A\",\"capitanTelefono\":\"263411\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/torneos/" + tId + "/equipos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Equipo B\",\"capitanNombre\":\"Cap B\",\"capitanTelefono\":\"263422\"}"))
                .andExpect(status().isCreated());

        MvcResult fixRes = mockMvc.perform(post("/api/torneos/" + tId + "/generar-fixture")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)))
                .andReturn();
        long partidoId = objectMapper.readTree(fixRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        mockMvc.perform(put("/api/torneos/partidos/" + partidoId + "/resultado")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"golesLocal\":3,\"golesVisitante\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("FINALIZADO")));

        mockMvc.perform(get("/api/torneos/" + tId + "/posiciones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].puntos", is(3)))
                .andExpect(jsonPath("$[0].diferenciaGol", is(2)));

        // 5. Turno de caja por operario (STAFF): abrir y cerrar arqueo ciego
        MvcResult turnoRes = mockMvc.perform(post("/api/caja-turnos/complejo/" + complejoId + "/abrir")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"montoInicialEfectivo\":5000,\"observaciones\":\"Turno Tarde QA\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado", is("ABIERTO")))
                .andReturn();
        long turnoCajaId = objectMapper.readTree(turnoRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/caja-turnos/" + turnoCajaId + "/cerrar")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "efectivoDeclaradoCierre", 14500,
                                "ingresosEfectivoSistema", 12000,
                                "ingresosDigitalSistema", 5000,
                                "egresosSistema", 2000
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("CERRADO")))
                .andExpect(jsonPath("$.efectivoEsperado").value(15000.0))
                .andExpect(jsonPath("$.diferencia").value(-500.0));

        // 6. Scheduler de mantenimiento (no arroja errores al correr manualmente)
        scheduledJobsService.expirarBloqueosVencidos();
        scheduledJobsService.enviarRecordatoriosProximos();
    }

    @Test
    void unauthenticatedReservationCreationIsRejectedWith401() throws Exception {
        Complejo laIsla = complejoRepositorio.findBySlug("la-isla").orElseThrow();
        Map<String, Object> req = Map.of(
                "complejoId", laIsla.getId(),
                "tipoCancha", "Futbol 5",
                "fecha", LocalDate.now().plusDays(2).toString(),
                "hora", "12:30",
                "nombre", "Invitado",
                "apellido", "SinCuenta",
                "email", "anonimo@test.com",
                "telefono", "2634112233",
                "metodoPago", "EFECTIVO",
                "tipoCobro", "TOTAL"
        );
        mockMvc.perform(post("/api/reservas/crear")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cancelarIntentoMercadoPagoReleasesPendingMpOnlyAndGuardsEfectivo() throws Exception {
        Complejo elAlargue = complejoRepositorio.findBySlug("el-alargue").orElseThrow();
        String jugadorToken = obtenerJwt("jugador@dondejuego.ar", "Jugador1234!");
        String fecha = LocalDate.now().plusDays(6).toString();

        Map<String, Object> mpReq = Map.of(
                "complejoId", elAlargue.getId(),
                "tipoCancha", "Futbol 5",
                "fecha", fecha,
                "hora", "19:00",
                "nombre", "Martín",
                "apellido", "MP",
                "email", "jugador@dondejuego.ar",
                "telefono", "2634111111",
                "metodoPago", "MERCADOPAGO",
                "tipoCobro", "TOTAL"
        );
        MvcResult mpRes = mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mpReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado", is("pendiente_pago_mp")))
                .andReturn();
        long mpReservaId = objectMapper.readTree(mpRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/pagos/cancelar-intento")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalReference\":\"RES-" + mpReservaId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("released")));

        mockMvc.perform(get("/api/reservas/" + mpReservaId)
                        .header("Authorization", "Bearer " + jugadorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("rechazada_pago_mp")));

        Map<String, Object> efReq = Map.of(
                "complejoId", elAlargue.getId(),
                "tipoCancha", "Futbol 5",
                "fecha", fecha,
                "hora", "20:00",
                "nombre", "Martín",
                "apellido", "Efectivo",
                "email", "jugador@dondejuego.ar",
                "telefono", "2634111111",
                "metodoPago", "EFECTIVO",
                "tipoCobro", "TOTAL"
        );
        MvcResult efRes = mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(efReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado", is("pendiente_pago_efectivo")))
                .andReturn();
        long efReservaId = objectMapper.readTree(efRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/pagos/cancelar-intento")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservaId\":\"" + efReservaId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("unchanged")));
    }

    @Test
    void ownerCanAssignListAndRemoveComplexStaffEmployee() throws Exception {
        Complejo elAlargue = complejoRepositorio.findBySlug("el-alargue").orElseThrow();
        String ownerToken = obtenerJwt("hernandimichele477@gmail.com", "Hernan1234!");
        String jugadorToken = obtenerJwt("jugador@dondejuego.ar", "Jugador1234!");
        String empEmail = "nuevo.staff." + System.currentTimeMillis() + "@dondejuego.ar";

        // Jugador común NO puede gestionar empleados
        mockMvc.perform(post("/api/complejos/" + elAlargue.getId() + "/empleados")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + empEmail + "\",\"nombreCompleto\":\"Staff Ilegal\",\"password\":\"Staff123!\"}"))
                .andExpect(status().isForbidden());

        // Propietario SÍ puede crear/asignar empleado al complejo
        MvcResult empRes = mockMvc.perform(post("/api/complejos/" + elAlargue.getId() + "/empleados")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + empEmail + "\",\"nombreCompleto\":\"Lucas Nuevo Staff\",\"password\":\"Staff123!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email", is(empEmail)))
                .andReturn();
        long empId = objectMapper.readTree(empRes.getResponse().getContentAsString()).get("id").asLong();

        // El empleado creado puede consultar los productos/reservas de El Alargue
        String newStaffToken = obtenerJwt(empEmail, "Staff123!");
        mockMvc.perform(get("/api/complejos/mis-complejos")
                        .header("Authorization", "Bearer " + newStaffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug", is("el-alargue")));

        // Listar y desvincular empleado
        mockMvc.perform(get("/api/complejos/" + elAlargue.getId() + "/empleados")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem(empEmail)));

        mockMvc.perform(delete("/api/complejos/" + elAlargue.getId() + "/empleados/" + empId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void whatsappBotWebhookRepliesWithLiveSlotsAndSecuresEstadoEndpoint() throws Exception {
        String jugadorToken = obtenerJwt("jugador@dondejuego.ar", "Jugador1234!");
        String ownerToken = obtenerJwt("hernandimichele477@gmail.com", "Hernan1234!");

        // Un jugador común no puede consultar configuración/estado del bot del complejo
        mockMvc.perform(get("/api/whatsapp/estado")
                        .header("Authorization", "Bearer " + jugadorToken))
                .andExpect(status().isForbidden());

        // El dueño sí puede consultar estado del bot
        mockMvc.perform(get("/api/whatsapp/estado")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instance", is("dondejuego")));

        // Simular mensaje entrante de WhatsApp consultando turnos disponibles para mañana
        String webhookPayload = objectMapper.writeValueAsString(Map.of(
                "event", "messages.upsert",
                "data", Map.of(
                        "pushName", "Hernan",
                        "key", Map.of(
                                "remoteJid", "5492634200763@s.whatsapp.net",
                                "fromMe", false
                        ),
                        "message", Map.of(
                                "conversation", "Hola, horarios para mañana"
                        )
                )
        ));

        mockMvc.perform(post("/api/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("replied")))
                .andExpect(jsonPath("$.replyPreview", containsString("Tito")))
                .andExpect(jsonPath("$.replyPreview", containsString("El Alargue")))
                .andExpect(jsonPath("$.replyPreview", containsString("el-alargue")));

        // Saludo "hola" muestra menú completo con opciones 1 a 6
        String holaPayload = objectMapper.writeValueAsString(Map.of(
                "event", "messages.upsert",
                "data", Map.of(
                        "pushName", "Hernan",
                        "key", Map.of("remoteJid", "5492634200763@s.whatsapp.net", "fromMe", false),
                        "message", Map.of("conversation", "hola")
                )
        ));
        mockMvc.perform(post("/api/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(holaPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyPreview", containsString("PRECIOS")))
                .andExpect(jsonPath("$.replyPreview", containsString("UBICACIÓN")));

        // Comando "precios" devuelve tarifas, seña y alias
        String preciosPayload = objectMapper.writeValueAsString(Map.of(
                "event", "messages.upsert",
                "data", Map.of(
                        "pushName", "Hernan",
                        "key", Map.of("remoteJid", "5492634200763@s.whatsapp.net", "fromMe", false),
                        "message", Map.of("conversation", "cuanto sale y cual es el alias?")
                )
        ));
        mockMvc.perform(post("/api/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(preciosPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyPreview", containsString("Tarifas")))
                .andExpect(jsonPath("$.replyPreview", containsString("26.000")));

        // Simulador autenticado solo para dueño/admin
        mockMvc.perform(post("/api/whatsapp/simular")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mensaje\":\"ubicacion\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/whatsapp/simular")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mensaje\":\"ubicacion\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", containsString("Google Maps")));

        // Verificar que horarios con cierre 00:00 (medianoche) devuelven cupos libres reales y no "Sin cupos"
        Complejo elAlargue = complejoRepositorio.findBySlug("el-alargue").orElseThrow();
        elAlargue.setHorarioApertura(LocalTime.of(14, 0));
        elAlargue.setHorarioCierre(LocalTime.MIDNIGHT);
        complejoRepositorio.save(elAlargue);

        mockMvc.perform(post("/api/whatsapp/simular")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mensaje\":\"2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", containsString("14:00hs")))
                .andExpect(jsonPath("$.reply", containsString("21:00hs")))
                .andExpect(jsonPath("$.reply", containsString("23:00hs")));

        // Verificar que MIS TURNOS ignora reservas rechazadas/abandonadas de MP (rechazada_pago_mp)
        // y solo muestra turnos activos reales asociados al número
        String fechaBotTest = LocalDate.now().plusDays(8).toString();
        Map<String, Object> mpAbandonadoReq = Map.of(
                "complejoId", elAlargue.getId(),
                "tipoCancha", "Futbol 5",
                "fecha", fechaBotTest,
                "hora", "19:00",
                "nombre", "Bot",
                "apellido", "Abandonado",
                "email", "jugador@dondejuego.ar",
                "telefono", "5492634999888",
                "metodoPago", "MERCADOPAGO",
                "tipoCobro", "TOTAL"
        );
        MvcResult abandonRes = mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mpAbandonadoReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long abandonId = objectMapper.readTree(abandonRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/pagos/cancelar-intento")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalReference\":\"RES-" + abandonId + "\"}"))
                .andExpect(status().isOk());

        // Ni en rechazada_pago_mp debe figurar en "5 / MIS TURNOS"
        mockMvc.perform(post("/api/whatsapp/simular")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mensaje\":\"5\",\"telefono\":\"2634999888\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", containsString("no encontramos turnos próximos")));

        // Turno en EFECTIVO sí debe aparecer en "5 / MIS TURNOS"
        Map<String, Object> efectivoActivoReq = Map.of(
                "complejoId", elAlargue.getId(),
                "tipoCancha", "Futbol 5",
                "fecha", fechaBotTest,
                "hora", "20:00",
                "nombre", "Bot",
                "apellido", "Activo",
                "email", "jugador@dondejuego.ar",
                "telefono", "5492634999888",
                "metodoPago", "EFECTIVO",
                "tipoCobro", "TOTAL"
        );
        mockMvc.perform(post("/api/reservas/crear")
                        .header("Authorization", "Bearer " + jugadorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(efectivoActivoReq)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/whatsapp/simular")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mensaje\":\"5\",\"telefono\":\"2634999888\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", containsString("El Alargue")))
                .andExpect(jsonPath("$.reply", containsString("20:00")));

        // Ignorar mensajes de grupos
        String groupPayload = objectMapper.writeValueAsString(Map.of(
                "event", "messages.upsert",
                "data", Map.of(
                        "key", Map.of("remoteJid", "123456789@g.us", "fromMe", false),
                        "message", Map.of("conversation", "Hola")
                )
        ));
        mockMvc.perform(post("/api/whatsapp/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(groupPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ignored_sender")));
    }

    @Test
    void mixedSportDurationsAndGoogleMapsExactPinWork() throws Exception {
        String ownerToken = obtenerJwt("hernandimichele477@gmail.com", "Hernan1234!");

        Map<String, Object> wizardReq = new HashMap<>();
        wizardReq.put("nombre", "Complejo Mixto QA");
        wizardReq.put("slug", "mixto-qa-padel-futbol");
        wizardReq.put("direccion", "Av. San Martín 1200, Mendoza");
        wizardReq.put("latitud", -33.0916313);
        wizardReq.put("longitud", -68.4476836);
        wizardReq.put("googleMapsUrl", "https://www.google.com.ar/maps/place/El+Alargue/@-33.0916313,-68.4476836,17z/data=!4m6!3m5!1s0x0:0x0!8m2!3d-33.0928039!4d-68.4461059!16s");
        wizardReq.put("canchaCounts", Map.of("Pádel", 1, "Fútbol 5", 1));
        wizardReq.put("canchaPrices", Map.of("Pádel", 22000.0, "Fútbol 5", 20000.0));
        wizardReq.put("canchaDurations", Map.of("Pádel", 90, "Fútbol 5", 60));
        wizardReq.put("duracionTurnoMinutos", 60);
        wizardReq.put("horaApertura", "14:00");
        wizardReq.put("horaCierre", "20:00");

        mockMvc.perform(post("/api/complejos/crear-wizard")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wizardReq)))
                .andExpect(status().isCreated());

        Complejo mixto = complejoRepositorio.findBySlug("mixto-qa-padel-futbol").orElseThrow();
        String fechaMixto = LocalDate.now().plusDays(5).toString();

        // Debe haber extraído el pin exacto (!3d!4d) por encima del viewport (@) incluso si venían lat/lng viejas
        mockMvc.perform(get("/api/complejos/slug/mixto-qa-padel-futbol"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitud", closeTo(-33.0928039, 0.0001)))
                .andExpect(jsonPath("$.longitud", closeTo(-68.4461059, 0.0001)));

        // La grilla debe generar slots cada 90m para Pádel (14:00 -> 15:30) y cada 60m para Fútbol 5 (14:00 -> 15:00)
        mockMvc.perform(get("/api/reservas/grilla")
                        .param("complejoId", String.valueOf(mixto.getId()))
                        .param("fecha", fechaMixto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canchas[*].duracionMinutos", hasItem(90)))
                .andExpect(jsonPath("$.canchas[*].duracionMinutos", hasItem(60)))
                .andExpect(jsonPath("$.canchas[*].slots[1].horaInicio", hasItem("15:30:00")))
                .andExpect(jsonPath("$.canchas[*].slots[1].horaInicio", hasItem("15:00:00")));

        // Actualizar URL de Maps + duración de Fútbol 5 a 120 min vía config-operativa debe sobreescribir coords viejas
        mockMvc.perform(put("/api/complejos/" + mixto.getId() + "/config-operativa")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "googleMapsUrl", "https://www.google.com/maps/place/Test/@-32.8800,-68.8400,15z/data=!3d-32.8908!4d-68.8272",
                                "canchaDurations", Map.of("Pádel", 90, "Fútbol 5", 120)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitud", closeTo(-32.8908, 0.0001)))
                .andExpect(jsonPath("$.longitud", closeTo(-68.8272, 0.0001)));

        mockMvc.perform(get("/api/reservas/grilla")
                        .param("complejoId", String.valueOf(mixto.getId()))
                        .param("fecha", fechaMixto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canchas[*].duracionMinutos", hasItem(90)))
                .andExpect(jsonPath("$.canchas[*].duracionMinutos", hasItem(120)))
                .andExpect(jsonPath("$.canchas[*].slots[1].horaInicio", hasItem("15:30:00")))
                .andExpect(jsonPath("$.canchas[*].slots[1].horaInicio", hasItem("16:00:00")));
    }
}
