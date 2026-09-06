# syntax=docker/dockerfile:1
# Pinned, not floating (3.9/21-jre-alpine): a floating tag silently pulled a Temurin 21 patch
# whose JIT compiler segfaulted on Spring's ConcurrentReferenceHashMap at startup — non-deterministic,
# not app-code-related. 21.0.11_10 is the patch confirmed stable in this stack; re-pin deliberately,
# not by drifting again, if it ever needs to move.
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp dependency:go-offline -q
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q -DskipTests clean package

FROM eclipse-temurin:21.0.11_10-jre-alpine
RUN addgroup -S spring && adduser -S spring -G spring
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
USER spring:spring
EXPOSE 8761
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
