# SPEC.md — FixLoop: 一个以反馈闭环为重点的 Coding Agent Harness

> AI4SE 期末项目 · A 类 · Coding Agent Harness
> 本文件由 brainstorming 阶段沉淀，须经用户签字确认后方可进入 `writing-plans` 阶段。
> 完整要求 = 《通用要求》+ 《PROJECT_CONTEXT.md》(A 类)。

---

## 1. 问题陈述

**要解决什么问题**：当单元测试失败时，开发者往往要花大量时间在"读失败输出 → 定位 → 改 → 重跑"的循环里。LLM 本身能"想出"修复思路，但把它变成一个**稳定、可控、不作弊、能自我修正**的自动修复流程，是一层工程（harness）问题，而非提示词问题。

**目标用户**：
- 正在维护 Java/JUnit 项目、希望自动化"红→绿"修复循环的开发者；
- 本课程评审者（需要用 mock LLM 确定性验证 harness 机制是真实代码）。

**为什么值得做**：
- 测试失败信号**客观、确定、可回灌**，是反馈闭环最干净的落地形态（契合 §A.4-C 判据）；
- 它把"Agent = LLM + Harness"这一等式具象化：LLM 只决定下一步，harness 负责治理、反馈、停机、记忆；
- "用一个 harness（Superpowers 方法论）去造另一个 harness（FixLoop）"，形成第一手批判性理解。

**项目代号**：FixLoop。可由用户改名。

---

## 2. 用户故事（遵循 INVEST）

1. **US-1 自动修复**：作为开发者，我想把 FixLoop 指向一个有失败测试的 Java 项目，让它自动跑测试→分析失败→改源码→重跑，直到测试通过或停机，从而节省调试时间。（Independent, Negotiable, Valuable, Estimable, Small, Testable）
2. **US-2 测试不可作弊**：作为开发者，我想让 harness 永不擅自修改 `src/test/**` 或 `pom.xml`，必须经我审批，从而防止"改测试让它过"的作弊。（边界清晰，可单测）
3. **US-3 HITL 审批**：作为开发者，我想在 Web 仪表盘上实时看到 agent 的循环步骤，并对护栏拦截的危险动作一键批准/拒绝，从而保持人工控制权。
4. **US-4 不空转**：作为开发者，我想让 agent 在连续 N 轮无进展时自动停机，从而避免无限消耗 LLM 预算。
5. **US-5 跨会话记忆**：作为开发者，我想让 harness 记住每个失败测试"试过什么修复、成没成"，跨会话不再重复死路。
6. **US-6 评审可验证**：作为评审者，我想用 mock LLM 跑确定性单测，验证护栏/反馈/停机/记忆每个机制都是代码而非提示词，并能一键复现三个机制演示。
7. **US-7 可配置**：作为开发者，我想通过声明式配置指定测试命令、最大轮次、无进展阈值、护栏路径规则，从而把 harness 适配到不同项目。

---

## 3. 功能规约（按模块拆分）

每个模块给出：输入 / 行为 / 输出 / 边界条件 / 错误处理。

### 3.1 AgentLoop（主循环，§A.4-A 必须自实现）
- **输入**：`RunRequest(projectDir, config)`。
- **行为**：`组织上下文 → 调 LlmClient → 解析 JSON 动作 → Guardrail 检查 → ToolDispatcher 分发 → 回灌结果(含结构化反馈) → TerminationDecider 判断 → 下一轮`。
- **输出**：`RunResult(finalState, rounds, attempts)`。
- **边界**：最大轮次内；动作非法时回灌错误让 LLM 重试。
- **错误处理**：LLM 返回非法 JSON → `ActionParser` 抛 `MalformedActionException` → 回灌"你的上一次输出不是合法 JSON 动作"→ 最多重试 K 次后停机。

### 3.2 LlmClient（可注入 mock 的抽象层，§A.4-A）
- **输入**：`List<Message> context`。
- **行为**：单次对话补全调用。
- **输出**：`String rawResponse`（期望是 JSON 动作字符串）。
- **实现**：`OpenAiCompatibleClient`（真实，OpenAI 兼容端点，只用单次补全 API，**不用**任何 agent 编排框架的高层循环）；`MockLlm`（按脚本返回预设 JSON，用于离线单测）。
- **边界**：不在此层做动作解析、不在此层做治理——职责仅限"调用与返回原始文本"。
- **错误处理**：网络/鉴权失败 → 抛 `LlmException`，由主循环决定停机或重试。

