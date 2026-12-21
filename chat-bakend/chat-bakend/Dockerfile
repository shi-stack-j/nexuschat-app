# syntax=docker/dockerfile:1

# ---- Build Stage ----
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

# Copy Maven wrapper and pom first to cache dependencies
COPY mvnw mvnw.cmd pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Copy source and SQL bootstrap script (local properties excluded via .dockerignore & pom.xml)
COPY src src
COPY sql/init-schema.sql sql/init-schema.sql
RUN ./mvnw -B -DskipTests package

# ---- Runtime Stage ----
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Run as unprivileged non-root user
RUN addgroup -S nexuschat && adduser -S -G nexuschat nexuschat

COPY --from=build --chown=nexuschat:nexuschat /app/target/chat-bakend-*.jar /app/app.jar

USER nexuschat

ENV PORT=8080
ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=65.0 -XX:MaxMetaspaceSize=128m -Xss512k -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
