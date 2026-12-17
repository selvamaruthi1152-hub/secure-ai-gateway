# Build stage
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .

RUN mvn dependency:go-offline

COPY src ./src

RUN mvn clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build /app/target/secure-ai-gateway-*.jar app.jar

RUN useradd --create-home --shell /bin/false gateway \
    && chown -R gateway:gateway /app

USER gateway

EXPOSE 8000

ENTRYPOINT ["java", "-jar", "app.jar"]