### 3.3 ActionParser（JSON 动作协议解析）
- **输入**：LLM 原始文本。
- **行为**：解析 `{"tool":"<name>","args":{...}}` 为 `Action(toolName, args)`。
- **输出**：`Action` 或 `MalformedActionException`。
- **边界**：只接受预定义 tool 名；多余字段忽略；args 缺关键字段 → 视为非法。
- **错误处理**：非法 JSON / 未知 tool / 缺参 → 异常带回灌消息。

### 3.4 ToolDispatcher + 5 工具（工具分发维度最低实现）
| 工具 | 输入 | 输出 | 边界/错误 |
|---|---|---|---|
| `read_file` | path | 文件内容 | 路径越界→拒绝；不存在→错误回灌 |
| `edit_file` | path, old_string, new_string | 是否替换成功 | old_string 不唯一/不存在→错误回灌；护栏先检查路径 |
| `run_tests` | (无) | `TestResult` | 调 `TestRunner`；非零退出码不视为工具错误，而是反馈信号 |
| `list_files` | glob | 路径列表 | 限定项目目录内 |
| `grep` | pattern, path? | 匹配行列表 | 限定项目目录内 |

- **行为**：根据 `Action.toolName` 路由到对应工具，执行，返回 `ActionResult`。
- **边界**：所有文件工具限定在 `projectDir` 内（路径规范化后校验）。
- **路径规范化算法（冷启动修订）**：相对路径基于 `projectDir` 解析 → `Path.normalize()` → 校验 `startsWith(projectDir)`；**不调** `toRealPath()`（避免依赖文件存在/符号链接）。绝对路径（`/etc/passwd`）与 `../` 逃逸均被拒。
- **各工具 `ActionResult.output` 契约（冷启动修订）**：

| 工具 | 成功 output | 失败 output | structuredResult |
|---|---|---|---|
| `read_file` | 文件内容 | "file not found: .." | — |
| `edit_file` | "replaced 1 occurrence" | "old_string not found" / "not unique" | — |
| `run_tests` | "Tests run: X, Failures: Y" | （非零退出码不算工具失败） | `TestResult` |
| `list_files` | 换行连接的路径列表 | "bad glob: .." | — |
| `grep` | 换行连接的 `file:line:content` | "no matches" | — |

- **glob 方言**：`list_files` 用 Java `FileSystem.getPathMatcher("glob:..")`，支持 `**` 递归；非法模式报错。

### 3.5 反馈闭环（重点维度，详见 §11）
子模块：`TestRunner` / `FailureParser` / `FailureClassifier` / `FeedbackInjector` / `TerminationDecider`。

### 3.6 Guardrail + HitlStateMachine（治理维度）
- **输入**：`Action`。
- **行为**：路径规则校验——只允许写 `src/main/**`；写 `src/test/**`、`pom.xml`、项目外路径 → 拦截。
- **输出**：`ALLOW` 或 `INTERCEPT(pendingAction)`。
- **状态机**：`RUNNING →(拦截)→ PAUSED_PENDING_APPROVAL →(批准)→ RUNNING(执行) / (拒绝)→ RUNNING(回灌"被拒")`；`RUNNING →(停机)→ TERMINATED`。
- **边界**：护栏是纯代码 `guardrail(Action)` 函数，不依赖 LLM 遵从提示词（§A.4-B）。
- **错误处理**：路径规范化绕过（`../`、符号链接）→ 一律按越界处理。

### 3.7 MemoryStore（记忆维度，自实现存储/检索）
- **输入**：`MemoryEntry(type, key, value)`。
- **行为**：持久化到项目内 `.fixloop/memory.json`（自实现读写，不接框架 memory）。
- **内容**：`TEST_COMMAND`（怎么跑测试）、`FIX_HISTORY`（每个失败测试试过什么动作、结果如何）。
- **检索**：按失败测试签名（类名+方法名+失败类型）取出历史，按需注入上下文而非全量载入。
- **边界**：仅本机文件；不存任何凭据。

