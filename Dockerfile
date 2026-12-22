FROM node:22-bookworm-slim AS ui
WORKDIR /build/ui
COPY ui/ .
RUN npm ci && npm run build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
COPY --from=ui /build/src/main/resources/static/app.js src/main/resources/static/app.js
RUN mvn -B verify
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/flightlens-*.jar app.jar
COPY data/*.csv.gz data/
USER 10001
ENTRYPOINT ["java","-Xmx384m","-jar","app.jar"]
