FROM eclipse-temurin:17-jdk-alpine AS build

WORKDIR /workspace

COPY gradle gradle
COPY gradlew build.gradle settings.gradle ./
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew dependencies --no-daemon

COPY src src
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:17-jre-alpine

RUN addgroup -S rootedz && adduser -S rootedz -G rootedz

WORKDIR /app
COPY --from=build /workspace/build/libs/rootedz-api.jar rootedz-api.jar

USER rootedz
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/rootedz-api.jar"]
