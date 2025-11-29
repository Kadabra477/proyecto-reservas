# ----------------------------------------------------------------------
# Stage 1: Build (Usando JDK 17 para la consistencia)
# La imagen 'maven' ya incluye un JDK. Usaremos la versión 3.8.7 con OpenJDK 17 slim.
# Esto asegura que compilamos con la misma versión que usaremos para correr.
# ----------------------------------------------------------------------
FROM maven:3.8.7-openjdk-17-slim AS build

# Establecer el directorio de trabajo dentro del contenedor
WORKDIR /app

# Copiar el archivo de configuración de Maven
COPY pom.xml .

# Copiar el código fuente
COPY src ./src

# Empaquetar la aplicación Spring Boot en un JAR.
# Usamos -U para forzar la actualización de dependencias, lo cual ayuda con errores de caché.
# Usamos -DskipTests para acelerar la construcción si no es necesario correr los tests
RUN mvn clean package -DskipTests -U

# ----------------------------------------------------------------------
# Stage 2: Run (Ejecución de la aplicación)
# Usamos la imagen 'openjdk:17-jdk-slim-buster' que es una etiqueta válida y estable.
# Esto soluciona el error "openjdk:17-jdk-slim: not found".
# ----------------------------------------------------------------------
FROM openjdk:17-jdk-slim-buster
# Nota: La etiqueta '17-jdk-slim-buster' es una variante oficial y estable de la imagen slim.

# Establecer el directorio de trabajo
WORKDIR /app

# Copiar el JAR compilado desde la etapa 'build'
COPY --from=build /app/target/ProyectoFutbol-0.0.1-SNAPSHOT.jar app.jar

# Exponer el puerto por defecto de Spring Boot
EXPOSE 8080

# Definir el comando para ejecutar la aplicación JAR
ENTRYPOINT ["java", "-jar", "app.jar"]