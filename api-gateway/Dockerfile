FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

# curl lets Compose check the service's /health endpoint.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Run Maven package from the repository root before building this image.
COPY target/api-gateway.jar ./app.jar
COPY target/dependency/ ./lib/

EXPOSE 8080

CMD ["java", "-cp", "app.jar:lib/*", "com.bookstore.gateway.GatewayApplication"]
