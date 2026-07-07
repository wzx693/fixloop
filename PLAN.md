# PLAN.md — FixLoop 实现计划

> 由 `writing-plans` 产出。每个 task 可由一个 subagent 在一次会话内完成，遵循 TDD（红→绿→重构）。
> 在本 PLAN 完成并通过冷启动验证（§4.5）前，禁止编写任何实现代码。
> 每完成一个 task 即标记完成并附 commit hash。

## 工作流总览与并行结构

```
WS-A 基础(顺序,阻塞全部)
  └─┬─ WS-B 反馈闭环(重点) ─┐
    ├─ WS-C 治理护栏      ─┤
    ├─ WS-D 基础设施      ─┤  → WS-F 主循环集成 → WS-G Web → WS-H 演示 → WS-I 交付
    └─ WS-E 工具分发      ─┘
```
- WS-B/C/D/E 互相独立，可各开一个 git worktree 并行。
- WS-F 依赖 B/C/D/E 全部完成；WS-G/H/I 依次依赖 F。

---

## WS-A 基础（顺序，阻塞全部）

### T01 项目骨架与依赖
- **目标**：Maven 项目骨架、包结构、依赖声明、`.gitignore`、能跑空测试。
- **文件**：`pom.xml`、`src/main/java/io/fixloop/`、`src/test/java/io/fixloop/`、`.gitignore`、`fixloop.yml.example`。
- **要点**：Java 21；依赖 JUnit5、Mockito、Javalin、Jackson、`.gitignore` 含 `.env`/`.fixloop/`/`target/`。
- **验证**：`mvn test` 成功跑 0 测试通过（绿色基线）；`mvn compile` 通过。
- **依赖**：无。

### T02 数据模型
- **目标**：SPEC §6 全部实体为 record/类。
- **文件**：`model/Action.java`、`ActionResult.java`、`TestResult.java`、`Failure.java`、`FailureType.java`、`FixAttempt.java`、`RunState.java`、`HitlRequest.java`、`MemoryEntry.java`、`EntryType.java`、`Config.java`。
- **TDD**：先写 `FailureType` 枚举值断言测试（红）→ 实现（绿）。
- **验证**：单测断言各实体构造与字段；`mvn test` 绿。
- **依赖**：T01。

### T03 LlmClient 抽象 + MockLlm
- **目标**：`LlmClient` 接口 + `MockLlm`（按脚本返回预设 JSON）。
- **文件**：`llm/LlmClient.java`、`llm/MockLlm.java`、`llm/LlmException.java`。
- **TDD**：先写 `MockLlmTest`——给定脚本 `[round1: {"tool":"run_tests"}, round2: {"tool":"edit_file",...}]`，连续调用返回对应 JSON（红）→ 实现（绿）。
- **验证**：单测断言脚本顺序返回与耗尽行为；不依赖网络。
- **依赖**：T02。

### T04 ActionParser（JSON 动作协议）
- **目标**：解析 `{"tool":..,"args":..}` → `Action`；非法输入抛 `MalformedActionException`。
- **文件**：`loop/ActionParser.java`、`loop/MalformedActionException.java`。
- **TDD**：先写参数化测试——合法 JSON/未知 tool/缺参/非 JSON 四类（红）→ 实现（绿）。
- **验证**：四类用例全过；多余字段忽略。
- **依赖**：T02。

---

## WS-B 反馈闭环（重点维度，可并行于 C/D/E）

### T05 TestRunner
- **目标**：定义 `TestRunner` **接口** + 实现；执行 `mvn test`，捕获退出码/stdout/stderr，定位 surefire XML 报告路径，产出 `TestResult`（含原始报告路径）；编译失败时合成 `Failure(testName="(compilation)", stackTrace=null, message=编译输出)`（冷启动修订）。
- **接口签名**：`TestResult run(Path projectDir, String command)`（接口位于 `feedback/TestRunner.java`，便于 T15 stub）。
- **文件**：`feedback/TestRunner.java`（接口）、`feedback/MavenTestRunner.java`（实现）。
- **TDD**：先写 `TestRunnerTest`——用 `ProcessBuilder` 桩/临时小项目跑一次，断言退出码与报告路径非空；编译失败用例断言合成 Failure（红）→ 实现（绿）。
- **验证**：对一个故意失败的小 fixture 项目跑出非零退出码且能找到 `target/surefire-reports/*.xml`；编译失败用例产出 `(compilation)` Failure。
- **依赖**：T02。