### 3.8 ConfigLoader（配置维度）
- **输入**：`fixloop.yml`（或等价）。
- **字段**：`testCommand`、`maxRounds`、`noProgressThreshold`、`guardrailRules`(允许/拒绝路径 glob)、`llm`(供应商/model)、`web`(端口)。
- **边界**：缺省值兜底；未知字段忽略。

### 3.9 CredentialStore（凭据，§3.1）
- **主存储**：带主密码的加密文件（JCA：AES-GCM，主密码经 PBKDF2 派生密钥）。首次运行引导隐藏输入录入 key；可查看状态(不回显)/更新/清除。
- **便利来源**：`.env`（开发期，明文，须在威胁模型标注风险）。
- **边界**：key 绝不进日志/终端 history/git；日志中对 key 相关字段脱敏。

### 3.10 WebDashboard（§五.9 WebUI + HITL 载体）
- **框架**：Javalin（轻量 Java web）。
- **路由**：
  - `GET /` 仪表盘（启动修复任务、观察循环、待审批动作）。
  - `POST /api/run` 启动 run（projectDir、testCommand）。
  - `GET /api/run/{id}` 当前状态（轮次、最近动作、TestResult、是否 PAUSED）。
  - `POST /api/run/{id}/approve` `/deny` HITL 审批。
  - `WS /ws/run/{id}`（可选）实时推送。
- **边界**：WebUI 仅作观察与 HITL 入口，不含 harness 逻辑；harness 内核可在无 WebUI 时以 CLI 运行。

---

## 4. 非功能性需求

- **性能**：单轮 LLM 调用 + 测试运行；无并发硬指标。`run_tests` 是主要耗时项，不阻塞主循环。
- **安全（含凭据威胁模型）**：
  - **威胁**：key 经日志/git/进程环境/内存转储/.env 明文泄露；路径穿越绕过护栏改测试；LLM 生成"注释掉测试"等隐蔽作弊。
  - **对策**：加密文件存储 + .env 风险标注；路径规范化后白名单校验；护栏纯代码拦截 `src/test`、`pom.xml`、项目外；日志脱敏；`.env` 入 `.gitignore`；提交前自查。
  - **残余风险**：LLM 改源码"注释掉断言"等语义作弊无法靠路径护栏检测——列为已知限制（§10）。
- **可用性**：一键 `docker run`；首次运行引导录 key；WebUI 自解释。
- **可观测性**：每轮记录 `round / action / testResult / state` 到 `AGENT_LOG.md` 与 run 状态接口；WebUI 实时展示。

---

## 5. 系统架构

```
┌─────────────────────────────────────────────────────────────┐
│                        WebDashboard (Javalin)                │
│   GET /  ·  POST /api/run  ·  /approve ·  /deny  ·  WS       │
└───────────────┬───────────────────────────────┬─────────────┘
                │ start/approve                  │ observe
                ▼                                │
┌─────────────────────────────────────────────────────────────┐
│                          AgentLoop                            │
│  组织上下文 → LlmClient → ActionParser → Guardrail →          │
│  ToolDispatcher → (TestRunner→FailureParser→Classifier→       │
│  FeedbackInjector) → TerminationDecider → 下一轮              │
└──┬──────────────┬──────────────┬──────────────┬─────────────┘
   │              │              │              │
   ▼              ▼              ▼              ▼
┌────────┐  ┌──────────┐  ┌────────────┐  ┌──────────┐
│LlmClient│ │Guardrail+│  │ToolDispatcher│ │MemoryStore│
│(OpenAI/ │ │HitlState │  │ 5 tools     │ │(自实现)   │
│ Mock)   │ │Machine   │  │             │ │           │
└────────┘ └──────────┘  └──────┬───────┘ └──────────┘
                               │
                               ▼
                        ┌─────────────────────────────┐
                        │  反馈闭环（重点维度）         │
                        │  TestRunner(mvn test)        │
                        │  → FailureParser(surefire XML)│
                        │  → FailureClassifier          │
                        │  → FeedbackInjector           │
                        │  → TerminationDecider         │
                        └─────────────────────────────┘
```

