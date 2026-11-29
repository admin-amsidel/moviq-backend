# Moviq backend image for Render (Docker runtime). Copyright (c) 2026 IANEL Technologies. All rights reserved.

# ---- Build stage: compiles the jar ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# .mvn/ is not copied, so the build uses Maven Central directly (no corporate mirror, no wrapper download)
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- Run stage: small image with just the JRE + jar, as a non-root user ----
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /app/target/moviq-backend-*.jar app.jar
USER app
# Render passes PORT; application.properties uses server.port=${PORT:8080}
EXPOSE 8080
# Memory and garbage collector for a Render instance with 2 CPU / 4 GB. The heap gets 70%; metaspace, code cache and
# thread stacks come on top, so they get ceilings. On running out of memory exit at once so Render restarts a clean copy.
# JVM_OPTS replaces these on Render without a rebuild; for a small instance (512 MB, 1 CPU) use:
#   -XX:MaxRAMPercentage=55 -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=64m -Xss512k -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError
# JAVA_OPTS adds further options after these.
ENV JVM_OPTS="-XX:MaxRAMPercentage=70 -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=128m -XX:+UseG1GC -XX:MaxGCPauseMillis=200 -XX:+ExitOnOutOfMemoryError"
ENV JAVA_OPTS=""
ENTRYPOINT ["sh", "-c", "exec java $JVM_OPTS $JAVA_OPTS -jar app.jar"]
