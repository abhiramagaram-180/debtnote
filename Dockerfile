# 1. Build the React page
FROM node:24-alpine AS page
WORKDIR /page
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2. Build the Java app with the page inside it, so one program serves both
FROM maven:3.9-eclipse-temurin-25 AS app
WORKDIR /app
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=page /page/dist ./src/main/resources/static
RUN mvn -q -DskipTests package

# 3. Keep only what is needed to run
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=app /app/target/backend-0.0.1-SNAPSHOT.jar app.jar
USER nobody
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]
