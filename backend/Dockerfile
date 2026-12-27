FROM eclipse-temurin:25.0.5.1_2-jdk-noble AS build
WORKDIR /workspace

# Maven 3.10.3 se instala desde la distribución oficial de Apache con verificación
# SHA-512. La descarga del wrapper desde Maven Central responde 429 en los runners
# compartidos y el fallback a Java tampoco funciona; la versión es la aprobada.
ARG MAVEN_VERSION=3.10.3
ARG MAVEN_SHA512=7d3df2acfb4fd2a6e0e2bd19509e336484cc7c205e6c26bdba4cf5656a6513ee64d97e8de0350eb484b8e905c9b4b0058b9a14086293fed788599b593a3c16ff
RUN apt-get update \
    && apt-get install --yes --no-install-recommends curl ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && curl -fsSL -o /tmp/maven.tar.gz \
       "https://dlcdn.apache.org/maven/maven-3/${MAVEN_VERSION}/binaries/apache-maven-${MAVEN_VERSION}-bin.tar.gz" \
    && echo "${MAVEN_SHA512}  /tmp/maven.tar.gz" | sha512sum --check --status \
    && mkdir -p /opt \
    && tar -xzf /tmp/maven.tar.gz -C /opt \
    && ln -s "/opt/apache-maven-${MAVEN_VERSION}" /opt/maven \
    && rm /tmp/maven.tar.gz
ENV PATH="/opt/maven/bin:${PATH}"

COPY pom.xml .
COPY src/ src/
COPY --from=api-contract /openapi.yaml /docs/api/openapi.yaml
RUN mvn --batch-mode --no-transfer-progress verify

FROM eclipse-temurin:25.0.5.1_2-jre-noble
WORKDIR /app
COPY --from=build /workspace/target/navispace.jar ./navispace.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/navispace.jar"]
