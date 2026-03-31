# ==========================================
# BUILD STAGE
# ==========================================
FROM maven:3.9.6-eclipse-temurin-21-alpine AS builder

WORKDIR /app

# Копируем pom.xml и зависимости
COPY pom.xml .
RUN mvn dependency:go-offline -B

# ✅ Копируем ИСТОЧНИКИ + УЖЕ СГЕНЕРИРОВАННЫЙ PROTO-КОД (с хоста!)
COPY src ./src
COPY target/generated-sources/protobuf ./target/generated-sources/protobuf

# ✅ Собираем проект: package создаёт JAR, repackage делает его executable
RUN mvn package -DskipTests -B -Dprotobuf.skip=true

# ==========================================
# RUN STAGE
# ==========================================
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Безопасность: не запускаем от root
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

# ✅ Копируем готовый executable JAR (spring-boot-maven-plugin создаёт *-exec.jar или просто app.jar)
COPY --from=builder --chown=spring:spring /app/target/user-service-*.jar app.jar

# Healthcheck (wget, т.к. curl нет в Alpine)
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget -q --spider http://localhost:8081/actuator/health || exit 1

# ✅ Порты
EXPOSE 8081
EXPOSE 9091

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]