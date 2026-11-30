FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY libs/contracts/pom.xml libs/contracts/pom.xml
COPY libs/contracts/src libs/contracts/src
COPY apps/api/pom.xml apps/api/pom.xml
COPY apps/worker/pom.xml apps/worker/pom.xml
COPY apps/worker/src apps/worker/src
COPY demo/demo-service/pom.xml demo/demo-service/pom.xml

RUN chmod +x mvnw && ./mvnw -B -pl libs/contracts,apps/worker -DskipTests package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get upgrade -y && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10002 --no-create-home workeruser

WORKDIR /app
COPY --from=build /workspace/apps/worker/target/infracare-worker-*.jar /app/app.jar
USER workeruser
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
