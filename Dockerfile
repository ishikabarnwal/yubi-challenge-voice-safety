# Stage 1: build the React frontend
FROM node:22.23.5-alpine@sha256:1314fb30ec37592d5845e5a160d522c0e680972aa534549940b8d73bde88481a AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json frontend/.npmrc ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# Stage 2: build the Spring Boot jar with the Maven wrapper on Temurin 21.
# The frontend build is copied into the static resources so one jar serves the UI.
FROM eclipse-temurin:21.0.13.1_2-jdk-alpine@sha256:c07bb82e004a166b5d3d63b84ad70e2e822f228505e2e0c0b8dfdc2890d22f13 AS backend
WORKDIR /build
COPY pom.xml mvnw ./
COPY .mvn .mvn
# Download exactly the plugins and dependencies that "package" needs, from the pom alone
RUN --mount=type=cache,target=/root/.m2 chmod +x mvnw \
    && ./mvnw -B -q package -DskipTests -Dspring-boot.repackage.skip=true \
    && rm -rf target
COPY src src
# Compile while the frontend stage is still building
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q compile
COPY --from=frontend /build/frontend/dist src/main/resources/static
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B package -DskipTests \
    && cp target/voiceguard-*.jar /build/app.jar

# Stage 3: run as a non-root user on the Temurin 21 JRE.
# No arguments start the web server; "demo" (or audit/generate/evaluate/benchmark) runs the CLI.
FROM eclipse-temurin:21.0.13.1_2-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70 AS runtime
RUN addgroup -S voiceguard \
    && adduser -S -G voiceguard -h /app -s /sbin/nologin voiceguard \
    && mkdir -p /app/out \
    && chown -R voiceguard:voiceguard /app
WORKDIR /app
COPY --from=backend /build/app.jar /app/app.jar
USER voiceguard
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
