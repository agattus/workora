FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
    && useradd --system --create-home workora
COPY --from=build /workspace/target/workora-backend-0.1.0-SNAPSHOT.jar /app/app.jar
RUN mkdir -p /app/var/storage /app/var/mail-outbox && chown -R workora:workora /app
USER workora
EXPOSE 8080
ENV WORKORA_STORAGE_DIR=/app/var/storage
ENV WORKORA_MAIL_OUTBOX_DIR=/app/var/mail-outbox
HEALTHCHECK --interval=20s --timeout=5s --retries=8 CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
