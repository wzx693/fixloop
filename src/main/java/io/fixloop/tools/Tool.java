package io.fixloop.tools;

import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;

/**
 * 单个工具的执行接口。
 */
public interface Tool {
    ActionResult execute(Action action);
}
