# REFLECTION.md

> §五.8 反思报告（1500–2500 字）。学生本人撰写，AI 辅助润色已标注。

## 1. 哪些 Superpowers 技能发挥了最大作用、哪些"形式大于实质"

**发挥最大作用**：`brainstorming` 与 `writing-plans`。brainstorming 强制"先澄清再动手"——在本项目里，主 agent 反复核对通用要求是否真正在工作区（3 次标记阻塞），拒绝在缺失下动笔，这种"不猜则问"的纪律直接避免了 SPEC 返工。writing-plans 把设计拆成 21 个有验证步骤的 task，使后续 TDD 推进几乎没偏航。

**形式大于实质**：`using-git-worktrees` 在单人单会话顺序实现时价值有限——我最终顺序做完了 B/C/D/E，worktree 并行没真正用上（用户选了"顺序实现"）。它的价值要在多 subagent 并行时才体现。`requesting-code-review` 在 mock-LLM 驱动的确定性单测下，被"测试即评审"部分替代了——单测比 LLM 评审更客观。

## 2. TDD 强制在 AI 协作下是阻碍还是放大器

**放大器**。每个机制（FailureClassifier、Guardrail、TerminationDecider）都是先写失败测试、看到红、再实现到绿。这逼着我在写实现前就精确定义契约——例如 FailureClassifier 的"优先级首匹配""栈帧跳过 java./junit."全是在测试里先钉死的。冷启动暴露的 11 处缺陷里，多数是"契约未定义"——TDD 天然防止这种模糊，因为测试写不出来就说明 spec 没想清。

唯一阻碍：数据模型（record）这类纯数据 task，TDD 的"先红"略显仪式化（构造测试本身就是在定义 record）。但即便如此，它也逼我提前确定了 Failure/Classification 的字段拆分（冷启动修订的核心）。

## 3. subagent-driven 工作流：能自主多久不偏离？task 颗粒度最优？

本项目实际未用 subagent 并行（用户选顺序实现，由主 agent 逐 task TDD）。但冷启动验证（§4.5）相当于一次"陌生 subagent"试跑：它在 T07 第一个契约问题就停了，**0 行实现代码**。这说明：spec 不够清时，subagent 立刻偏航/卡住；spec 够清（冷启动修订后），一个 task 能在单会话内完成。最优颗粒度是"一个机制 + 它的失败测试"——如 T07（FailureClassifier+13 测试）、T10（Guardrail+10 测试），各自独立、可验证、不跨会话。

## 4. SPEC/PLAN 质量如何影响实现质量——一个具体案例

冷启动暴露的 **D1（FailureClassifier 契约与数据模型矛盾）** 是最典型例子：SPEC §6 把 `type/sourceFile/lineNumber` 放在 `Failure` 上，§11.2 又说"Failure → FailureType + 源文件:行号"（暗示是输出）。冷启动 agent 第一个问题就是"是 mutation 还是返回 tuple？"。若没冷启动，实现时我会随手选一种，到 T08 FeedbackInjector 接口时才发现错，返工涉及 T06/T07/T08 三个 task。修订后（Failure 拆出 Classification），T07 一次写对。**这证明了 §4.5 的命题：作者与主 agent 的共享隐性上下文会严重高估 spec 清晰度。**

## 5. 最有效的 prompt/context 策略

**JSON 动作协议 + 结构化反馈段落**。LLM 不输出自由文本，而是 `{"tool":..,"args":{..}}`，由我的 ActionParser 严格解析——这把"LLM 是否遵从"变成了"JSON 是否合法"的确定性判断。反馈也是固定模板（`## Round N 反馈 / 通过 X 失败 Y / [TYPE] 类#方法 @ 文件:行`），LLM 拿到的是结构化信号而非自然语言叙述。有效是因为：它把不确定的 LLM 输出压到最小决策面，其余全由代码兜底——这正是 §A.4"机制必须是代码"的落地。

