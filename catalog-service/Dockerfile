FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

# curl lets Compose check the service's /health endpoint.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Run Maven package from the repository root before building this image.
COPY target/catalog-service.jar ./app.jar
COPY target/dependency/ ./lib/

EXPOSE 8081

CMD ["java", "-cp", "app.jar:lib/*", "com.bookstore.catalog.CatalogApplication"]
