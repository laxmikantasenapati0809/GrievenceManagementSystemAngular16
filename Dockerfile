FROM node:22.22.3 AS frontend
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build
FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /app
COPY backend/ .
COPY --from=frontend /app/dist/gms/ src/main/resources/static/
RUN mvn -B -DskipTests package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=backend /app/target/gms-1.0.0.jar app.jar
RUN useradd -r -u 10001 civicflow
USER 10001
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