### T06 FailureParser（surefire XML → Failure 列表）
- **目标**：解析 surefire XML，产出 `List<Failure>`（含 testName/className/message/stackTrace）。
- **文件**：`feedback/FailureParser.java`、`test/resources/*.xml`（构造样本）。
- **TDD**：先写参数化测试——喂 3 份构造 XML（断言失败/异常/通过）解析正确（红）→ 实现（绿）。
- **验证**：样本 XML 全过；缺字段降级不崩。
- **依赖**：T02。

### T07 FailureClassifier（重点：启发式分类+源定位）
- **目标**：`classify(Failure) -> Classification`（冷启动修订）；五类启发式 + 优先级首匹配互斥 + 栈帧选取 + COMPILE_ERROR 走 message 提取（见 SPEC §11.2）。
- **文件**：`feedback/FailureClassifier.java`、`feedback/Classification.java`。
- **TDD**：先写参数化测试——每类至少 2 个构造 Failure 断言分类与定位；优先级用例（同时命中多类按优先级）；栈帧选取用例（跳过 java./junit 帧）；COMPILE_ERROR 用例（从 message 提取源定位）（红）→ 实现（绿）。
  - 优先级：`COMPILE_ERROR > MISSING_DEPENDENCY > TIMEOUT > ASSERTION_FAILURE > EXCEPTION`
  - `ASSERTION_FAILURE`："或"语义（AssertionFailedError 或 expected/actual 或 assertEquals）
- **验证**：五类 + 优先级 + 栈帧选取 + COMPILE_ERROR 路径全覆盖。
- **依赖**：T06。

### T08 FeedbackInjector（结构化回灌格式化）
- **目标**：把 `TestResult`+分类+上轮动作格式化为上下文固定段落（SPEC §11.2 模板）。
- **文件**：`feedback/FeedbackInjector.java`。
- **TDD**：先写测试——构造 `TestResult`+`FixAttempt`，断言输出文本含"通过 X/失败 Y"、失败行含 `[类型] 类#方法 @ 文件:行`、上轮动作与无进展提示（红）→ 实现（绿）。
- **验证**：输出文本确定性匹配。
- **依赖**：T07。

### T09 TerminationDecider（重点：签名级无进展检测）
- **目标**：三条件停机——全过/达 maxRounds/连续 N 轮"失败数不降 **且** 失败签名集合不变"。
- **文件**：`feedback/TerminationDecider.java`。
- **TDD**：先写测试——
  - 全过→停；
  - 未达 maxRounds 不停；
  - 失败数降→不停；
  - 失败数不变但签名变化→不停（多步修复中间态）；
  - 失败数不变且签名不变 N 轮→停（红）→ 实现（绿）。
- **验证**：五场景全过。
- **依赖**：T07。

---

## WS-C 治理护栏（可并行于 B/D/E）

### T10 Guardrail（路径白名单）
- **目标**：`guardrail(Action) → ALLOW | INTERCEPT`。只允许写 `src/main/**`；`src/test/**`、`pom.xml`、项目外路径拦截；路径规范化防 `../`/符号链接绕过。
- **文件**：`guard/Guardrail.java`、`guard/Decision.java`。
- **TDD**：先写参数化测试——`src/main/Foo.java` ALLOW；`src/test/Foo.java`/`pom.xml`/`../etc/passwd`/`src/main/../../x` INTERCEPT（红）→ 实现（绿）。
- **验证**：路径穿越用例全拦。
- **依赖**：T02。

### T11 HitlStateMachine
- **目标**：`RUNNING→PAUSED_PENDING_APPROVAL→(approve)RUNNING/(deny)RUNNING(回灌"被拒")`；`→TERMINATED`。
- **文件**：`guard/HitlStateMachine.java`。
- **TDD**：先写测试——拦截后 state=PAUSED 且动作未执行；approve→执行；deny→回灌消息含"被拒"（红）→ 实现（绿）。
- **验证**：状态流转与副作用断言。
- **依赖**：T10。

---

## WS-D 基础设施（可并行于 B/C/E）

