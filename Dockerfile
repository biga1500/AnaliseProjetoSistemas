FROM node:22-alpine AS frontend
WORKDIR /app/web
COPY web/package*.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY pom.xml ./
COPY src ./src
COPY --from=frontend /app/web/dist/ ./src/main/resources/static/
RUN mvn -B package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /app/target/ppa.jar /app/ppa.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60"
ENV PPA_SECURE_COOKIES=true
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/ppa.jar"]
