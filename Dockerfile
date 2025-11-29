# ----------------------------------------------------------------------
# ETAPA DE CONSTRUCCIÓN (BUILD STAGE)
# Usaremos la versión más reciente de Maven 3 con OpenJDK 17 (slim para ahorrar espacio).
# Esto asegura que compilamos con la misma versión que usaremos para correr.
# ----------------------------------------------------------------------
FROM maven:3-openjdk-17 AS build

# Establecer el directorio de trabajo dentro del contenedor
WORKDIR /app

# Copiar el archivo de proyecto (pom.xml) y las propiedades si existen
# Esto es para aprovechar el cache de dependencias
COPY pom.xml .
# Opcional: Si tienes un archivo properties.
# COPY .mvn .mvn

# Descargar las dependencias para que solo se recompilen si el pom.xml cambia
RUN mvn dependency:go-offline -B

# Copiar el código fuente
COPY src src

# Empaquetar la aplicación
# La opción -DskipTests es común en la etapa de Docker para correr los tests en otro lugar
RUN mvn package -DskipTests

# ----------------------------------------------------------------------
# ETAPA DE EJECUCIÓN (RUNTIME STAGE)
# Usaremos solo el JRE de OpenJDK 17 (slim para reducir el tamaño final)
# ----------------------------------------------------------------------
FROM openjdk:17-jdk-slim

# Establecer el directorio de trabajo
WORKDIR /app

# Exponer el puerto por defecto de tu aplicación (ejemplo: Spring Boot)
# Reemplaza 8080 con el puerto real si es diferente.
EXPOSE 8080

# Copiar el JAR construido desde la etapa de 'build'
COPY --from=build /app/target/proyecto-reservas-*.jar app.jar

# Comando para ejecutar la aplicación
# El nombre del JAR debe coincidir con el generado por Maven (revisa tu pom.xml si es diferente)
ENTRYPOINT ["java", "-jar", "app.jar"]