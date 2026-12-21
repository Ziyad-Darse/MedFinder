# Stage 1: Compile Java 22 backend and collect runtime dependencies using Maven Wrapper
FROM eclipse-temurin:22-jdk-jammy AS build

WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn ./.mvn

RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src ./src

RUN ./mvnw -B -q -DskipTests compile dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/dependency

# Stage 2: Minimal Java 22 JRE runtime image
FROM eclipse-temurin:22-jre-jammy

WORKDIR /app

RUN groupadd --system medfinder && useradd --system --gid medfinder medfinder

COPY --from=build /app/target/classes /app/classes
COPY --from=build /app/target/dependency /app/lib

USER medfinder

EXPOSE 8080

CMD ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-cp", "/app/classes:/app/lib/*", "com.medfinder.api.ApiServer"]
