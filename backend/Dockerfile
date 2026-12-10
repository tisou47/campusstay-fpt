# syntax=docker/dockerfile:1
# Tầng build: đóng gói jar, bỏ qua test (CI đã chạy).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package \
    && cp target/campusstay-*.jar /app.jar

# Tầng chạy: chỉ JRE, user không phải root.
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app \
    && mkdir -p /data/uploads && chown app /data/uploads
COPY --from=build /app.jar /app/app.jar
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50" \
    UPLOAD_DIR=/data/uploads
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
