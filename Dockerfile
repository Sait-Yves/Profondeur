FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /build

COPY pom.xml .
COPY src ./src
COPY web ./web

RUN mvn -B clean package -DskipTests \
    && mkdir -p target/test-classes \
    && javac -encoding UTF-8 -classpath target/classes -d target/test-classes src/test/java/fr/projetpo/EngineSmokeChecks.java \
    && java -ea -classpath target/classes:target/test-classes fr.projetpo.EngineSmokeChecks

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
COPY --from=build /build/target/les-profondeurs-*.jar /app/app.jar

USER app
ENV HOST=0.0.0.0
ENV PORT=8080
EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
