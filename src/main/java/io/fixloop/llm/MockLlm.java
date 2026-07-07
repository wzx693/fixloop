package io.fixloop.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 离线测试用的 mock LLM。按脚本顺序返回预设响应，忽略上下文内容。
 * 脚本耗尽后抛 {@link IllegalStateException}——用于暴露主循环未在预期轮次内停机。
 * 同时记录每次收到的上下文（供反馈闭环演示断言回灌内容）。
 */
public class MockLlm implements LlmClient {

    private final List<String> script;
    private final AtomicInteger cursor = new AtomicInteger(0);
    private final List<List<Message>> receivedContexts = new ArrayList<>();

    public MockLlm(List<String> script) {
        this.script = List.copyOf(script);
    }

    @Override
    public String complete(List<Message> messages) {
        receivedContexts.add(new ArrayList<>(messages));
        int i = cursor.getAndIncrement();
        if (i >= script.size()) {
            throw new IllegalStateException("mock script exhausted: cursor=" + i + ", size=" + script.size());
        }
        return script.get(i);
    }

    public List<List<Message>> receivedContexts() {
        return receivedContexts;
    }
}
