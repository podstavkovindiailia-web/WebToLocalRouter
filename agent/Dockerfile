# Build from the repository root: docker build -f agent/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests -pl agent -am package

FROM eclipse-temurin:21-jre-alpine
COPY --from=build /src/agent/target/agent-*-all.jar /agent.jar
USER nobody
ENTRYPOINT ["java", "-Xmx256m", "-jar", "/agent.jar"]
