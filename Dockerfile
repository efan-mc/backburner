# Build: Gradle builds the jar. Only a JDK is needed
FROM eclipse-temurin:21.0.13_9-jdk-noble AS build
WORKDIR /src
COPY gradlew settings.gradle.kts ./
COPY gradle gradle
COPY core/build.gradle.kts core/
COPY app/build.gradle.kts app/
# Warm the Gradle cache from build files only, so code changes don't re-download dependencies.
# A layer, not a cache mount: Railway only takes cache mounts with the service ID hard-coded
RUN ./gradlew --no-daemon help
COPY . .
RUN ./gradlew --no-daemon :app:bootJar -x test
RUN java -Djarmode=tools -jar app/build/libs/app.jar extract --layers --destination /extracted

# Run: JRE only, non-root, layered so a code change only pushes the small application layer
FROM eclipse-temurin:21.0.13_9-jre-noble
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app --no-create-home app
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER app
EXPOSE 8080
# Railway bills by memory used and the container limit is the plan's maximum, so the heap is capped
# outright rather than as a percentage. ~400 MB in total with metaspace, code cache and thread stacks
ENV JAVA_TOOL_OPTIONS="-Xmx256m -XX:+UseSerialGC -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "app.jar"]
