package io.fixloop.model;

/**
 * 主循环与 HITL 状态机的运行状态。
 */
public enum RunState {
    RUNNING,
    PAUSED_PENDING_APPROVAL,
    TERMINATED
}
