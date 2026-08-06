# Multi-stage build for any CareerFlow Spring Boot service.
# Usage:
#   docker build --build-arg SERVICE=api-gateway -t careerflow/api-gateway:local .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

ARG SERVICE=api-gateway

COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY shared-common ./shared-common
COPY shared-events ./shared-events
COPY api-gateway ./api-gateway
COPY user-service ./user-service
COPY application-service ./application-service
COPY notification-service ./notification-service
COPY resume-service ./resume-service
COPY interview-service ./interview-service
COPY copilot-service ./copilot-service

RUN chmod +x gradlew && ./gradlew :${SERVICE}:bootJar -x test --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app

ARG SERVICE=api-gateway

COPY --from=build /workspace/${SERVICE}/build/libs/*.jar /app/app.jar

ENV SPRING_PROFILES_ACTIVE=prod

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
