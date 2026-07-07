package io.fixloop.guard;

import io.fixloop.model.Action;
import io.fixloop.model.RunState;

/**
 * HITL 状态机（治理维度，§A.4-B 必须是纯代码）。
 *
 * <p>状态流转：
 * <pre>
 * RUNNING --pause(action)--> PAUSED_PENDING_APPROVAL
 * PAUSED  --approve()------> RUNNING（返回动作以执行）
 * PAUSED  --deny()---------> RUNNING（返回"被拒"反馈以回灌 LLM）
 * RUNNING --terminate()----> TERMINATED
 * </pre>
 * 非法转换抛 {@link IllegalStateException}。
 */
public class HitlStateMachine {

    private RunState state = RunState.RUNNING;
    private Action pending = null;

    public RunState state() {
        return state;
    }

    public Action pending() {
        return pending;
    }

    public void pause(Action action) {
        if (state != RunState.RUNNING) {
            throw new IllegalStateException("cannot pause from " + state);
        }
        this.pending = action;
        this.state = RunState.PAUSED_PENDING_APPROVAL;
    }

    public Action approve() {
        if (state != RunState.PAUSED_PENDING_APPROVAL) {
            throw new IllegalStateException("cannot approve from " + state);
        }
        Action a = pending;
        pending = null;
        state = RunState.RUNNING;
        return a;
    }

    public String deny() {
        if (state != RunState.PAUSED_PENDING_APPROVAL) {
            throw new IllegalStateException("cannot deny from " + state);
        }
        Action a = pending;
        pending = null;
        state = RunState.RUNNING;
        return "动作被拒（人工拒绝）：" + (a == null ? "?" : a.toolName());
    }

    public void terminate() {
        this.state = RunState.TERMINATED;
        this.pending = null;
    }
}
