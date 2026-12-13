FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY target/order-service.jar ./app.jar
COPY target/dependency/ ./lib/

EXPOSE 8084

CMD ["java", "-cp", "app.jar:lib/*", "com.bookstore.order.OrderApplication"]
