# Stage 1: build the React application
FROM node:22-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# Stage 2: build the Spring Boot application (the tests need MySQL, they run before)
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /backend
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
RUN mvn -q -B package -DskipTests

# Stage 3: only Java, the jar and the built frontend
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /backend/target/incidentmind.jar app.jar
COPY --from=frontend /frontend/dist ./static
ENV STATIC_DIR=/app/static PRODUCTION=true JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70"
# ONNX Runtime sends usage data to Microsoft by default. This turns it off.
ENV ORT_DISABLE_TELEMETRY=1
# Do not run the application as root
RUN useradd --system --uid 10001 appuser
USER appuser
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s \
  CMD curl -sf http://localhost:${PORT:-8000}/api/health || exit 1
# Flyway updates the database at the start
ENTRYPOINT ["java", "-jar", "app.jar"]
