# ---------- Stage 1: build ----------
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
# Copy the POM first so dependency downloads are cached between builds
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Tests need a live database, so they are run on your machine (mvn test), not during the image build
RUN mvn -B -q -DskipTests package

# ---------- Stage 2: run ----------
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --create-home appuser
COPY --from=build /build/target/employee-database-manager.jar app.jar
COPY --from=build /build/target/lib ./lib
RUN mkdir -p /app/logs && chown -R appuser:appuser /app
USER appuser
# Credentials are NOT baked into the image: they are injected as environment variables at run time.
ENTRYPOINT ["java", "-jar", "app.jar"]
