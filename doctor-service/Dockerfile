# Build from the project root, so common/ is inside the build context:
#   docker build -f doctor-service/Dockerfile -t medirandevu/doctor-service .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Maven wrapper from the root
COPY mvnw ./
COPY .mvn .mvn
RUN chmod +x mvnw

# 1) common first: the service depends on it (installed into this stage's ~/.m2)
COPY common common
RUN ./mvnw -q -f common/pom.xml install -DskipTests

# 2) dependencies of the service, in their own layer: rebuilt only when pom.xml changes
COPY doctor-service/pom.xml doctor-service/pom.xml
RUN ./mvnw -q -f doctor-service/pom.xml dependency:go-offline

# 3) the code
COPY doctor-service/src doctor-service/src
RUN ./mvnw -q -f doctor-service/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 spring
USER spring

COPY --from=build /app/doctor-service/target/*.jar app.jar

EXPOSE 8084
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
