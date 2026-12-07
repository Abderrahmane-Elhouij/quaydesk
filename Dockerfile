# Single-container image for hosting platforms (Render, Railway, Fly.io...):
# the Angular build is bundled into the Spring Boot jar and served from the same origin.
# For local development use docker-compose.yml, which runs nginx, the API and PostgreSQL separately.

FROM node:24-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npx ng build --configuration production

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /src
COPY backend/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=web /web/dist/quaydesk-web/browser ./src/main/resources/static
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
# Sized for a 512 MB instance with a small CPU share: serial GC, small thread stacks,
# and C1 only, which starts noticeably faster on a slow CPU.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
COPY --from=api /src/target/quaydesk-api-*.jar quaydesk.jar
# Class data sharing: a training run (no database, see application-cds.yml) records the classes the app
# loads into quaydesk.jsa, which makes later start-ups load them much faster.
RUN java -Djarmode=tools -jar quaydesk.jar extract --destination app && rm quaydesk.jar \
 && java -XX:ArchiveClassesAtExit=app/quaydesk.jsa -Dspring.context.exit=onRefresh -Dspring.profiles.active=cds \
         -jar app/quaydesk.jar
USER app
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app/quaydesk.jsa", "-jar", "app/quaydesk.jar"]
