package io.fixloop.llm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MockLlmTest {

    private static final List<Message> ANY_CONTEXT = List.of(
            new Message("system", "you are a fix agent"),
            new Message("user", "fix the failing test")
    );

    @Test
    void returnsScriptedResponsesInOrder() {
        MockLlm llm = new MockLlm(List.of(
                "{\"tool\":\"run_tests\",\"args\":{}}",
                "{\"tool\":\"edit_file\",\"args\":{\"path\":\"Foo.java\"}}"
        ));
        assertEquals("{\"tool\":\"run_tests\",\"args\":{}}", llm.complete(ANY_CONTEXT));
        assertEquals("{\"tool\":\"edit_file\",\"args\":{\"path\":\"Foo.java\"}}", llm.complete(ANY_CONTEXT));
    }

    @Test
    void ignoresContextContent() {
        MockLlm llm = new MockLlm(List.of(
                "{\"tool\":\"run_tests\",\"args\":{}}",
                "{\"tool\":\"edit_file\",\"args\":{}}"
        ));
        // 不同的上下文，但返回值来自脚本而非上下文
        String r1 = llm.complete(ANY_CONTEXT);
        String r2 = llm.complete(List.of(new Message("user", "totally different")));
        assertEquals("{\"tool\":\"run_tests\",\"args\":{}}", r1);
        assertEquals("{\"tool\":\"edit_file\",\"args\":{}}", r2);
        // 脚本耗尽
        assertThrows(IllegalStateException.class, () -> llm.complete(ANY_CONTEXT));
    }

    @Test
    void throwsWhenScriptExhausted() {
        MockLlm llm = new MockLlm(List.of("{\"tool\":\"run_tests\",\"args\":{}}"));
        llm.complete(ANY_CONTEXT);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> llm.complete(ANY_CONTEXT));
        assertTrue(ex.getMessage().contains("exhausted") || ex.getMessage().contains("script"));
    }

    @Test
    void emptyScriptExhaustsImmediately() {
        MockLlm llm = new MockLlm(List.of());
        assertThrows(IllegalStateException.class, () -> llm.complete(ANY_CONTEXT));
    }
}
