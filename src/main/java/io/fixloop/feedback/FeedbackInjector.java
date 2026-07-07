package io.fixloop.feedback;

import io.fixloop.model.Classification;
import io.fixloop.model.Failure;
import io.fixloop.model.FixAttempt;
import io.fixloop.model.TestResult;

import java.util.List;

/**
 * 把测试结果 + 分类 + 上轮动作格式化为上下文固定段落（反馈闭环的"回灌"，§A.4-B 必须是代码）。
 *
 * <p>输出模板（SPEC §11.2）：
 * <pre>
 * ## Round N 反馈
 * - 通过 X / 失败 Y
 * - [TYPE] className#testName @ file:line — message
 * - 上轮动作：tool arg（失败数 b→a，无进展/进展/退步，剩余预算 R 轮）
 * </pre>
 */
public class FeedbackInjector {

    public String inject(TestResult result,
                         List<Classification> classifications,
                         FixAttempt lastAttempt,
                         int round,
                         int maxRounds) {
        StringBuilder sb = new StringBuilder();
        sb.append("## Round ").append(round).append(" 反馈\n");
        int passed = result.runCount() - result.failureCount();
        sb.append("- 通过 ").append(passed).append(" / 失败 ").append(result.failureCount()).append("\n");

        List<Failure> failures = result.failures();
        for (int i = 0; i < failures.size(); i++) {
            Failure f = failures.get(i);
            Classification c = i < classifications.size() ? classifications.get(i) : null;
            sb.append("- [").append(c == null ? "UNKNOWN" : c.type()).append("] ");
            sb.append(f.className()).append("#").append(f.testName());
            String loc = locationString(c);
            sb.append(" @ ").append(loc);
            if (f.message() != null && !f.message().isBlank()) {
                sb.append(" — ").append(f.message().split("\n", 2)[0]);
            }
            sb.append("\n");
        }

        if (lastAttempt != null) {
            sb.append("- 上轮动作：").append(actionSummary(lastAttempt.action()));
            int before = lastAttempt.before().failureCount();
            int after = lastAttempt.after().failureCount();
            sb.append("（失败数 ").append(before).append("→").append(after).append("，");
            int delta = lastAttempt.failureDelta();
            if (delta == 0) {
                sb.append("无进展");
            } else if (delta < 0) {
                sb.append("进展");
            } else {
                sb.append("退步");
            }
            int remaining = Math.max(0, maxRounds - round);
            sb.append("，剩余预算 ").append(remaining).append(" 轮）\n");
        }
        return sb.toString();
    }

    private static String locationString(Classification c) {
        if (c == null || c.sourceFile() == null) {
            return "未知";
        }
        if (c.lineNumber() == null) {
            return c.sourceFile();
        }
        return c.sourceFile() + ":" + c.lineNumber();
    }

    private static String actionSummary(io.fixloop.model.Action a) {
        Object path = a.args().get("path");
        return path != null ? a.toolName() + " " + path : a.toolName();
    }
}
