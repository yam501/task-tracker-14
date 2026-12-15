FROM maven:3.9.9-eclipse-temurin-17
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package
ENTRYPOINT ["java", "-jar", "target/task-tracker-1.0.0.jar"]
