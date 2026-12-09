# syntax=docker/dockerfile:1
# Build context is the repository root (the build needs proto/, contract/ and config/):
#   docker build -f expense-service/Dockerfile -t expense-service .

# ---------- Stage 1: build ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl expense-service -am package -DskipTests

# ---------- Stage 2: runtime ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
COPY --from=build /workspace/expense-service/target/app.jar app.jar
# OpenTelemetry Java agent (copied by maven-dependency-plugin during the build)
COPY --from=build /workspace/expense-service/target/otel/opentelemetry-javaagent.jar opentelemetry-javaagent.jar
USER app

EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=45s --retries=3 \
  CMD wget -qO- http://localhost:8080/healthz/live || exit 1

ENTRYPOINT ["java", "-javaagent:/app/opentelemetry-javaagent.jar", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