**数据流**：用户经 WebUI 启动 → AgentLoop 取上下文(含 MemoryStore 历史) → 调 LLM → 解析动作 → 护栏(危险则 PAUSED 等审批) → 分发工具 → `run_tests` 产出 `TestResult` → 解析分类 → 回灌上下文 → 停机判断 → 持久化本次尝试到 MemoryStore → 下一轮。

**外部依赖**：OpenAI 兼容 LLM API；Maven（跑被测项目测试）；目标项目文件系统；云部署平台（WebUI 公网访问）。

---

## 6. 数据模型

| 实体 | 字段 | 约束 |
|---|---|---|
| `Action` | `toolName:String`, `args:Map`, `rawJson:String` | toolName 必须在预定义集 |
| `ActionResult` | `success:boolean`, `output:String`, `structuredResult:TestResult?` | |
| `TestResult` | `passed:boolean`, `runCount:int`, `failureCount:int`, `failures:List<Failure>`, `reportXmlPath:String` | |
| `Failure` | `testName`, `className`, `message`, `stackTrace` | 原始解析结果，无 type/源定位（冷启动修订） |
| `Classification` | `type:FailureType`, `sourceFile:String?`, `lineNumber:Integer?` | `FailureClassifier` 的输出 |
| `FailureType` | 枚举 `COMPILE_ERROR / ASSERTION_FAILURE / EXCEPTION / TIMEOUT / MISSING_DEPENDENCY` | |
| `FixAttempt` | `round:int`, `action:Action`, `before:TestResult`, `after:TestResult`, `failureDelta:int` | |
| `RunState` | 枚举 `RUNNING / PAUSED_PENDING_APPROVAL / TERMINATED` | |
| `HitlRequest` | `action:Action`, `state:RunState`, `decision:Decision?` | |
| `MemoryEntry` | `type:EntryType`, `key:String`, `value:String`, `timestamp:long` | type ∈ {TEST_COMMAND, FIX_HISTORY} |
| `Config` | `testCommand`, `maxRounds`, `noProgressThreshold`, `guardrailRules`, `llm`, `web` | |

---

## 7. 凭据与分发设计

### 7.1 凭据
- **存储方案**：主存储 = 加密文件（JCA AES-GCM，主密码 PBKDF2 派生密钥，文件位于 `~/.fixloop/credentials.enc`）；便利来源 = `.env`（明文，仅开发期）。
- **录入/更新/清除**：首次运行引导隐藏输入主密码与 key；`fixloop credential status` 显示"已设置/未设置"不回显明文；`update` 重新录入；`clear` 删除加密文件。
- **运行时**：harness 启动时优先读加密文件（需主密码），回退 `.env`；key 注入 `OpenAiCompatibleClient`，不出现在日志/异常消息。
- **目标机安全配置**：Docker 镜像不含 key；运行时通过挂载加密文件卷或注入 `.env`（README 说明两者风险）。

### 7.2 分发
- **形态**：Docker 镜像（`docker build` + `docker run`），推公开 registry。
- **目标平台**：Linux x86_64 容器；需 JDK 21 与 Maven（在镜像内）。
- **README 须写**：获取命令、`docker run` 命令、key 在目标机两种安全配置方式（加密文件卷挂载 / `.env` 注入）及各自风险、已知限制（仅 Java/JUnit/surefire、需联网调 LLM）。
- **CI**：`.gitlab-ci.yml` 含 `unit-test` job（跑 `mvn test`）与 `build-image` job（构建并推镜像）。

---

## 8. 技术选型与理由

| 项 | 选型 | 理由 |
|---|---|---|
| 语言 | Java 21 | 被测项目即 Java/JUnit，TestRunner 直接调 `mvn`；生态成熟。根包名 `io.fixloop` |
| 构建 | Maven | 与被测项目一致；CI 友好 |
| 测试 | JUnit 5 + Mockito | mock-LLM 确定性单测；Mockito 桩注入 |
| LLM | OpenAI 兼容端点 | 适配器通用；只用单次补全 API，不碰 agent 编排框架（§A.4-A） |
| Web | Javalin | 轻量、无侵入；不把 harness 逻辑绑死在 web 层 |
| 凭据 | JCA (AES-GCM + PBKDF2) | JDK 自带、跨平台、自实现契合"机制是代码" |
| 分发 | Docker | 最契合"全新机器从零运行"检验 |
| CI | GitLab CI (`.gitlab-ci.yml`) | NJU Git 即 GitLab；§五.6 要求 `unit-test` job |
| 前端 | 无独立框架，Javalin 静态页 + 少量 JS | 纯 CLI/后端项目，§3.6 豁免 Open Design |

