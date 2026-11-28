# PioneerLab: build the production jar (Vaadin frontend included), then run it on a small JRE image.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
# maven wrapper + pom first, so the dependencies are cached as long as the pom does not change
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY package.json package-lock.json tsconfig.json types.d.ts vite.config.ts ./
COPY src src
# the Vaadin plugin downloads its own node.js and builds the frontend bundle
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --system --create-home pioneer && mkdir /data && chown pioneer /data
WORKDIR /app
COPY --from=build /app/target/pioneerlab-*.jar app.jar
USER pioneer
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
