# Build from the repository root: docker build -f server/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests -pl server -am package

FROM eclipse-temurin:21-jre-alpine
COPY --from=build /src/server/target/server-*.jar /app.jar
USER nobody
EXPOSE 8080 8081
ENTRYPOINT ["java", "-jar", "/app.jar"]
