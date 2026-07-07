# SPEC_PROCESS.md — 与 Superpowers 协作生成 spec/plan 的过程

> 本文件满足 §4.4（过程文档）与 §4.5（冷启动验证记录）。是规约工作"最关键的客观证据"。

---

## 一、brainstorming 过程（§4.4）

### 1.1 关键节点：智能体追问了哪些好问题

主开发 agent（opencode/glm-5.2）在 brainstorming 中主动追问并促成修正的点：

1. **"初始想法是空的"**：用户首条消息末尾是模板占位符未填。agent 没有猜测，而是指出占位符为空并强制用户给出方向 → 锁定"自动修复失败单元测试"。
2. **重点维度选择**：agent 没有默认选某个维度，而是对照 §A.4-D 给出治理/反馈/扩展三个"最契合机制必须是代码"的候选，引导用户选了**反馈闭环**。
3. **通用要求缺失（3 次标记）**：agent 反复读文件确认通用要求未真正拼入工作区，拒绝在缺失下动笔，最终用户以 `.docx` 形式提供，agent 用 PowerShell 提取文本。
4. **§五.9 WebUI 与 §4.11 的冲突**：agent 识别出"必须 WebUI"与"如做带服务端"的矛盾，没有自行豁免，而是让用户在"做 Web 仪表盘+HITL / 最小 WebUI / 豁免"间拍板。
5. **§3.1 凭据 .env 不满足"安全存储"**：用户选 .env，agent 对照原文指出 .env 是"来源"非"安全存储"，可能不满足必做项，促成"加密文件+.env 双轨"。

### 1.2 至少 3 轮关键迭代

| 轮次 | 议题 | 用户初态 | 迭代后 | 触发者 |
|---|---|---|---|---|
| 1 | LLM 供应商 | 填"java"（无效） | OpenAI 兼容 | agent 指出"java 非供应商" |
| 2 | 凭据存储 | 只用 .env | 加密文件+.env 双轨 | agent 引 §3.1 原文 |
| 3 | WebUI | 未决 | 做 Web 仪表盘+HITL | agent 引 §五.9 与 §4.11 冲突 |

### 1.3 AI 建议 vs 用户决策

- **采纳 AI**：JSON 动作协议（供应商无关、最可测）、JUnit XML 作为反馈源、只改源码+测试文件受护栏、最大轮次+无进展停机、Docker 分发、加密文件+.env 双轨。均为 agent 给"推荐"项、用户选推荐。
- **推翻/修正 AI**：实现语言——agent 选项里无 Java，用户自填 Java；agent 据此调整（避开 langchain4j 编排层、用 JCA/Javalin）。
- **用户坚持**：凭据初选 .env（最弱），被 agent 引原文后改为双轨——属"用户在 AI 提醒下修正自己"。

### 1.4 反思

- **好**：agent 严守"不猜则问"、反复核对文件真实内容、主动引原文条款而非泛泛提醒。
- **不满**：通用要求以 `.docx` 提供、控制台编码乱码，agent 花了额外步骤提取；说明 brainstorming 对"输入材料就绪状态"敏感，应前置检查文件可读性。

---

## 二、冷启动验证（§4.5）——核心客观证据

### 2.1 设置

- **主开发 agent**：opencode / glm-5.2。
- **冷启动 agent**：用户手动启动的**不同**编码智能体，全新 session、不导入任何先前会话或 memory。
- **给定材料**：仅 `SPEC.md` + `PLAN.md`，无口头解释。
- **指派 task**：T07（FailureClassifier）+ T15（ToolDispatcher）。
- **纪律**：遇不确定即暂停询问，不凭猜测继续。
- **产出位置**：`coldstart/` 子目录（隔离）。

### 2.2 冷启动 agent 的提问清单（原文复述，15 条）

**T07 FailureClassifier**
- Q1 输入/输出契约：`Failure` 已有 type/sourceFile/lineNumber 字段，与 §11.2"Failure → FailureType + 源文件:行号"矛盾。是 mutation 还是返回 tuple？
- Q2 栈帧解析格式：取哪个 `at` 帧？native/lambda/surefire 包装/Caused by 怎么办？
- Q3 多模式匹配优先级：同时命中多个启发式怎么办？
- Q4 COMPILE_ERROR 无堆栈：TestRunner 如何为其产 Failure？stackTrace 放什么？
- Q5 COMPILE_ERROR 源定位：从 message 还是栈帧提取？格式不同。
- Q6 ASSERTION_FAILURE 条件："且"还是"或"？只有 AssertionFailedError 但无 expected/actual 算不算？

**T15 ToolDispatcher**
- Q7 构造函数签名：`ToolDispatcher(Path, TestRunner)`？setter？还需 FailureParser？
- Q8 `ActionResult.output` 各工具写什么？自然语言/机器格式/文件内容？
- Q9 `list_files` glob 方言？支持 `**`？
- Q10 `grep` 输出格式？`file:line:content`？纯行？结构化？
- Q11 `edit_file` 成功 output 写什么？
- Q12 路径规范化算法：`normalize()` 还是 `toRealPath()`？绝对路径怎么处理？

**共同**
- Q13 T05 未实现时 T15 怎么 stub TestRunner？接口定义在哪？
- Q14 包名：`io.fixloop` 确认吗？
- Q15 `coldstart/` 结构：镜像主项目？要 pom.xml？