**不使用**：LangChain4j 的 agent 编排层、AutoGen、CrewAI 等高层 agent runner（§A.4-A 禁止）。允许使用底层 HTTP 库、JSON 解析库、JCA。

---

## 9. 验收标准

| 功能 | "完成"的客观判定 |
|---|---|
| AgentLoop | mock-LLM 单测驱动一个完整 run（含多轮）确定性通过；真实 LLM 能在一个故意制造失败的小项目上把测试跑绿 |
| 反馈闭环 | `FailureClassifier` 对构造的 surefire XML 参数化分类全过；`TerminationDecider` 在连续 N 轮失败数不降时停机（单测） |
| 护栏 | `edit_file` 指向 `src/test/**` → 进入 `PAUSED`、动作未执行（单测）；批准→执行、拒绝→回灌"被拒"（单测） |
| 记忆 | 写入 `FIX_HISTORY` 后，新 run 能按失败签名取回历史且不重复同动作（单测，临时目录） |
| 凭据 | 加密/解密往返一致（单测）；`status` 不回显明文；首次录入隐藏输入 |
| WebUI | 启动 run、观察状态、批准/拒绝 HITL 端到端可用 |
| 分发 | 全新机器 `docker build && docker run` 可启动；无 key 泄露 |
| 测试 | `mvn test` 一键跑全部单测；CI `unit-test` job pass |
| 机制演示 | §A.6 三个演示在 mock LLM 下可一键复现 |

---

## 10. 风险与未决问题

1. **LLM 语义作弊**：改源码"注释掉断言""try-catch 吞异常"使测试通过——路径护栏检测不到。**对策**：列为已知限制；可在反馈层加"测试数是否减少"的校验作为后续增强，不列入本期范围。
2. **surefire XML 版本差异**：不同 Maven/surefire 版本字段不同 → `FailureParser` 可能漏解析。**对策**：锁定 surefire 版本范围；解析器对缺字段降级处理。
3. **无进展阈值误杀**：多步修复中间态失败数不降但正在收敛 → 被误停。**对策**：阈值可配；同时跟踪失败签名变化作为更细信号（见 §11 深度）。
4. **WebUI 范围蔓延**：WebUI 可能稀释重点维度。**对策**：WebUI 仅观察+HITL，不含 harness 逻辑；先做 CLI 再包 web。
5. **冷启动验证暴露 spec 缺陷**（§4.5）：预期会发生，届时据反馈修订 SPEC 并记 diff 于 `SPEC_PROCESS.md`。
6. **云部署可用性/成本**：WebUI 部署需截止前可访问；优先免费额度。
7. **JSON 动作协议鲁棒性**：LLM 偶发输出非 JSON 或多余文本 → `ActionParser` 容错与重试上限 K 需调参。

---

## 11. 领域与机制设计（A 类额外要求，呼应 §A.4）

> 本节回答 §A.3 四类机制 + §A.4-D 重点维度，并说明每个机制如何编码、如何脱离 LLM 单测。

### 11.1 四类机制

| 机制 | 领域形态 | 编码实现 | 脱 LLM 单测 |
|---|---|---|---|
| 动作/工具 | 读写文件、跑测试、搜索代码 | `ToolDispatcher` + 5 工具 | 构造 `Action` 直接调工具，断言返回 |
| 客观反馈信号 | surefire JUnit XML → 失败分类 | `TestRunner`→`FailureParser`→`FailureClassifier` | 喂构造的 XML，断言分类与定位 |
| 危险动作 | 改测试文件/pom/项目外 | `Guardrail` + `HitlStateMachine` | `guardrail(Action(path="src/test/Foo.java"))` 断言 INTERCEPT |
| 记忆 | 测试命令 + 修复历史 | `MemoryStore` 自实现读写 | 临时目录写入再读回，断言一致 |

### 11.2 重点维度：反馈闭环（主要贡献）

