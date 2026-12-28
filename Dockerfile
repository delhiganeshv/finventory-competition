FROM --platform=$BUILDPLATFORM node:24-bookworm-slim AS web
WORKDIR /web
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
ARG VITE_PUBLIC_DEMO=true
RUN npm run build

FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /backend
COPY backend/pom.xml backend/mvnw ./
COPY backend/.mvn/ .mvn/
COPY backend/src/main/ src/main/
COPY --from=web /web/dist/ src/main/resources/static/
RUN sh mvnw -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=builder /backend/target/personal-finance-*.jar app.jar
USER 10001:10001
# Leave native headroom for class metadata, threads, TLS and the JVM under 512 MB.
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx224m -XX:+UseSerialGC -XX:ActiveProcessorCount=1 -XX:MaxDirectMemorySize=32m -XX:ReservedCodeCacheSize=48m"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=240s --retries=3 \
  CMD curl -fsS http://127.0.0.1:${PORT:-8080}/api/v1/auth/method || exit 1
ENTRYPOINT ["java", "-jar", "app.jar", "--spring.profiles.active=prod"]
