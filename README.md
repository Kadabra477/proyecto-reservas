# DondeJuego — Backend REST API (Spring Boot 3.4.4 / Java 17+)

API REST **stateless**, multi-tenant y transaccional de **DondeJuego**, plataforma integral para la gestión operativa, financiera, comunitaria y reservas en tiempo real de complejos deportivos (Fútbol 5/7/9/11, Pádel, Tenis y Multideporte).

- **Repositorio Frontend (React 18 SPA):** [`Kadabra477/proyecto-reservas-frontend`](https://github.com/Kadabra477/proyecto-reservas-frontend)
- **Variante académica NoSQL (MongoDB 8.0):** [`Kadabra477/reservas-deportivas-nosql`](https://github.com/Kadabra477/reservas-deportivas-nosql)

---

## Arquitectura y Stack Tecnológico

| Capa / Tecnología | Versión / Artefacto Verificado | Función Principal |
| :--- | :--- | :--- |
| **Framework Backend** | Spring Boot `3.4.4` (Java `17+`) | Núcleo REST, DI, `@Scheduled`, validación Jakarta y Tomcat embebido |
| **Seguridad** | Spring Security + `jjwt` `0.12.5` + OAuth2 Client | Autenticación **JWT HMAC-SHA256** (24h), BCrypt, Google OAuth2 y control anti-IDOR |
| **Persistencia SQL** | Spring Data JPA / Hibernate `6.6.11` | **16 entidades `@Entity`** en 3FN y **15 repositorios `JpaRepository`** (`open-in-view=false`) |
| **Base de Datos** | PostgreSQL `15/16` (Prod) + H2 `2.3.232` (Dev/Test) | Soporte dual con fallback local `./data/reservas_db` en `MODE=PostgreSQL` |
| **Pagos Online** | Mercado Pago `sdk-java` `2.2.0` | Preferencias Checkout Pro (seña/total) y conciliación Webhook IPN |
| **Documentos & Media** | iText `5.5.13.3` + AWS SDK S3 `1.12.723` + Thumbnailator `0.4.14` | Comprobantes PDF descargables y carga multimedia S3 con fallback `./uploads/` |
| **Notificaciones** | Spring Mail + SendGrid SMTP (`3000 ms` timeout) | Alta, confirmación, cancelación, alerta de espera y recordatorio 2h antes |
| **OpenAPI Docs** | `springdoc-openapi-starter-webmvc-ui` `2.3.0` | Documentación interactiva en `/swagger-ui.html` |

---

## Capacidades y Módulos Implementados

1. **Motor de Reservas, Grilla y Tarifas Dinámicas:**
   - Grillas dinámicas de `60` o `90` minutos descontando reservas confirmadas, abonos semanales recurrentes (`TurnoFijo`) y bloqueos temporales vigentes.
   - Bloqueo atómico de **10 minutos** durante checkout online con liberación automática cada 5 minutos (`BloqueoTemporalService` `@Scheduled(cron = "0 */5 * * * *")`).
   - Cálculo tarifario exacto con `BigDecimal`: Tarifa Normal, **Horario Pico**, **Horario Valle** (`descuentoHorarioVallePct`), **Cupones** (`CuponDescuento`), **Adicionales** (`Alquiler de Pelota`, etc.) y **Billetera de Créditos** FIFO por complejo (`CreditoJugador`).
   - Máquina de estados finita `EstadoReserva` (15 estados) blindada mediante callback `@PrePersist / @PreUpdate`.
2. **Operación en Recepción, Caja Ciega y Cantina POS:**
   - Turnos de caja por operario (`TurnoCaja`) con apertura, registro de cobros parciales/saldos y **Arqueo Ciego** calculando `efectivoEsperado` vs `efectivoDeclaradoCierre` (`diferencia`).
   - Catálogo de kiosco e insumos (`ProductoCantina`), control de stock e imputación directa de ventas (`VentaCantina`) a un turno activo (`A_LA_CUENTA_TURNO`).
   - Verificación y aprobación/rechazo de comprobantes de transferencia bancaria y **Suspensión Masiva por Lluvia** acreditando saldo a favor automático por predio.
3. **Comunidad, Torneos y Fidelización:**
   - Publicación y cierre de convocatorias **“Me Falta 1”** (`AvisoPartido`), **Lista de Espera** inteligente con notificación automática por email al liberarse un horario (`ListaEsperaTurno`), y gestión de **Torneos** con inscripción pública de equipos, generación algorítmica de **Fixture Round-Robin** (incluyendo fecha libre/bye) y tabla de posiciones recalculada transaccionalmente.

---

## Seguridad y Aislamiento Multi-Tenant (RBAC + Anti-IDOR)

- **Roles (`ERole`):** `ROLE_USER` (Jugador), `ROLE_CLUB_STAFF` (Recepción / Staff asignado a un único `complejoAsignadoId`), `ROLE_COMPLEX_OWNER` (Dueño de uno o más predios) y `ROLE_ADMIN` (Administrador Global).
- **Guardia Centralizada (`ComplejoAccessUtil`):** Valida propiedad (`complejo.propietario.id`) o asignación de staff (`complejoAsignadoId`) en cada endpoint de gestión (reservas, cantina, caja, cupones, torneos, turnos fijos y lluvia), devolviendo `HTTP 403 Forbidden` ante intentos horizontales (anti-IDOR).
- **Anti-Enumeración y Fuerza Bruta:** `/api/auth/login` responde con mensaje neutro uniforme (`"Correo electrónico o contraseña inválidos."` — HTTP `401`) sin filtrar rol ni existencia de cuenta, protegido por `LoginRateLimiterService` (bloqueo temporal de 10 minutos tras 5 fallos consecutivos).

---

## Estructura de Paquetes (`com.example.reservafutbol`)

```text
src/main/java/com/example/reservafutbol/
├── Configuracion/   # SecurityConfig, JWTUtil, JWTAuthenticationFilter, DataSeeder, DotenvLoader, GlobalExceptionHandler, WebConfig, SwaggerConfig
├── Controlador/     # 14 APIs REST (92 endpoints mapeados)
├── DTO/             # 5 contratos DTO tipados (ReservaDTO, ReservaDetalleDTO, PerfilDTO, PagoDTO, AsignarRolesRequest)
├── Modelo/          # 16 entidades @Entity + enums ERole y EstadoReserva
├── Repositorio/     # 15 interfaces JpaRepository con @EntityGraph y JPQL de concurrencia
├── Servicio/        # 20 servicios transaccionales e integradores
└── payload/         # 11 request/response payloads con validación Jakarta (@Valid)
```

### Resumen de Controladores REST (14 Controladores · 92 Endpoints)

| Controlador | Ruta Base | Responsabilidad Principal |
| :--- | :--- | :--- |
| `AuthController` | `/api/auth` | Login neutro, registro, 2FA, reset password, validación JWT y activación Admin |
| `ComplejoControlador` | `/api/complejos` | Catálogo público, búsqueda por deporte/slug, Wizard 5 pasos, layout 3D y config Pico/Valle |
| `ReservaControlador` | `/api/reservas` | Grilla, creación online/manual, PDF iText, transferencias, cobros en caja, lluvia y consulta |
| `PagoController` | `/api/pagos` | Creación de preferencia Mercado Pago Checkout Pro y Webhook IPN (`/notificacion`, `/webhook`) |
| `TurnoFijoControlador` | `/api/turnos-fijos` | Abonos recurrentes semanales por complejo |
| `TurnoCajaControlador` | `/api/caja-turnos` | Apertura/cierre con Arqueo Ciego e historial de caja |
| `CantinaControlador` | `/api/cantina` | CRUD productos/stock e historial/registro de ventas POS |
| `CuponDescuentoControlador` | `/api/cupones` | Validación pública y administración de cupones promocionales |
| `CreditoJugadorControlador` | `/api/creditos` | Consulta de billetera a favor y otorgamiento manual |
| `ListaEsperaControlador` | `/api/lista-espera` | Anotación a franjas completas y consulta de alertas |
| `AvisoPartidoControlador` | `/api/partidos-comunitarios` | Convocatorias abiertas “Me Falta 1” y cierre autorizado |
| `TorneoControlador` | `/api/torneos` | Campeonatos, equipos, Round-Robin fixture, carga de resultados y tabla de posiciones |
| `EstadisticasControlador` | `/api/estadisticas` | Analíticas BI de ocupación, ingresos y demanda (`ADMIN` / `COMPLEX_OWNER`) |
| `UsuarioControlador` | `/api/users` | Perfil `/me` y administración global de cuentas/roles |

---

## Puesta en Marcha Local (Desarrollo y Pruebas)

### Requisitos
- **Java JDK 17+** (compilado y probado en JDK 26)
- **Apache Maven 3.9+**

### 1. Configurar variables de entorno
```bash
cp .env.example .env
```
> En desarrollo local sin PostgreSQL activo, el backend arranca de forma autónoma con **H2 persistente** en `./data/reservas_db` (`MODE=PostgreSQL`).

### 2. Ejecutar tests automatizados (`mvn test`)
```bash
mvn test
```
Suite incluida en `src/test/java/com/example/reservafutbol/` (`ProyectoFutbolApplicationTests` + `SecurityAndBookingTests`, perfil `test` sobre H2 en memoria):
- **8 pruebas de integración MockMvc**: arranque íntegro de contexto, mensaje genérico 401 sin fuga de rol, registro + perfil completo, grilla 90 min + tarifa Pico, máquina de estados con cobro en caja y cancelación sin regresión `@PreUpdate`, aislamiento multi-tenant HTTP 403 anti-IDOR (`Owner2`, `Staff`, `User`), cálculo de posiciones en torneos sin `LazyInitializationException`, y circuito completo de Google Maps + Horario Valle + Cupón + Crédito + Lista de Espera + Fixture + Arqueo Ciego de Caja.

### 3. Levantar servidor API
```bash
mvn spring-boot:run
```
- API REST: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

---

## Despliegue en Producción (Docker / VPS Hostinger)

En el directorio [`deploy/`](deploy/) se incluyen las plantillas listas para servidor Linux con Docker Compose + Nginx + Certbot HTTPS:
- [`deploy/docker-compose.yml`](deploy/docker-compose.yml) — Orquesta `postgres:16-alpine`, `backend` (JDK 17 multi-stage) y `frontend` (Nginx SPA).
- [`deploy/.env.production.example`](deploy/.env.production.example) — Variables requeridas para dominio real, PostgreSQL, JWT, Mercado Pago, SendGrid y S3.
- [`deploy/nginx-hostinger-ssl.conf`](deploy/nginx-hostinger-ssl.conf) — Proxy inverso HTTPS para Hostinger VPS (con soporte `/api/`, `/uploads/`, `/oauth2/` y subida multipart de hasta `20 MB`).

---

## Variables de Entorno Principales

| Variable | Propósito |
| :--- | :--- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_DRIVER`, `DB_DIALECT` | Conexión PostgreSQL en producción (fallback H2 si se omiten) |
| `JWT_SECRET` | Secreto HMAC-SHA256 (>= 32 caracteres) |
| `BACKEND_URL`, `FRONTEND_URL` | Orígenes públicos CORS y URLs de retorno OAuth2 / Mercado Pago |
| `MERCADO_PAGO_ACCESS_TOKEN` | Token Checkout Pro de vendedor |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Credenciales opcionales de Google OAuth2 |
| `SENDGRID_API_KEY`, `SENDGRID_FROM_EMAIL`, `ADMIN_EMAIL` | Configuración SMTP SendGrid |
| `AWS_S3_BUCKET_NAME`, `AWS_REGION_STATIC`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | Bucket S3 opcional (fallback automático `./uploads/`) |
| `APP_SEED_DEMO_DATA`, `ALLOW_DB_RESET` | Sembrado inicial controlado y bloqueo de reseteo global (`false` por defecto) |
