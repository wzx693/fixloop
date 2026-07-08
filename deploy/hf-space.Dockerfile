# Hugging Face Space — FixLoop WebUI（§五.9 线上部署，免信用卡）
#
# 用法：在 HF 创建一个 Docker SDK 的 Space，把本文件内容粘贴为 Space 的 Dockerfile。
# HF Spaces 默认端口 7860；WebMain 读 $PORT，故 ENV PORT=7860。
# 构建时从 GitHub 克隆 fixloop 源码并打包；运行时启动 WebMain（MockLlm 演示模式，
# 无需 API key 即可启动 run / 观察 / HITL 审批）。
FROM maven:3.9-eclipse-temurin-21 AS build
RUN git clone --depth 1 https://github.com/WZX693/fixloop.git /build
WORKDIR /build
RUN mvn -B -q clean package -DskipTests

FROM eclipse-temurin:21-jre
COPY --from=build /build/target/fixloop-*-shaded.jar /app/fixloop.jar
ENV PORT=7860
EXPOSE 7860
CMD ["java", "-Xmx256m", "-cp", "/app/fixloop.jar", "io.fixloop.web.WebMain"]
