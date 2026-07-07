package io.fixloop.loop;

import io.fixloop.model.Action;

/**
 * 护栏拦截后的人工决策入口（生产由 WebUI 提供，测试可自动批准/拒绝）。
 */
@FunctionalInterface
public interface HitlResolver {
    boolean approve(Action pending);
}