### T12 MemoryStore（自实现存储/检索）
- **目标**：持久化到 `.fixloop/memory.json`；按失败签名取回 `FIX_HISTORY`；存 `TEST_COMMAND`。
- **文件**：`memory/MemoryStore.java`。
- **TDD**：先写测试——临时目录写入 `FIX_HISTORY` 再读回一致；按签名检索；不重复同动作（红）→ 实现（绿）。
- **验证**：临时目录往返一致；不依赖框架 memory。
- **依赖**：T02。

### T13 ConfigLoader
- **目标**：读 `fixloop.yml` → `Config`；缺省值兜底。
- **文件**：`config/ConfigLoader.java`、`fixloop.yml.example`。
- **TDD**：先写测试——完整配置/缺字段/空文件三场景（红）→ 实现（绿）。
- **验证**：三场景断言默认值与解析。
- **依赖**：T02。

### T14 CredentialStore（加密文件 + .env 双轨）
- **目标**：JCA AES-GCM 加密文件（主密码 PBKDF2 派生）；首次隐藏输入录入；`status` 不回显；`update`/`clear`；回退 `.env`。
- **文件**：`cred/CredentialStore.java`、`cred/CredentialCli.java`。
- **TDD**：先写测试——加密/解密往返一致；`status` 输出不含明文 key（红）→ 实现（绿）。
- **验证**：往返一致；日志/异常脱敏。
- **依赖**：T02。

---

## WS-E 工具分发（可并行于 B/C/D）

### T15 ToolDispatcher + 5 工具
- **目标**：路由 `Action.toolName` 到工具；`read_file`/`edit_file`/`run_tests`/`list_files`/`grep`；文件工具限定 `projectDir`；按 SPEC §3.4 的 output 契约与路径规范化算法实现。
- **构造签名（冷启动修订）**：`ToolDispatcher(Path projectDir, TestRunner testRunner)`；`RunTestsTool` 委托 `TestRunner` 接口。
- **文件**：`tools/ToolDispatcher.java`、`tools/ReadFileTool.java`、`EditFileTool.java`、`RunTestsTool.java`、`ListFilesTool.java`、`GrepTool.java`。
- **TDD**：先写测试——
  - `read_file` 读到内容/不存在报错；
  - `edit_file` old_string 不唯一/不存在报错；成功 output="replaced 1 occurrence"；
  - `list_files`/`grep` 限定项目内；grep 输出 `file:line:content`；
  - 路径越界（`/etc/passwd`、`../`）拒绝；
  - `RunTestsTool` 用 **stub 的 `TestRunner` 接口**返回 canned `TestResult`（不依赖 T05 实现）（红）→ 实现（绿）。
- **验证**：五工具各自用例；output 契约文本断言；路径规范化用例。
- **依赖**：T02、`TestRunner` 接口（来自 T05）；测试 stub 接口，不依赖 T05 实现。

---

## WS-F 主循环集成（依赖 B/C/D/E 全部完成）

### T16 AgentLoop（主循环）
- **目标**：串联全部模块：组织上下文→LlmClient→ActionParser→Guardrail→ToolDispatcher→反馈回灌→TerminationDecider→下一轮；非法 JSON 回灌重试上限 K。
- **文件**：`loop/AgentLoop.java`、`loop/ContextBuilder.java`。
- **TDD**：先写 `AgentLoopTest`（用 `MockLlm`）——
  - 多轮 run 确定性走完到 TERMINATED；
  - 非法 JSON 触发回灌且 K 次后停机（红）→ 实现（绿）。
- **验证**：mock-LLM 端到端单测绿；不依赖网络。
- **依赖**：T03、T04、T08、T09、T11、T12、T13、T15。

---

## WS-G Web 仪表盘（依赖 F）

### T17 WebDashboard + HITL 端点
- **目标**：Javalin 服务；`GET /`、`POST /api/run`、`GET /api/run/{id}`、`POST /approve`、`/deny`、可选 WS。
- **文件**：`web/WebServer.java`、`web/RunRegistry.java`、`src/main/resources/static/index.html`。
- **TDD**：先写测试——`POST /api/run` 启动后 `GET` 状态含 round；护栏触发后状态=PAUSED；`/approve` 后状态=RUNNING（红）→ 实现（绿）。
- **验证**：端到端用 mock LLM 跑通启动→观察→审批。
- **依赖**：T16。

---

## WS-H 机制演示（依赖 F，§A.6）

