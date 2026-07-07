package io.fixloop.web;

import io.fixloop.loop.AgentLoop;
import io.fixloop.loop.HitlResolver;
import io.fixloop.loop.RunResult;
import io.fixloop.model.Action;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Function;

/**
 * 运行注册表：管理多个 run 的状态与 HITL 阻塞决策。
 * 每个 run 在独立线程跑 {@link AgentLoop}；护栏拦截时 {@link BlockingHitlResolver} 阻塞，
 * 等 Web 端点 /approve 或 /deny 完成 future。
 */
public class RunRegistry {

    private final ConcurrentMap<String, RunEntry> runs = new ConcurrentHashMap<>();

    public String startRun(Function<HitlResolver, AgentLoop> factory) {
        String id = UUID.randomUUID().toString();
        RunEntry entry = new RunEntry();
        runs.put(id, entry);
        BlockingHitlResolver resolver = new BlockingHitlResolver(this, id);
        AgentLoop loop = factory.apply(resolver);
        Thread t = new Thread(() -> {
            try {
                entry.result = loop.run();
            } catch (Exception e) {
                entry.error = e.getMessage();
            } finally {
                entry.finished = true;
            }
        }, "fixloop-run-" + id);
        t.setDaemon(true);
        t.start();
        return id;
    }

    public Action pending(String id) {
        RunEntry e = runs.get(id);
        return e == null ? null : e.pending;
    }

    public RunResult result(String id) {
        RunEntry e = runs.get(id);
        return e == null ? null : e.result;
    }

    public boolean finished(String id) {
        RunEntry e = runs.get(id);
        return e != null && e.finished;
    }

    public void setPending(String id, Action action, CompletableFuture<Boolean> future) {
        RunEntry e = runs.get(id);
        if (e != null) {
            e.pending = action;
            e.pendingFuture = future;
        }
    }

    public void approve(String id) {
        complete(id, true);
    }

    public void deny(String id) {
        complete(id, false);
    }

    private void complete(String id, boolean val) {
        RunEntry e = runs.get(id);
        if (e != null && e.pendingFuture != null) {
            e.pendingFuture.complete(val);
            e.pending = null;
            e.pendingFuture = null;
        }
    }

    public String stateJson(String id) {
        RunEntry e = runs.get(id);
        if (e == null) {
            return "{\"error\":\"unknown run\"}";
        }
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"finished\":").append(e.finished);
        if (e.pending != null) {
            sb.append(",\"paused\":true,\"pending\":\"").append(e.pending.toolName()).append("\"");
        } else {
            sb.append(",\"paused\":false");
        }
        if (e.result != null) {
            sb.append(",\"finalState\":\"").append(e.result.finalState()).append("\"");
            sb.append(",\"rounds\":").append(e.result.rounds());
            sb.append(",\"reason\":\"").append(e.result.reason()).append("\"");
        }
        if (e.error != null) {
            sb.append(",\"error\":\"").append(e.error).append("\"");
        }
        sb.append("}");
        return sb.toString();
    }

    static class RunEntry {
        volatile RunResult result;
        volatile Action pending;
        volatile CompletableFuture<Boolean> pendingFuture;
        volatile String error;
        volatile boolean finished;
    }
}
