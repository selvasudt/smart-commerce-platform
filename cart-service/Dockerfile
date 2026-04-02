FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace
RUN apk add --no-cache maven

COPY pom.xml .
COPY common/pom.xml common/pom.xml
COPY common/src common/src
COPY cart-service/pom.xml cart-service/pom.xml
COPY cart-service/src cart-service/src

RUN sed -i '/<modules>/,/<\/modules>/d' pom.xml && \
    mvn -pl common install -DskipTests -q && \
    mvn -pl cart-service package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=builder /workspace/cart-service/target/*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-Xms256m", "-Xmx512m", "-jar", "app.jar"]
