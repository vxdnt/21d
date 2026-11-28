FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q package -DskipTests

FROM eclipse-temurin:17-jdk
COPY --from=build /app/target/javasprint-1.0.0.jar /app.jar
ENTRYPOINT ["java","-Xmx200m","-XX:+UseSerialGC","-XX:TieredStopAtLevel=1","-jar","/app.jar"]
