package io.fixloop.guard;

import io.fixloop.model.Action;
import io.fixloop.model.RunState;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HitlStateMachineTest {

    private final HitlStateMachine sm = new HitlStateMachine();
    private final Action action = new Action("edit_file", Map.of("path", "src/test/Foo.java"), "{}");

    @Test
    void initialStateIsRunning() {
        assertEquals(RunState.RUNNING, sm.state());
        assertNull(sm.pending());
    }

    @Test
    void pauseTransitionsToPausedAndStoresPending() {
        sm.pause(action);
        assertEquals(RunState.PAUSED_PENDING_APPROVAL, sm.state());
        assertEquals(action, sm.pending());
    }

    @Test
    void approveReturnsActionAndResumes() {
        sm.pause(action);
        Action approved = sm.approve();
        assertEquals(action, approved);
        assertEquals(RunState.RUNNING, sm.state());
        assertNull(sm.pending());
    }

    @Test
    void denyReturnsFeedbackAndResumes() {
        sm.pause(action);
        String feedback = sm.deny();
        assertEquals(RunState.RUNNING, sm.state());
        assertNull(sm.pending());
        assertNotNull(feedback);
        assertTrue(feedback.contains("被拒"));
        assertTrue(feedback.contains("edit_file"));
    }

    @Test
    void terminateTransitionsToTerminated() {
        sm.terminate();
        assertEquals(RunState.TERMINATED, sm.state());
    }

    @Test
    void pauseWhenNotRunningIsIllegal() {
        sm.terminate();
        assertThrows(IllegalStateException.class, () -> sm.pause(action));
    }

    @Test
    void approveWhenNotPausedIsIllegal() {
        assertThrows(IllegalStateException.class, sm::approve);
    }

    @Test
    void denyWhenNotPausedIsIllegal() {
        assertThrows(IllegalStateException.class, sm::deny);
    }
}
