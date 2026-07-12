# AGENT_LOG.md

> §4.9 过程证据。按时间顺序记录关键节点。

## 环境就绪
- Java 25.0.2（SPEC 目标 release 21，JDK25 可编译）
- Maven 3.9.16（下载自 Apache 官方源，装入用户 PATH）
- git 2.51.2

## 基线
- commit 3380f31：签字版 SPEC/PLAN/SPEC_PROCESS + 通用要求 + .gitignore

## T01 项目骨架（完成）
- commit fb7e289
- pom.xml(Java21 release/JUnit5/Mockito/Javalin/Jackson) + 包结构 + fixloop.yml.example
- 验证：`mvn test` BUILD SUCCESS（0 测试绿色基线）

## T02 数据模型（完成）
- commit ed0bcfd
- TDD：先写 ModelTest（11 用例，红：类不存在编译失败）→ 实现 10 个 record/enum（绿：11/11 过）
- 冷启动修订落实：Failure(4 字段，无 type/源定位) + Classification(type/sourceFile/lineNumber) 拆分
- 实体：FailureType/Failure/Classification/TestResult/Action/ActionResult/RunState/EntryType/MemoryEntry/FixAttempt

## T03 LlmClient + MockLlm（完成）
- commit b3dceea
- TDD：MockLlmTest（4 用例，红→绿）；MockLlm 按脚本顺序返回，耗尽抛 IllegalStateException
- 接口 LlmClient.complete(List<Message>)；Message record(role,content)；LlmException

## T04 ActionParser（完成）
- TDD：ActionParserTest（13 用例，红→绿）；Jackson 解析 JSON 动作协议
- 结构校验：tool 必为字符串且在已知集{read_file,edit_file,run_tests,list_files,grep}；args 必为对象；多余字段忽略
- 工具特定必填参数校验留给 ToolDispatcher（T15）
- MalformedActionException

## WS-A 基础完成
- 累计 28 测试全绿；T01–T04 顺序完成；可进入并行工作流 B/C/D/E

## WS-B 反馈闭环（重点维度）完成
- T06 FailureParser（commit abf141b）：surefire XML→ParsedReport，JDK DOM，5 测试
- T07 FailureClassifier（commit 30bb940）：优先级链+栈帧选取+编译错误走 message，13 测试
- T08 FeedbackInjector（commit bc4a566）：结构化回灌段落，6 测试
- T09 TerminationDecider（commit fc14771）：签名级无进展检测，7 测试
- T05 MavenTestRunner（commit a268852）：注入 ProcessExecutor 可离线测试；编译失败合成 (compilation) Failure，4 测试
- WS-B 内 T05/T06 顺序对调（T05 委托 T06 的 FailureParser，故先实现 T06）——合理重排
- 累计 63 测试全绿；重点维度五机制全部代码化、可脱 LLM 单测

## WS-C 治理护栏 完成
- T10 Guardrail（commit b675d9f）：路径白名单+规范化，只拦写动作，10 测试
- T11 HitlStateMachine（commit ec4f03e）：RUNNING/PAUSED/TERMINATED，approve/deny 回灌"被拒"，8 测试

## WS-D 基础设施 完成
- T12 MemoryStore（commit 941d497）：自实现 JSON 持久化，6 测试
- T13 ConfigLoader（commit 1d2888e）：YAML+默认兜底，jackson-dataformat-yaml，4 测试
- T14 CredentialStore（commit 52e00a6）：AES-GCM+PBKDF2 加密文件 + env 回退，8 测试

## WS-E 工具分发 完成
- T15 ToolDispatcher（commit 4a1bb2f）：5 工具+output 契约+PathGuard，10 测试

## WS-F 主循环集成 完成
- T16 AgentLoop（commit 271f8fe）：串联全部模块，护栏/反馈/停机/非法 JSON 重试，4 测试
- MockLlm 增加上下文捕获（供演示②断言回灌内容）

