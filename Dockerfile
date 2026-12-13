# Etapa 1: compilar con Maven
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

# Etapa 2: imagen de ejecucion
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/tickets-1.0.0.jar app.jar
# El wallet de la Autonomous Database se monta como volumen en /app/wallet
RUN mkdir -p /app/wallet
ENV TNS_ADMIN=/app/wallet
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
