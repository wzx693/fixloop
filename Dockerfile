# FixLoop Dockerfile —— 多阶段构建
# 构建：docker build -t fixloop .
# 运行：docker run --rm -v <被测项目>:/project -e OPENAI_API_KEY=<key> fixloop /project

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY --from=build /build/target/fixloop-*-shaded.jar /app/fixloop.jar
# 运行时需要 mvn 来跑被测项目的测试
COPY --from=build /usr/share/maven /usr/share/maven
ENV MAVEN_HOME=/usr/share/maven
ENV PATH="/usr/share/maven/bin:${PATH}"
# 默认 CLI 入口（CMD 以便云平台覆盖）；Web 部署用 dockerCommand 覆盖：
#   java -Xmx256m -cp /app/fixloop.jar io.fixloop.web.WebMain
CMD ["java", "-jar", "/app/fixloop.jar"]