### 2.3 暴露的 spec 缺陷（分类）

| 缺陷 | 严重 | 涉及 |
|---|---|---|
| D1 FailureClassifier 契约与数据模型矛盾（type 字段既在 Failure 又是分类输出） | 高 | SPEC §6/§11.2 |
| D2 栈帧选取规则未定义（取哪帧、边界情况） | 高 | SPEC §11.2 |
| D3 启发式优先级/互斥未定义 | 高 | SPEC §11.2 |
| D4 COMPILE_ERROR 信号路径不完整（无堆栈、源定位不同） | 高 | SPEC §3.5/§11.2 |
| D5 ASSERTION_FAILURE 匹配条件"且/或"歧义 | 中 | SPEC §11.2 |
| D6 各工具 `ActionResult.output` 内容契约缺失 | 高 | SPEC §3.4/§6 |
| D7 glob/grep 输出格式未定义 | 中 | SPEC §3.4 |
| D8 路径规范化算法未定义 | 中 | SPEC §3.4/§3.6 |
| D9 PLAN 未给 ToolDispatcher 构造签名/依赖接口 | 中 | PLAN T15 |
| D10 TestRunner 接口位置未明（T15 stub 依赖） | 中 | PLAN T05/T15 |
| D11 包名未显式声明 | 低 | SPEC §8 |

### 2.4 不一致解读

- 冷启动 agent 把 §11.2"Failure → FailureType + 源文件:行号"读成"返回 tuple"，与 §6 数据模型"Failure 含 type 字段"冲突——**spec 写错**（D1），不是它读错。
- Q6 它把"且有 expected/actual"读成"两者都必须"——**spec 歧义**（D5），原意是"或"。

### 2.5 产出与预期差距

冷启动 agent **未写任何实现代码**——在 T07 第一个契约问题（Q1）就暂停，随后在 T15 的 output 契约（Q8）再次暂停。即：spec 不足以让一个无背景 agent 独立写出哪怕一个模块的测试。这正是 §4.5 想要的信号：**作者（与主 agent）高估了 spec 清晰度**。

### 2.6 据此对 SPEC/PLAN 的修订（关键 diff）

**SPEC §6 数据模型**
```diff
- Failure: testName, className, type:FailureType, message, stackTrace, sourceFile?, lineNumber?
+ Failure: testName, className, message, stackTrace   // 原始解析结果，无 type/源定位
+ Classification: type:FailureType, sourceFile:String?, lineNumber:Integer?  // 分类输出
```
理由：消除 D1——type/源定位是分类的**输出**，不应在输入 Failure 上。

**SPEC §3.4 工具 output 契约（新增表）**
```
read_file   → output=文件内容
edit_file   → 成功 output="replaced 1 occurrence"; 失败 output=错误说明, success=false
run_tests   → output="Tests run: X, Failures: Y"; structuredResult=TestResult
list_files  → output=换行连接的路径列表
grep        → output=换行连接的 "file:line:content"
```
理由：消除 D6/D7。

**SPEC §3.4 路径规范化（新增）**
```
算法：相对路径基于 projectDir 解析 → Path.normalize() → 校验 startsWith(projectDir)。
不调 toRealPath()（避免依赖文件存在/符号链接）。绝对路径(/etc/passwd)与 ../ 逃逸均被拒。
```
理由：消除 D8。

**SPEC §11.2 FailureClassifier（重写契约+优先级+栈帧+编译错误路径）**
```diff
- Failure → FailureType + 源文件:行号
+ FailureClassifier.classify(Failure) -> Classification
+ 优先级（首匹配胜出，互斥）：
+   COMPILE_ERROR > MISSING_DEPENDENCY > TIMEOUT > ASSERTION_FAILURE > EXCEPTION
+ 栈帧选取：解析主栈 at <FQN>.<method>(<File>:<line>)，取第一个非 java./sun./org.junit./com.intellij 的帧；无则 null
+ COMPILE_ERROR 路径：TestRunner 检测编译失败→合成 Failure(testName="(compilation)", stackTrace=null, message=编译输出)；
+   源定位从 message 按 File.java:[line] 提取（非栈帧）
+ ASSERTION_FAILURE：message 含 AssertionFailedError 或 expected:..but was:.. 或 assertEquals（"或"语义）
```
理由：消除 D1/D2/D3/D4/D5。

**SPEC §8 技术选型（新增包名）**
```
根包名：io.fixloop
```
理由：消除 D11。

**PLAN T05（新增）**
```
T05 产出 TestRunner 接口 + 实现；接口签名 List<TestResult> run(Path projectDir, String command)。
```
理由：消除 D10。

**PLAN T15（修订）**
```diff
- 依赖：T02、T05
+ 依赖：T02、TestRunner 接口(来自 T05)；测试中 stub TestRunner 接口
+ 构造：ToolDispatcher(Path projectDir, TestRunner testRunner)
```
理由：消除 D9/D10。

**Q15（coldstart 结构）**：非 spec 缺陷，属冷启动指令；澄清为"镜像主项目结构 + 独立 pom.xml"。

### 2.7 修订后自评

修订后，T07 与 T15 的契约、输出格式、边界、依赖接口均已闭合到"无背景 agent 可据 spec 直接写测试"的程度。冷启动验证达成其目的：在正式实现前暴露并修复了 11 处缺陷，避免 subagent 在实现期反复偏航。
