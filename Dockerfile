# -------------------------------------------------------------
# Etapa 1: Builder (Maven + JDK 17)
# -------------------------------------------------------------
FROM maven:3-openjdk-17 AS builder

WORKDIR /app

COPY pom.xml .
RUN mvn -q dependency:go-offline

COPY src ./src
RUN mvn -q clean package -DskipTests


# -------------------------------------------------------------
# Etapa 2: Runtime (OpenJDK 17 JDK)
# -------------------------------------------------------------
FROM openjdk:17-jdk

WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar

# EXPOSE 8080   # si querés agregarlo

ENTRYPOINT ["java", "-jar", "app.jar"]
