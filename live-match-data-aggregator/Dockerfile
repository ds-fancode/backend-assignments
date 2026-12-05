FROM maven:3.8-openjdk-11-slim AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -q
COPY src ./src
RUN mvn package -DskipTests -q

FROM openjdk:11-jre-slim
WORKDIR /app
COPY --from=build /app/target/live-match-data-aggregator-1.0.0.jar app.jar
COPY --from=build /app/target/classes /app/classes
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
