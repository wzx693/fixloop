package io.fixloop.web;

import io.fixloop.loop.HitlResolver;
import io.fixloop.model.Action;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 阻塞式 HITL 决策器：护栏拦截时阻塞当前 run 线程，等 Web 端点完成 future。
 */
public class BlockingHitlResolver implements HitlResolver {

    private final RunRegistry registry;
    private final String runId;

    public BlockingHitlResolver(RunRegistry registry, String runId) {
        this.registry = registry;
        this.runId = runId;
    }

    @Override
    public boolean approve(Action pending) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        registry.setPending(runId, pending, future);
        try {
            return future.get(60, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
