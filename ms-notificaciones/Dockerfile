# syntax=docker/dockerfile:1
# Imagen de ms-notificaciones (puerto 8084). Se usa mvn de la imagen y no mvnw (en Windows mvnw puede tener fin de línea CRLF).

# Etapa 1: compilar (sin pruebas: necesitan las bases de datos)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

# Etapa 2: imagen liviana solo con Java 17
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
ENV TZ=America/Lima
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