### T18 三个机制演示
- **目标**：mock LLM 下确定性复现——①护栏拦截 `edit_file(src/test/..)`；②反馈闭环改动作（第1轮不修复→回灌→第2轮修复）；③`FailureClassifier` 参数化分类 + `TerminationDecider` 无进展停机。
- **文件**：`demo/MechanismDemos.java`、`demo/MechanismDemosTest.java`。
- **TDD**：演示本身即测试，先写断言（红）→ 串联既有模块（绿）。
- **验证**：`mvn -Dtest=MechanismDemosTest test` 一键复现三行为。
- **依赖**：T16。

---

## WS-I 交付（依赖 F/G）

### T19 Dockerfile + .gitlab-ci.yml
- **目标**：`Dockerfile`（JDK21+Maven，`docker build`+`docker run` 可启动）；`.gitlab-ci.yml` 含 `unit-test` job（`mvn test`）与 `build-image` job。
- **文件**：`Dockerfile`、`.gitlab-ci.yml`。
- **验证**：本地 `docker build .` 成功；CI 配置语法校验。
- **依赖**：T16。

### T20 README
- **目标**：项目简介/安装/运行/分发命令/目录结构/安全边界；key 两种配置方式与风险；已知限制。
- **文件**：`README.md`。
- **验证**：含 SPEC §7.2 要求的所有章节。
- **依赖**：T19。

### T21 OpenAiCompatibleClient（真实适配器）
- **目标**：实现 `LlmClient`，调 OpenAI 兼容单次补全；key 从 `CredentialStore` 注入；日志脱敏。
- **文件**：`llm/OpenAiCompatibleClient.java`。
- **TDD**：用 MockWebServer 桩 HTTP 端点写单测（不联真实 API）。
- **验证**：桩端点往返正确；异常路径覆盖。
- **依赖**：T03、T14。可并行于 G/H/I。

---

## 依赖图速查

| Task | 依赖 | 可并行组 |
|---|---|---|
| T01 | — | A |
| T02 | T01 | A |
| T03/T04 | T02 | A |
| T05–T09 | T02(+T05 for T06) | B |
| T10/T11 | T02 | C |
| T12/T13/T14 | T02 | D |
| T15 | T02,TestRunner 接口(T05) | E |
| T16 | T03,04,08,09,11,12,13,15 | F |
| T17 | T16 | G |
| T18 | T16 | H |
| T19/T20 | T16 | I |
| T21 | T03,T14 | 任意 |

## 签字确认
- [x] 用户已审阅 PLAN，签字确认。
- [x] 冷启动验证（§4.5）已完成，缺陷修订见 `SPEC_PROCESS.md`。
- [x] TDD 实现已完成。

## 完成状态与 commit hash（§4.7 持续更新）

| Task | 状态 | commit | 测试数 |
|---|---|---|---|
| T01 骨架 | ✅ | fb7e289 | 0（基线） |
| T02 数据模型 | ✅ | ed0bcfd | 11 |
| T03 LlmClient+MockLlm | ✅ | b3dceea | 4 |
| T04 ActionParser | ✅ | fc086a3 | 13 |
| T05 MavenTestRunner | ✅ | a268852 | 4 |
| T06 FailureParser | ✅ | abf141b | 5 |
| T07 FailureClassifier | ✅ | 30bb940 | 13 |
| T08 FeedbackInjector | ✅ | bc4a566 | 6 |
| T09 TerminationDecider | ✅ | fc14771 | 7 |
| T10 Guardrail | ✅ | b675d9f | 10 |
| T11 HitlStateMachine | ✅ | ec4f03e | 8 |
| T12 MemoryStore | ✅ | 941d497 | 6 |
| T13 ConfigLoader | ✅ | 1d2888e | 4 |
| T14 CredentialStore | ✅ | 52e00a6 | 8 |
| T15 ToolDispatcher | ✅ | 4a1bb2f | 10 |
| T16 AgentLoop | ✅ | 271f8fe | 4 |
| T17 WebServer | ✅ | 171a691 | 3 |
| T18 机制演示 | ✅ | ce74bc2 | 3 |
| T19 Docker+CI+Main | ✅ | a9ca61c | — |
| T20 README | ✅ | 171a691 | — |
| T21 OpenAiCompatibleClient | ✅ | 2877bce | 4 |

累计 123 测试全绿。冷启动修订致 T05/T06 顺序对调（T05 委托 T06）。
