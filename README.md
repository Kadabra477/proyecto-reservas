# Sistema de Reservas de Complejos Deportivos 🏟️

Una solución Full-Stack para la gestión eficiente de turnos y predios deportivos, desarrollada con **Java, Spring Boot y React**.

El sistema permite gestionar complejos deportivos, canchas, usuarios y reservas, ofreciendo una plataforma para consultar disponibilidad y realizar reservas de espacios deportivos.

> **Nota:** La aplicación actualmente utiliza **PostgreSQL** como base de datos relacional mediante Spring Data JPA/Hibernate. Para esta etapa del Proyecto Final Integrador se realiza el **modelado conceptual utilizando MongoDB**, aplicando un enfoque NoSQL orientado a documentos.

---

# 📌 1. Definición del Dominio del Problema

## Descripción del proyecto

El proyecto consiste en una plataforma web destinada a la **gestión y reserva de canchas y espacios deportivos**.

El sistema permite a los usuarios consultar los complejos deportivos disponibles, visualizar las canchas ofrecidas, conocer sus precios y servicios, consultar los horarios disponibles y realizar reservas.

Además, el sistema contempla la administración de la información relacionada con los complejos deportivos y las reservas realizadas.

El proyecto está desarrollado bajo una arquitectura Full-Stack:

```text
┌─────────────────────────┐
│       React.js          │
│        Frontend         │
└────────────┬────────────┘
             │
             │ HTTP / REST
             ▼
┌─────────────────────────┐
│      Spring Boot        │
│       Backend           │
│         Java            │
└────────────┬────────────┘
             │
             ▼
┌─────────────────────────┐
│       Persistencia      │
│                         │
│ PostgreSQL / MongoDB    │
└─────────────────────────┘
```

Para la implementación actual se utiliza PostgreSQL. Sin embargo, para el Proyecto Final Integrador se plantea una alternativa de persistencia utilizando **MongoDB**, con el objetivo de analizar cómo se podría representar el dominio mediante documentos.

---

## Problema que busca resolver

La gestión de reservas de complejos deportivos puede realizarse mediante llamadas telefónicas, mensajes o sistemas que no permiten consultar fácilmente la disponibilidad de las canchas.

Esto puede generar problemas como:

* Dificultad para conocer los horarios disponibles.
* Posibilidad de superposición de reservas.
* Falta de información centralizada.
* Dificultad para administrar las canchas.
* Falta de un historial organizado de reservas.
* Mayor tiempo necesario para gestionar un turno.

El sistema busca centralizar este proceso mediante una plataforma web que permita consultar la oferta deportiva y realizar reservas de manera sencilla.

---

## Rol de la base de datos

La base de datos cumple un papel fundamental dentro de la aplicación, ya que permite almacenar y recuperar la información necesaria para el funcionamiento del sistema.

Entre los principales datos se encuentran:

* Usuarios.
* Complejos deportivos.
* Canchas.
* Reservas.
* Horarios.
* Precios.
* Servicios y características de las instalaciones.

En el modelo NoSQL propuesto, MongoDB permitirá representar esta información mediante **colecciones y documentos**, adaptando la estructura de los datos a los patrones de acceso de la aplicación.

---

# 📚 2. Modelado Conceptual Orientado a Documentos

Para el modelo MongoDB se proponen las siguientes colecciones principales:

```text
usuarios
complejos
canchas
reservas
```

La propuesta se diseñó teniendo en cuenta principalmente cómo la aplicación consultará y utilizará los datos.

---

# 👤 2.1 Colección `usuarios`

La colección `usuarios` almacenará la información de las personas que utilizan la plataforma.

### Documento de ejemplo

```json
{
  "_id": "usuario_001",
  "nombre": "Juan",
  "apellido": "Pérez",
  "email": "juanperez@email.com",
  "telefono": "2615555555",
  "rol": "CLIENTE"
}
```

### Campos principales

| Campo      | Tipo   | Descripción                     |
| ---------- | ------ | ------------------------------- |
| `_id`      | String | Identificador único del usuario |
| `nombre`   | String | Nombre del usuario              |
| `apellido` | String | Apellido del usuario            |
| `email`    | String | Correo electrónico              |
| `telefono` | String | Número telefónico               |
| `rol`      | String | Rol dentro del sistema          |

