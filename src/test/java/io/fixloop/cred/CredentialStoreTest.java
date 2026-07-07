package io.fixloop.cred;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class CredentialStoreTest {

    @TempDir
    Path dir;

    private CredentialStore store() {
        return new CredentialStore(dir.resolve("credentials.enc"));
    }

    @Test
    void storeAndLoadRoundTrip() {
        CredentialStore s = store();
        s.store("master-pass", "sk-secret-123");
        assertEquals("sk-secret-123", s.load("master-pass"));
    }

    @Test
    void wrongMasterPasswordFails() {
        CredentialStore s = store();
        s.store("correct-pass", "sk-secret");
        assertThrows(Exception.class, () -> s.load("wrong-pass"));
    }

    @Test
    void isSetReflectsExistence() {
        CredentialStore s = store();
        assertFalse(s.isSet());
        s.store("p", "sk");
        assertTrue(s.isSet());
    }

    @Test
    void statusDoesNotEchoPlaintext() {
        CredentialStore s = store();
        s.store("p", "sk-super-secret-xyz");
        String status = s.status();
        assertFalse(status.contains("sk-super-secret-xyz"));
        assertFalse(status.contains("super-secret"));
        assertTrue(status.contains("已设置") || status.contains("未设置"));
    }

    @Test
    void statusNotSetWhenAbsent() {
        CredentialStore s = store();
        assertTrue(s.status().contains("未设置"));
    }

    @Test
    void clearRemovesCredential() {
        CredentialStore s = store();
        s.store("p", "sk");
        s.clear();
        assertFalse(s.isSet());
        assertThrows(Exception.class, () -> s.load("p"));
    }

    @Test
    void loadFromEnvFallsBackToEnvVar() {
        Optional<String> key = CredentialStore.loadFromEnv(Map.of("OPENAI_API_KEY", "sk-from-env"));
        assertEquals("sk-from-env", key.orElseThrow());
    }

    @Test
    void loadFromEnvEmptyWhenAbsent() {
        assertTrue(CredentialStore.loadFromEnv(Map.of()).isEmpty());
    }
}
