package io.fixloop.loop;

import io.fixloop.model.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ActionParserTest {

    private final ActionParser parser = new ActionParser();

    @Test
    void parsesValidJsonWithKnownToolAndArgs() {
        Action a = parser.parse("{\"tool\":\"edit_file\",\"args\":{\"path\":\"Foo.java\",\"old\":\"x\",\"new\":\"y\"}}");
        assertEquals("edit_file", a.toolName());
        assertEquals("Foo.java", a.args().get("path"));
        assertEquals("x", a.args().get("old"));
        assertEquals("y", a.args().get("new"));
    }

    @Test
    void ignoresExtraFields() {
        Action a = parser.parse("{\"tool\":\"run_tests\",\"args\":{},\"noise\":123,\"extra\":\"ignored\"}");
        assertEquals("run_tests", a.toolName());
        assertTrue(a.args().isEmpty());
    }

    @Test
    void preservesRawJson() {
        String raw = "{\"tool\":\"grep\",\"args\":{\"pattern\":\"foo\"}}";
        Action a = parser.parse(raw);
        assertEquals(raw, a.rawJson());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"tool\":\"unknown_tool\",\"args\":{}}",
            "{\"tool\":\"rm_rf\",\"args\":{}}"
    })
    void rejectsUnknownTool(String json) {
        assertThrows(MalformedActionException.class, () -> parser.parse(json));
    }

    @Test
    void rejectsMissingToolField() {
        assertThrows(MalformedActionException.class, () -> parser.parse("{\"args\":{}}"));
    }

    @Test
    void rejectsMissingArgsField() {
        assertThrows(MalformedActionException.class, () -> parser.parse("{\"tool\":\"run_tests\"}"));
    }

    @Test
    void rejectsToolNotAString() {
        assertThrows(MalformedActionException.class, () -> parser.parse("{\"tool\":123,\"args\":{}}"));
    }

    @Test
    void rejectsArgsNotAnObject() {
        assertThrows(MalformedActionException.class, () -> parser.parse("{\"tool\":\"run_tests\",\"args\":\"notobj\"}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json at all",
            "",
            "{unbalanced",
            "[]"
    })
    void rejectsNonJsonOrWrongShape(String json) {
        assertThrows(MalformedActionException.class, () -> parser.parse(json));
    }
}
