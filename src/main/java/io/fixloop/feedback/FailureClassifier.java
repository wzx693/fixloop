package io.fixloop.feedback;

import io.fixloop.model.Classification;
import io.fixloop.model.Failure;
import io.fixloop.model.FailureType;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 失败分类器（反馈闭环的"传感器"，§A.4-B 必须是代码）。
 *
 * <p>契约：{@code classify(Failure) -> Classification}。
 * <p>优先级（首匹配胜出，互斥）：
 * COMPILE_ERROR &gt; MISSING_DEPENDENCY &gt; TIMEOUT &gt; ASSERTION_FAILURE &gt; EXCEPTION。
 *
 * <p>源定位：
 * <ul>
 *   <li>COMPILE_ERROR：从 message 按 {@code File.java:[line]} 提取（非栈帧）。</li>
 *   <li>其它：从 stackTrace 解析 {@code at <FQN>.<method>(<File>:<line>)}，
 *       取第一个非 java./sun./jdk./org.junit./com.intellij. 的帧；无则 null。</li>
 * </ul>
 */
public class FailureClassifier {

    private static final Set<String> SKIP_PREFIXES = Set.of(
            "java.", "java.base/", "sun.", "jdk.", "org.junit.", "com.intellij."
    );

    private static final Pattern STACK_FRAME =
            Pattern.compile("at\\s+([\\w.$/]+)\\.(\\w+)\\(([\\w]+\\.java):(\\d+)\\)");

    private static final Pattern MESSAGE_LOCATION =
            Pattern.compile("([\\w]+\\.java):\\[?(\\d+)");

    private record Loc(String file, Integer line) {
    }

    public Classification classify(Failure f) {
        String message = f.message() == null ? "" : f.message();
        String stack = f.stackTrace() == null ? "" : f.stackTrace();
        String hay = message + "\n" + stack;

        FailureType type;
        Loc loc;
        if (message.contains("cannot find symbol") || message.contains("COMPILATION ERROR")) {
            type = FailureType.COMPILE_ERROR;
            loc = locationFromMessage(message);
        } else if (hay.contains("NoClassDefFoundError") || hay.contains("ClassNotFoundException")) {
            type = FailureType.MISSING_DEPENDENCY;
            loc = locationFromStack(stack);
        } else if (hay.contains("test timed out")) {
            type = FailureType.TIMEOUT;
            loc = locationFromStack(stack);
        } else if (message.contains("AssertionFailedError")
                || message.contains("expected:<")
                || message.contains("assertEquals")) {
            type = FailureType.ASSERTION_FAILURE;
            loc = locationFromStack(stack);
        } else {
            type = FailureType.EXCEPTION;
            loc = locationFromStack(stack);
        }
        return new Classification(type, loc == null ? null : loc.file(), loc == null ? null : loc.line());
    }

    private static Loc locationFromStack(String stack) {
        if (stack == null || stack.isBlank()) {
            return null;
        }
        Matcher m = STACK_FRAME.matcher(stack);
        while (m.find()) {
            String fqn = m.group(1);
            if (SKIP_PREFIXES.stream().noneMatch(fqn::startsWith)) {
                return new Loc(m.group(3), Integer.parseInt(m.group(4)));
            }
        }
        return null;
    }

    private static Loc locationFromMessage(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        Matcher m = MESSAGE_LOCATION.matcher(message);
        if (m.find()) {
            return new Loc(m.group(1), Integer.parseInt(m.group(2)));
        }
        return null;
    }
}
