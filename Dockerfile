FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Cached until pom.xml changes
RUN sh mvnw -B -q dependency:go-offline
COPY src src
# Tests run in CI: embedded PostgreSQL refuses to start as root
RUN sh mvnw -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/api-gateway-*.jar extract --layers --destination extracted \
 && mv extracted/application/api-gateway-*.jar extracted/application/app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
USER app
ENV SPRING_PROFILES_ACTIVE=prod
# 8080 serves traffic; 9090 serves health and metrics and must stay internal
EXPOSE 8080 9090
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s \
  CMD wget -qO- http://127.0.0.1:9090/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