Los roles principales pueden ser:

```text
CLIENTE
ADMINISTRADOR
```

Los usuarios se mantienen en una colección independiente debido a que poseen información propia y pueden realizar múltiples reservas.

---

# 🏟️ 2.2 Colección `complejos`

La colección `complejos` almacenará la información de los establecimientos deportivos.

### Documento de ejemplo

```json
{
  "_id": "complejo_001",
  "nombre": "Complejo Deportivo Mendoza",
  "descripcion": "Complejo deportivo con canchas de fútbol y pádel",

  "direccion": {
    "calle": "Avenida San Martín",
    "numero": 1500,
    "ciudad": "Mendoza",
    "provincia": "Mendoza"
  },

  "contacto": {
    "telefono": "2615551234",
    "email": "contacto@complejomendoza.com"
  },

  "servicios": [
    "Estacionamiento",
    "Vestuario",
    "Iluminación",
    "Bar"
  ],

  "activo": true
}
```

## Datos embebidos

Dentro del documento del complejo se decidió utilizar **embedded documents** para representar:

* Dirección.
* Información de contacto.

Por ejemplo:

```json
{
  "direccion": {
    "calle": "Avenida San Martín",
    "numero": 1500,
    "ciudad": "Mendoza",
    "provincia": "Mendoza"
  }
}
```

Estos datos están directamente relacionados con el complejo y normalmente serán consultados junto con él.

Por esta razón, no resulta conveniente crear colecciones independientes para la dirección o los datos de contacto.

---

# ⚽ 2.3 Colección `canchas`

La colección `canchas` almacenará las distintas canchas disponibles.

### Documento de ejemplo

```json
{
  "_id": "cancha_001",
  "complejoId": "complejo_001",
  "nombre": "Cancha 1",
  "deporte": "FUTBOL",
  "tipo": "FUTBOL_5",
  "capacidad": 10,
  "precioHora": 15000,

  "caracteristicas": [
    "Césped sintético",
    "Iluminación",
    "Vestuario"
  ],

  "activa": true
}
```

La cancha mantiene una referencia al complejo mediante:

```text
complejoId
```

Conceptualmente:

```text
canchas.complejoId → complejos._id
```

## Justificación

Las canchas se almacenan en una colección independiente porque poseen información propia y pueden ser consultadas o modificadas independientemente del complejo.

Además, un complejo puede tener múltiples canchas.

Si la información completa del complejo se almacenara dentro de cada cancha, existiría una duplicación innecesaria de datos.

Por ejemplo, si cambiara la dirección del complejo, habría que actualizar varios documentos.

Mediante una referencia se evita esta duplicación.

---

# 📅 2.4 Colección `reservas`

La colección `reservas` representa las reservas realizadas por los usuarios.

### Documento de ejemplo

```json
{
  "_id": "reserva_001",

  "usuarioId": "usuario_001",

  "canchaId": "cancha_001",

  "complejoId": "complejo_001",

  "fecha": "2026-09-10",

  "horario": {
    "inicio": "18:00",
    "fin": "19:00"
  },

  "cancha": {
    "nombre": "Cancha 1",
    "deporte": "FUTBOL",
    "tipo": "FUTBOL_5"
  },

  "complejo": {
    "nombre": "Complejo Deportivo Mendoza"
  },

  "precio": 15000,

  "estado": "CONFIRMADA",

  "fechaCreacion": "2026-08-19T04:00:00"
}
```

---

# 🧩 3. Decisión arquitectónica: Embedded Documents vs References

Una de las principales decisiones del modelo consiste en determinar qué información debe estar **anidada** y qué información debe ser **referenciada**.

La decisión se tomó teniendo en cuenta:

* Cómo se consultará la información.
* Frecuencia de lectura.
* Independencia de los datos.
* Posibilidad de duplicación.
* Necesidad de mantener la consistencia.
* Cantidad de información almacenada.

---

## 3.1 Información embebida

