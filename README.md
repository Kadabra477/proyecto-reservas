# Sistema de Reservas de Complejos Deportivos 🏟️

Una solución Full-Stack moderna para la gestión eficiente de turnos y predios deportivos, desarrollada con las últimas tecnologías del mercado.

## 🚀 Tecnologías Utilizadas

### Backend
* **Java 21**: Aprovechando las últimas mejoras de rendimiento y lenguaje.
* **Spring Boot 3.x**: Framework base para la creación de la API REST.
* **Spring Data JPA / Hibernate**: Para la persistencia y gestión de la base de datos.
* **PostgreSQL**: Motor de base de datos relacional.

### Frontend
* **React.js**: Biblioteca principal para una interfaz de usuario dinámica y reactiva.
* **Axios**: Para la comunicación fluida con la API del backend.
* **CSS Moderno**: Diseño responsivo adaptable a dispositivos móviles.

### Infraestructura y Despliegue
* **Backend**: Desplegado en **Render**.
* **Frontend**: Desplegado en **Vercel**.
* **IDE**: IntelliJ IDEA (Backend) y VS Code (Frontend).

## ✨ Características Principales
- **Gestión de Reservas**: Sistema de calendario interactivo para seleccionar fechas y horarios.
- **Catálogo de Complejos**: Visualización de canchas disponibles, precios y servicios adicionales.
- **Panel de Usuario**: Historial de reservas realizadas y gestión de datos personales.
- **API RESTful**: Backend robusto con endpoints optimizados.

## 🛠️ Instalación y Configuración Local

### Requisitos previos
- Java 21 JDK
- Node.js y npm
- PostgreSQL

### Pasos para el Backend
1. Clonar el repositorio.
2. Configurar el archivo `src/main/resources/application.properties` con tus credenciales de base de datos.
3. Ejecutar `./mvnw install`.
4. Iniciar la aplicación desde el IDE o con `mvn spring-boot:run`.

### Pasos para el Frontend
1. Navegar a la carpeta del frontend.
2. Ejecutar `npm install`.
3. Crear un archivo `.env` con la URL de tu API local: `REACT_APP_API_URL=http://localhost:8080`.
4. Ejecutar `npm start`.

## 🌐 Enlaces de Interés
- **App en Vivo (Frontend):** [https://proyecto-reservas-frontend.vercel.app/]
- **API (Backend):** [https://proyecto-reservas-jsw5.onrender.com]
