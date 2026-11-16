FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN groupadd --system dlicias && useradd --system --gid dlicias dlicias
COPY --from=build /app/target/dlicias-backend-0.0.1-SNAPSHOT.jar app.jar
USER dlicias
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
