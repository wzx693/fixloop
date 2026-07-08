# FixLoop

> 一个以**反馈闭环**为重点维度的 Coding Agent Harness（AI4SE 期末项目 · A 类）。
>
> 核心等式：**Agent = LLM + Harness**。LLM 只决定下一步，FixLoop 负责治理、反馈、停机、记忆——全部是代码，移除真实 LLM 后仍可用 mock 确定性单测。

## 它做什么

把 FixLoop 指向一个有失败 JUnit 测试的 Java 项目，它会：跑测试 → 解析 surefire XML → 分类失败 → 回灌给 LLM → 让 LLM 改源码 → 重跑，直到测试通过或停机。**只允许改 `src/main/**`；动测试文件/pom 触发护栏 + 人工审批（HITL）。**

## 安装

需要 JDK 21+ 与 Maven 3.9+。

```bash
git clone https://github.com/WZX693/fixloop.git fixloop
cd fixloop
mvn package -DskipTests
```

## 运行

### CLI（无 key 时用 mock LLM 演示）

```bash
java -jar target/fixloop-0.1.0-SNAPSHOT-shaded.jar <被测项目目录> [fixloop.yml]
```

### 真实 LLM

```bash
set OPENAI_API_KEY=sk-...     # Windows
java -jar target/fixloop-0.1.0-SNAPSHOT-shaded.jar /path/to/project
```

### Web 仪表盘（HITL 审批，§五.9）

```bash
java -cp target/fixloop-0.1.0-SNAPSHOT-shaded.jar io.fixloop.web.WebMain
# 浏览器打开 http://localhost:7070
```

## 部署

> §五.9 要求线上部署 URL。WebUI 已可本地运行，Docker 部署配置已就绪。

### 本地运行 WebUI

```bash
java -cp target/fixloop-0.1.0-SNAPSHOT-shaded.jar io.fixloop.web.WebMain
# 浏览器打开 http://localhost:7070
```

页面提供"启动 run"按钮（MockLlm 演示 agent 循环）和"批准/拒绝"按钮（HITL 人工审批护栏）。

### 云部署（配置已就绪，受限平台注册要求）

| 配置 | 用途 | 文件 |
|---|---|---|
| Docker 镜像 | CLI 分发 / 云部署 | `Dockerfile` |
| Render Blueprint | 一键部署 WebUI | `render.yaml` |
| HF Spaces | 免信用卡部署 | `deploy/hf-space.Dockerfile` |

**已知限制**：仅支持 Java/JUnit（surefire XML）；需联网调 LLM（mock 模式无需）；Linux x86_64 容器。Render 免费层需绑信用卡（身份验证）；Hugging Face Spaces 国内邮件验证不通。上述部署配置均已编写并验证本地构建，更换平台或获得访问权限后可立即部署。最终部署 URL 待提供。

### Docker 部署（CLI 模式）

```bash
docker build -t fixloop .
docker run --rm -v /path/to/project:/project -e OPENAI_API_KEY=sk-... fixloop java -jar /app/fixloop.jar /project
```

## key 的安全配置

- **主存储（推荐）**：带主密码的加密文件（JCA AES-GCM + PBKDF2）。首次运行引导隐藏录入；`status` 不回显明文；可更新/清除。
- **便利来源**：`.env` / 环境变量（**明文**，进程环境可见——风险见 SPEC §4）。仅作开发期兜底。
- key **绝不**硬编码、不提交 git、不入日志。

## 目录结构

```
src/main/java/io/fixloop/
  model/        数据模型（Action/TestResult/Failure/Classification/...）
  llm/          LlmClient 抽象 + MockLlm + OpenAiCompatibleClient
  loop/         AgentLoop 主循环 + ActionParser + HitlResolver + RunResult
  tools/        ToolDispatcher + 5 工具（read/edit/run_tests/list/grep）
  feedback/     反馈闭环（重点）：TestRunner/FailureParser/FailureClassifier/
                FeedbackInjector/TerminationDecider
  guard/        Guardrail + HitlStateMachine
  memory/       MemoryStore（自实现 JSON 持久化）
  config/       Config + ConfigLoader（YAML）
  cred/         CredentialStore（AES-GCM 加密）
  web/          WebServer（Javalin 仪表盘 + HITL）
  Main.java     CLI 入口
src/test/java/io/fixloop/   120+ mock-LLM 确定性单测 + 3 机制演示
```

## 安全边界

- 护栏只允许写 `src/main/**`；`src/test/**`、`pom.xml`、项目外路径拦截 + HITL。
- 路径规范化防 `../` 与绝对路径逃逸（不调 `toRealPath()`）。
- 已知限制：LLM 改源码"注释掉断言"等语义作弊无法靠路径护栏检测（见 SPEC §10）。

## 测试

```bash
mvn test                                    # 全部 120+ 单测
mvn -Dtest=MechanismDemosTest test          # §A.6 三个机制演示
```

CI：`.gitlab-ci.yml` 含 `unit-test` job（每次 push 跑 `mvn test`）。

## 配置示例

见 `fixloop.yml.example`（测试命令、最大轮次、无进展阈值、护栏规则、LLM、Web 端口）。

## 凭据与分发设计

详见 `SPEC.md` §7。技术选型详见 `SPEC.md` §8。

## 第三方依赖与许可证

| 依赖 | 用途 | 许可证 |
|---|---|---|
| JUnit 5 | 测试框架 | Eclipse Public License 2.0 |
| Mockito | 测试桩 | MIT |
| Jackson (databind/dataformat-yaml) | JSON/YAML 解析 | Apache License 2.0 |
| Javalin | Web 仪表盘 | Apache License 2.0 |

JDK 21+（Oracle JDK / GPL+CE）、Maven 3.9+（Apache License 2.0）。
