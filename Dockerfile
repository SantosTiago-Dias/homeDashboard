FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src/main src/main
RUN mvn -B -q package -Dmaven.test.skip=true

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN adduser -S -H app
COPY --from=build /app/target/homeDashboard-*.jar app.jar
USER app
CMD ["java", "-jar", "app.jar"]