Se utilizarán documentos embebidos cuando los datos:

* Sean pequeños.
* Estén directamente relacionados con el documento principal.
* Normalmente se consulten junto con dicho documento.
* No necesiten existir independientemente.

### Complejo

```json
{
  "direccion": {
    "calle": "Avenida San Martín",
    "numero": 1500,
    "ciudad": "Mendoza",
    "provincia": "Mendoza"
  }
}
```

La dirección pertenece directamente al complejo.

### Reserva

```json
{
  "horario": {
    "inicio": "18:00",
    "fin": "19:00"
  }
}
```

El horario forma parte de la reserva y no necesita existir como entidad independiente.

También se incluye dentro de la reserva una pequeña representación de la cancha y del complejo:

```json
{
  "cancha": {
    "nombre": "Cancha 1",
    "deporte": "FUTBOL",
    "tipo": "FUTBOL_5"
  },

  "complejo": {
    "nombre": "Complejo Deportivo Mendoza"
  }
}
```

Esto permite obtener rápidamente la información necesaria para mostrar una reserva.

---

# 🔗 3.2 Información referenciada

Se utilizarán referencias para entidades que tengan una existencia independiente dentro del sistema.

Una reserva tendrá referencias a:

```json
{
  "usuarioId": "usuario_001",
  "canchaId": "cancha_001",
  "complejoId": "complejo_001"
}
```

Las relaciones serían:

```text
reserva.usuarioId  → usuarios._id

reserva.canchaId   → canchas._id

reserva.complejoId → complejos._id

cancha.complejoId  → complejos._id
```

## Justificación

Los usuarios, las canchas y los complejos poseen información propia y pueden participar en múltiples operaciones.

Por ejemplo:

* Un usuario puede realizar muchas reservas.
* Un complejo puede tener muchas canchas.
* Una cancha puede tener muchas reservas a lo largo del tiempo.

Por este motivo, no sería conveniente copiar toda la información de estas entidades dentro de cada documento de reserva.

Las referencias reducen la redundancia y permiten mantener la información principal en un único lugar.

---

# 🔎 4. Patrones de acceso y consultas previstas

El modelo fue diseñado teniendo en cuenta las consultas que realizará la aplicación.

## Obtener complejos activos

```javascript
db.complejos.find({
  activo: true
})
```

Permitirá mostrar los complejos disponibles.

---

## Obtener las canchas de un complejo

```javascript
db.canchas.find({
  complejoId: "complejo_001",
  activa: true
})
```

Permitirá mostrar las canchas disponibles dentro de un complejo.

---

## Buscar canchas por deporte

```javascript
db.canchas.find({
  deporte: "FUTBOL",
  activa: true
})
```

Permitirá filtrar las canchas según el deporte.

---

## Obtener reservas de un usuario

```javascript
db.reservas.find({
  usuarioId: "usuario_001"
})
```

Permitirá mostrar el historial de reservas de un usuario.

---

## Obtener reservas de una cancha en una fecha

```javascript
db.reservas.find({
  canchaId: "cancha_001",
  fecha: "2026-09-10",
  estado: "CONFIRMADA"
})
```

Esta consulta permitirá conocer qué horarios están ocupados.

---

## Consultar disponibilidad

A partir de las reservas existentes para una determinada cancha y fecha, el backend podrá determinar cuáles son los horarios disponibles.

Esto permitirá evitar que dos usuarios realicen una reserva para la misma cancha y horario.

---

# 🗂️ 5. Resumen de la estructura

La estructura conceptual propuesta es:

```text
usuarios
   │
   │ usuarioId
   ▼
reservas
   │
   ├──────── canchaId ───────► canchas
   │                              │
   │                              │ complejoId
   │                              ▼
   └──────── complejoId ─────► complejos
```

### Embedded Documents

```text
complejos
 ├── direccion
 └── contacto

reservas
 ├── horario
 ├── información básica de cancha
 └── información básica de complejo
```

### References

```text
reservas.usuarioId  → usuarios._id

reservas.canchaId   → canchas._id

reservas.complejoId → complejos._id

canchas.complejoId  → complejos._id
```

