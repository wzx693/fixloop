package io.fixloop.memory;

import io.fixloop.model.EntryType;
import io.fixloop.model.MemoryEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MemoryStoreTest {

    @TempDir
    Path projectDir;

    @Test
    void putAndGetTestCommand() {
        MemoryStore store = new MemoryStore(projectDir);
        store.put(EntryType.TEST_COMMAND, "default", "mvn test");
        Optional<String> val = store.get(EntryType.TEST_COMMAND, "default");
        assertTrue(val.isPresent());
        assertEquals("mvn test", val.get());
    }

    @Test
    void appendFixHistoryAndQuery() {
        MemoryStore store = new MemoryStore(projectDir);
        String sig = "com.x.FooTest#bar|ASSERTION_FAILURE";
        store.append(EntryType.FIX_HISTORY, sig, "edit_file Foo.java");
        store.append(EntryType.FIX_HISTORY, sig, "edit_file Bar.java");

        List<MemoryEntry> entries = store.query(EntryType.FIX_HISTORY, sig);
        assertEquals(2, entries.size());
        assertEquals("edit_file Foo.java", entries.get(0).value());
        assertEquals("edit_file Bar.java", entries.get(1).value());
    }

    @Test
    void persistsAcrossInstances() {
        MemoryStore store1 = new MemoryStore(projectDir);
        store1.put(EntryType.TEST_COMMAND, "default", "mvn test");
        store1.append(EntryType.FIX_HISTORY, "sig", "tried X");

        MemoryStore store2 = new MemoryStore(projectDir);
        assertEquals("mvn test", store2.get(EntryType.TEST_COMMAND, "default").orElseThrow());
        assertEquals(1, store2.query(EntryType.FIX_HISTORY, "sig").size());
    }

    @Test
    void queryNonExistentKeyReturnsEmpty() {
        MemoryStore store = new MemoryStore(projectDir);
        assertTrue(store.query(EntryType.FIX_HISTORY, "nope").isEmpty());
        assertTrue(store.get(EntryType.TEST_COMMAND, "nope").isEmpty());
    }

    @Test
    void containsValueDetectsAlreadyTriedAction() {
        MemoryStore store = new MemoryStore(projectDir);
        String sig = "com.x.FooTest#bar|EXCEPTION";
        store.append(EntryType.FIX_HISTORY, sig, "edit_file Foo.java");
        assertTrue(store.containsValue(EntryType.FIX_HISTORY, sig, "edit_file Foo.java"));
        assertFalse(store.containsValue(EntryType.FIX_HISTORY, sig, "edit_file Bar.java"));
    }

    @Test
    void putOverwritesSingleValuedEntry() {
        MemoryStore store = new MemoryStore(projectDir);
        store.put(EntryType.TEST_COMMAND, "default", "mvn test");
        store.put(EntryType.TEST_COMMAND, "default", "mvn -pl core test");
        assertEquals("mvn -pl core test", store.get(EntryType.TEST_COMMAND, "default").orElseThrow());
    }
}
