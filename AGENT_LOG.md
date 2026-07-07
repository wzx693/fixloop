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
- T05 MavenTestRunner：注入 ProcessExecutor 可离线测试；编译失败合成 (compilation) Failure，4 测试
- WS-B 内 T05/T06 顺序对调（T05 委托 T06 的 FailureParser，故先实现 T06）——合理重排
- 累计 63 测试全绿；重点维度五机制（TestRunner/FailureParser/FailureClassifier/FeedbackInjector/TerminationDecider）全部代码化、可脱 LLM 单测
