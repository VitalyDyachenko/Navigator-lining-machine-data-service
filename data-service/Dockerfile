FROM maven:3.9-eclipse-temurin-26 AS build
WORKDIR /workspace

COPY pom.xml .
COPY common/pom.xml common/
COPY data-service/pom.xml data-service/
COPY analyst-service/pom.xml analyst-service/

COPY common/src common/src
COPY data-service/src data-service/src
COPY frontend/ data-service/src/main/resources/static/

RUN mvn -pl data-service -am package

FROM eclipse-temurin:26-jre
WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build /workspace/data-service/target/data-service-1.0-SNAPSHOT.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