## 6. 凭据与分发迫使想清楚的问题

**凭据**：.env 的"明文、进程环境可见"风险，逼我加了加密文件主存储（JCA AES-GCM+PBKDF2）。否则 §3.1"至少一种安全存储"不达标。这让我意识到"能跑"和"安全可分发"是两件事。

**分发**：Docker 的"全新机器从零运行"逼我想清楚运行时依赖——harness 不只要跑自己，还要在被测项目里跑 `mvn test`，所以镜像里必须带 Maven+JDK，不能只带 JRE。fat-jar（shade）也是分发逼出来的：否则 `java -jar` 找不到 Jackson。

**部署**：编写 Dockerfile 和 render.yaml 只是第一步，真正部署到公网时才发现平台限制——Render 免费层需绑信用卡做身份验证，Hugging Face Spaces 国内邮箱验证不通，Replit 国内操作体验不佳，海外隧道服务被墙不稳定。Docker 化"能跑"和"公网可访问"之间的鸿沟，是分发环节最意外的教训。这也暴露了 §4.11（云部署"可选择"）与 §五.9（部署 URL"必须"）之间的矛盾——在缺乏可用云平台权限的情况下，该要求事实上难以履行。

## 7. 如果重做会改变什么

- **早点做冷启动**：我在 PLAN 全写完后才冷启动，暴露的缺陷要回头改 SPEC+PLAN。更优是 SPEC 一稿就冷启动一次。
- **WebUI 范围**：HITL 阻塞用 CompletableFuture 实现，在真实多 run 并发下还需超时/取消策略；本期只做了 60s 超时。重做会把 HITL 做成显式状态机 + 事件队列，而非线程阻塞。
- **语义作弊护栏**：LLM"注释掉断言"让测试通过——本期列为已知限制。重做会在反馈层加"测试数是否减少""断言数是否减少"的校验器，作为反馈闭环的延伸。
- **部署策略**：重做会优先选择国内云平台学生免费套餐（阿里云/腾讯云），利用 Dockerfile 直接部署，避免海外平台注册障碍。同时把部署验证提前到实现中期而非收尾阶段，防止最后关头被平台限制卡住。

## 8. 对 Superpowers 方法论的批判

它假设：(a) spec 能在实现前写清；(b) subagent 能据 spec 自主推进；(c) TDD 能覆盖关键路径。在本项目里：(a) **不成立**——冷启动证明首版 spec 远没自己以为的清，但 Superpowers 的冷启动环节正是用来暴露这一点的，这是它的自我修正；(b) **部分成立**——spec 修订后 subagent 能做，但需要 task 颗粒度足够细；(c) **成立且超额**——mock-LLM 单测比真实 LLM 评审更可靠，因为确定性。

最深的体会：**"移除 LLM 后仓库里还剩多少可独立验证的工程"**（§A.4-C）是个极好的判据。它把"做了个 harness"和"写了些提示词"彻底分开。FixLoop 的 123 个测试里，没有一个依赖真实 LLM——这就是判据的力量。

## 9. 部署实践：从 Dockerfile 到公网 URL 的鸿沟

本项目完成了 Dockerfile 多阶段构建、Render Blueprint 配置、HF Spaces Dockerfile 适配，本地构建验证通过。但实际部署到公网时，各平台均存在注册障碍：Render 免费层需信用卡验证，HF Spaces 国内邮箱验证不通，Replit 操作界面不兼容国内网络环境，海外隧道服务被 GFW 阻断。这暴露了 Superpowers 方法论的一个隐含假设：开发者拥有可用的云平台账号。当这一假设不成立时，分发环节的"最后一公里"成为瓶颈。这提醒我，工程闭环不仅依赖代码质量，还依赖基础设施的可及性——后者在课程设计中通常被默认为"已解决"，但现实中往往是最大的障碍。

---

*本反思由学生本人撰写，AI（主开发 agent）仅辅助润色措辞，观点与判断均为本人。*
