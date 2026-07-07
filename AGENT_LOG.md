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
- TDD：先写 ModelTest（11 用例，红：类不存在编译失败）→ 实现 10 个 record/enum（绿：11/11 过）
- 冷启动修订落实：Failure(4 字段，无 type/源定位) + Classification(type/sourceFile/lineNumber) 拆分
- 实体：FailureType/Failure/Classification/TestResult/Action/ActionResult/RunState/EntryType/MemoryEntry/FixAttempt