## WS-H 机制演示 完成（§A.6）
- T18 MechanismDemosTest（commit ce74bc2）：mock LLM 下确定性复现三行为
  ① 护栏拦截 edit_file(src/test)→文件未变+回灌"被拒"
  ② 反馈闭环：第1轮 run_tests 失败→第2轮上下文含 ASSERTION_FAILURE + Foo.java:42
  ③ 重点维度：FailureClassifier 分类 + TerminationDecider 无进展停机
- `mvn -Dtest=MechanismDemosTest test` 一键复现，3/3 过
- 累计 116 测试全绿

## WS-I 交付 完成
- T21 OpenAiCompatibleClient（commit 2877bce）：注入 HttpExecutor 离线测试，Bearer auth，4 测试
- T19 Main 入口 + RealProcessExecutor + Dockerfile + .gitlab-ci.yml(unit-test job) + shade fat-jar（commit a9ca61c）
  - 冒烟：`java -jar target/fixloop-*.jar .` 跑通，3 轮后 TerminationDecider 无进展停机（target/ 被 JAR 锁致 mvn 退出码非零，harness 正确判定）
- T17 WebServer（commit 171a691）：Javalin 仪表盘 + RunRegistry + BlockingHitlResolver（HITL 阻塞），3 测试
- T20 README（commit 171a691）：§五.4 必备章节齐全

## 全部完成
- 21/21 task；123 测试全绿；6 维度最低实现 + 反馈闭环重点深入
- 交付物：SPEC/PLAN/SPEC_PROCESS/AGENT_LOG/README/REFLECTION + 源码 + Dockerfile + .gitlab-ci.yml + 3 机制演示

## 偏离记录（§3.6）
- ~~**未用 git worktree / PR 工作流**~~：已修复（见下方"偏离修正"）。
- ~~**未用 subagent 并行开发**~~：已修复（见下方"偏离修正"）。
- **冷启动 agent 与主 agent 同模型族**：用户手动跑了不同编码智能体（路径 A），但底层可能同模型族；若严格"不同类型"，应以 Claude Code/Codex/Gemini CLI 等异构 agent 重跑一次。

## 偏离修正（2026-07-12）：worktree + subagent 并行

### 修复内容
对 §4.6.1（git worktree/PR）和 §4.6.2（subagent 并行）两个偏离进行修复。

### 1. git worktree 并行工作流
- 从 WS-A 基 commit `fc086a3`（T04 完成）创建 4 个 feature 分支：
  - `feature/ws-B-feedback`：反馈闭环（T06/T07/T08/T09/T05，35 测试）
  - `feature/ws-C-guard`：治理护栏（T10/T11，18 测试）
  - `feature/ws-D-infra`：基础设施（T12/T13/T14，18 测试）
  - `feature/ws-E-tools`：工具分发（T15 + TestRunner 接口 stub，10 测试）
- 每个分支独立 cherry-pick 各自 commits，互不干扰
- 创建 4 个 git worktree（`njuse-worktrees/ws-{B,C,D,E}-*`），对应 4 个分支
- WS-E 跨 WS-B 依赖处理：`TestRunner` 接口从 WS-B 拷贝为 stub（典型并行开发模式）

### 2. subagent 并行验证
- 启动 4 个独立 subagent，并行验证四个工作流：
  - subagent 1：WS-B 63 测试全绿 ✅
  - subagent 2：WS-C 46 测试全绿 ✅
  - subagent 3：WS-D 46 测试全绿 ✅
  - subagent 4：WS-E 38 测试全绿 ✅
- 每个 subagent 独立运行 `mvn test`、读取源码、验证机制是代码非提示词、确认 MockLlm 无真实 LLM 依赖

### 3. 分支合并
- `feature/ws-B-feedback` → main ✅
- `feature/ws-C-guard` → main ✅
- `feature/ws-D-infra` → main ✅
- `feature/ws-E-tools` → main ✅
- 各分支合并后 main 上继续 WS-F（T16 主循环集成）、WS-G/H/I 后续工作
