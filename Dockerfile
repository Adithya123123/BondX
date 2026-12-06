# Build stage using pinned Temurin JDK 21 image
FROM eclipse-temurin:21.0.6_7-jdk-alpine AS builder
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

COPY src src
RUN ./mvnw package -DskipTests -B

# Runtime stage using pinned Temurin JRE 21 image
FROM eclipse-temurin:21.0.6_7-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S bondx && adduser -S bondx -G bondx
COPY --from=builder /workspace/target/bondx-pricing-engine-1.0.0.jar app.jar
RUN chown bondx:bondx app.jar

USER bondx
EXPOSE 8080

ENV JAVA_OPTS="-XX:+UseG1GC -XX:MaxGCPauseMillis=100 -Xms256m -Xmx768m"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
