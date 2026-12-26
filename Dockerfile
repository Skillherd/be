FROM eclipse-temurin:21-jdk-noble AS build

WORKDIR /workspace
COPY gradlew build.gradle settings.gradle ./
COPY gradle/ gradle/
COPY src/main/ src/main/

RUN --mount=type=cache,target=/root/.gradle bash ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre-noble

WORKDIR /app
COPY --from=build /workspace/build/libs/*.jar app.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
