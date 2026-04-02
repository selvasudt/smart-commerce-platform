FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace
RUN apk add --no-cache maven

# Copy parent POM and patch it to only include the modules we need
COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY common/src common/src
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY api-gateway/src api-gateway/src

# Remove module declarations that don't exist in this build context
# Then build common + this service
RUN sed -i '/<modules>/,/<\/modules>/d' pom.xml && \
    mvn -pl common install -DskipTests -q && \
    mvn -pl api-gateway package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=builder /workspace/api-gateway/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-Xms256m", "-Xmx512m", "-jar", "app.jar"]
