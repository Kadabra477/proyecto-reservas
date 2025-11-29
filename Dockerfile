# -------------------------------------------------------------
# Etapa 1: Builder (Maven + JDK 17)
# -------------------------------------------------------------
FROM maven:3-openjdk-17 AS builder

# Crear directorio de trabajo
WORKDIR /app

# Copiar pom.xml y descargar dependencias
COPY pom.xml .
RUN mvn -q dependency:go-offline

# Copiar el código fuente completo
COPY src ./src

# Compilar y empaquetar el proyecto (salida: .jar)
RUN mvn -q clean package -DskipTests


# -------------------------------------------------------------
# Etapa 2: Runtime (OpenJDK 17 slim)
# -------------------------------------------------------------
FROM openjdk:17-slim

# Crear directorio de trabajo en el contenedor final
WORKDIR /app

# Copiar el JAR generado desde la etapa builder
COPY --from=builder /app/target/*.jar app.jar

# Exponer el puerto si tu app usa alguno (opcional)
# EXPOSE 8080

# Comando de ejecución
ENTRYPOINT ["java", "-jar", "app.jar"]