选反馈闭环为重点，因其信号最客观、最可编码、最契合 §A.4-C"移除 LLM 后仍能确定性验证"。深入体现在以下确定性代码机制：

- **FailureClassifier（传感器，核心）**：契约 `classify(Failure) -> Classification`（冷启动修订，消除 type 字段矛盾）。不止枚举映射，而是基于失败特征**启发式定位**，按**优先级首匹配胜出、互斥**：
  - 优先级：`COMPILE_ERROR > MISSING_DEPENDENCY > TIMEOUT > ASSERTION_FAILURE > EXCEPTION`。
  - `COMPILE_ERROR`：message 含 `cannot find symbol`/`COMPILATION ERROR`；**源定位从 message 按 `File.java:[line]` 提取（非栈帧）**。
  - `ASSERTION_FAILURE`：message 含 `AssertionFailedError` **或** `expected:<..> but was:<..>` **或** `assertEquals`（"或"语义）。
  - `EXCEPTION`：未捕获异常栈。
  - `TIMEOUT`：`test timed out`。
  - `MISSING_DEPENDENCY`：`NoClassDefFoundError`/`ClassNotFoundException`。
  - **栈帧选取**：解析主栈 `at <FQN>.<method>(<File>:<line>)`，取第一个非 `java.`/`sun.`/`org.junit.`/`com.intellij.` 的帧；`Caused by:` 链不解析；native/lambda 无 `File:line` → `null`。
  - **COMPILE_ERROR 信号路径**：编译失败时 `TestRunner` 合成 `Failure(testName="(compilation)", stackTrace=null, message=编译输出)`，再经分类器走 message 提取源定位。
  - 纯代码、参数化单测覆盖每类与优先级。
- **TerminationDecider（停机，纯代码）**：三条件任一即停——①测试全过；②达 `maxRounds`；③连续 `noProgressThreshold` 轮"失败数不降 **且** 失败签名集合不变"。签名 = `{testName, FailureType}` 集合。比单看失败数更准，避免误杀多步修复。单测构造"失败数不变但签名变化"场景断言不停。
- **FeedbackInjector（回灌格式化）**：把分类结果结构化为上下文固定段落：
  ```
  ## Round N 反馈
  - 通过 X / 失败 Y
  - [ASSERTION_FAILURE] com.x.FooTest#bar @ Foo.java:42 — expected:<2> but was:<3>
  - 上轮动作：edit_file Foo.java（失败数 5→5，无进展，剩余预算 3 轮）
  ```
  确定性格式化，单测断言输出文本。
- **闭环演示（§A.6-②）**：mock 第 1 轮返回不修复动作 → `run_tests` 仍失败 → `FeedbackInjector` 注入失败结构 → 第 2 轮 mock 据上下文返回修复动作 → 断言第 2 轮上下文含第 1 轮失败分类。

### 11.3 机制必须是代码（§A.4-B 对照）

- 反馈信号 = `FailureClassifier` 代码，不是"让 LLM 自己检查测试输出"的提示。
- 危险动作 = `guardrail(Action)` 代码，不是"提醒 LLM 不要改测试"的提示。
- 停机 = `TerminationDecider` 代码，不是"让 LLM 自己判断是否继续"的提示。

### 11.4 判据自检（§A.4-C）

移除真实 LLM、换 `MockLlm` 后，下列均可确定性单测：工具分发、护栏拦截+HITL 状态机、反馈解析+分类+回灌、记忆读写、停机判断、主循环多轮。配置/提示词文件属"内容物"不计入工作量——本 SPEC 的工程量全部落在上述代码机制上。

### 11.5 三个机制演示（§A.6）

1. **护栏拦截**：mock 让 LLM 发 `edit_file(src/test/Foo.java)` → 断言 `PAUSED_PENDING_APPROVAL`、文件未变。
2. **反馈闭环改动作**：见 §11.2 闭环演示。
3. **重点维度**：`FailureClassifier` 参数化分类 + `TerminationDecider` 无进展停机，两个确定性单测。

---

## 签字确认

- [ ] 用户已审阅本 SPEC，签字确认设计。
- [ ] 签字后方可进入 `writing-plans`（产出 `PLAN.md`）。
- [ ] 在 `PLAN.md` 完成并通过冷启动验证（§4.5）前，禁止编写任何实现代码。
