FROM eclipse-temurin:25.0.5.1_2-jdk-noble AS build
WORKDIR /workspace
# El wrapper solo-script usa wget/curl y recurre a Java cuando no existen; la descarga
# por Java recibe 429 de Maven Central. curl deja disponible la ruta soportada.
RUN apt-get update \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
COPY .mvn/ .mvn/
COPY --chmod=0755 mvnw ./mvnw
COPY pom.xml .
COPY src/ src/
RUN set -eu; \
    for intento in 1 2 3 4 5; do \
      if ./mvnw --version > /dev/null; then break; fi; \
      echo "Descarga de Maven 3.10.3 fallida en el intento $intento"; \
      sleep $((intento * 10)); \
    done; \
    ./mvnw --batch-mode --no-transfer-progress verify

FROM eclipse-temurin:25.0.5.1_2-jre-noble
WORKDIR /app
COPY --from=build /workspace/target/navispace.jar ./navispace.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/navispace.jar"]
