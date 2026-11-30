FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY libs/contracts/pom.xml libs/contracts/pom.xml
COPY apps/api/pom.xml apps/api/pom.xml
COPY apps/worker/pom.xml apps/worker/pom.xml
COPY demo/demo-service/pom.xml demo/demo-service/pom.xml
COPY demo/demo-service/src demo/demo-service/src

RUN chmod +x mvnw && ./mvnw -B -pl demo/demo-service -DskipTests package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get upgrade -y && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --no-create-home appuser

WORKDIR /app
COPY --from=build /workspace/demo/demo-service/target/infracare-demo-service-*.jar /app/app.jar
USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