---

# 🧠 6. Fundamentación de la lógica NoSQL

El modelo propuesto aprovecha las características de MongoDB como base de datos orientada a documentos.

A diferencia de un modelo relacional tradicional, la estructura no se diseñó únicamente pensando en las relaciones entre entidades, sino principalmente en **cómo la aplicación consumirá los datos**.

La información que se consulta frecuentemente junto con una entidad se almacena de manera embebida.

Por ejemplo, la dirección forma parte del documento del complejo porque normalmente se necesita cuando se consulta dicho complejo.

De manera similar, el horario de una reserva se almacena dentro de la propia reserva.

Por otro lado, las entidades que tienen una existencia independiente se mantienen en colecciones separadas y se relacionan mediante referencias.

Esto permite reducir la duplicación de información y mantener una mejor consistencia de los datos.

De esta manera, el modelo busca encontrar un equilibrio entre:

```text
Lecturas eficientes
        +
Menor duplicación
        +
Mantenimiento de la información
        +
Flexibilidad del modelo documental
```

---

# 🛠️ 7. Tecnologías Utilizadas

## Backend

* **Java 21**: Lenguaje principal del backend.
* **Spring Boot 3.x**: Framework utilizado para la creación de la API REST.
* **Spring Data JPA / Hibernate**: Utilizado actualmente para la persistencia relacional.
* **PostgreSQL**: Base de datos utilizada actualmente por la aplicación.

## Frontend

* **React.js**: Biblioteca utilizada para la interfaz de usuario.
* **Axios**: Utilizado para la comunicación con la API.
* **CSS**: Diseño de la interfaz.

## Modelado NoSQL

* **MongoDB**: Base de datos NoSQL utilizada como propuesta de modelado documental para esta etapa del Proyecto Final Integrador.

## Infraestructura y despliegue

* **Backend:** Render.
* **Frontend:** Vercel.
* **IDE Backend:** IntelliJ IDEA.
* **IDE Frontend:** Visual Studio Code.
* **Control de versiones:** Git / GitHub.

---

# ✨ 8. Características Principales

* **Gestión de Reservas:** Sistema de calendario para seleccionar fechas y horarios.
* **Catálogo de Complejos:** Visualización de complejos y canchas disponibles.
* **Información de Canchas:** Consulta de precios, características y servicios.
* **Panel de Usuario:** Historial de reservas y gestión de información personal.
* **API RESTful:** Backend desarrollado con Spring Boot.
* **Modelo NoSQL:** Propuesta de arquitectura documental utilizando MongoDB.

---

# 🛠️ 9. Instalación y Configuración Local

## Requisitos previos

* Java 21 JDK.
* Node.js y npm.
* PostgreSQL.

## Backend

1. Clonar el repositorio.

2. Configurar:

```text
src/main/resources/application.properties
```

con las credenciales de la base de datos.

3. Ejecutar:

```bash
./mvnw install
```

4. Iniciar la aplicación desde el IDE o mediante:

```bash
mvn spring-boot:run
```

## Frontend

1. Navegar a la carpeta del frontend.

2. Instalar las dependencias:

```bash
npm install
```

3. Crear el archivo `.env` con la URL de la API:

```text
REACT_APP_API_URL=http://localhost:8080
```

4. Ejecutar:

```bash
npm start
```

---

# 🌐 10. Enlaces

* **App en Vivo:** https://proyecto-reservas-frontend.vercel.app/
* **API Backend:** https://proyecto-reservas-jsw5.onrender.com

---

# 📁 11. Repositorio

Este repositorio corresponde al proyecto completo y será utilizado como espacio de trabajo y portafolio durante el desarrollo del Proyecto Final Integrador.

**Regla de la cátedra: 1 Proyecto = 1 Repositorio.**

El repositorio deberá mantenerse **público** para permitir la evaluación del proyecto.

---

# 👨‍💻 Proyecto Final Integrador

**Sistema de Reservas de Complejos Deportivos**

Proyecto académico orientado al desarrollo de una solución Full-Stack y al análisis de una alternativa de persistencia utilizando MongoDB.
