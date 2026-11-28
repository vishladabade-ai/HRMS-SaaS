# Build the jar first:  ./mvnw -pl services/identity-service -am package -DskipTests
# Then from backend/:   docker build -f services/identity-service/Dockerfile -t hrms/identity-service .

FROM eclipse-temurin:21-jre-alpine AS extract
WORKDIR /work
COPY services/identity-service/target/identity-service.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S -g 10001 hrms && adduser -S -u 10001 -G hrms hrms
WORKDIR /app
COPY --from=extract /work/extracted/dependencies/ ./
COPY --from=extract /work/extracted/spring-boot-loader/ ./
COPY --from=extract /work/extracted/snapshot-dependencies/ ./
COPY --from=extract /work/extracted/application/ ./
USER 10001
EXPOSE 8083
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
