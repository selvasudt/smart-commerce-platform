FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace
RUN apk add --no-cache maven

COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY common/src common/src
COPY search-service/pom.xml search-service/pom.xml
COPY search-service/src search-service/src

RUN sed -i '/<modules>/,/<\/modules>/d' pom.xml && \
    mvn -pl common install -DskipTests -q && \
    mvn -pl search-service package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=builder /workspace/search-service/target/*.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-Xms256m", "-Xmx512m", "-jar", "app.jar"]
