package io.fixloop.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.fixloop.model.EntryType;
import io.fixloop.model.MemoryEntry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 记忆存储（记忆维度，§A.4：存储/检索必须自己实现，不接框架 memory）。
 *
 * <p>持久化到 {@code projectDir/.fixloop/memory.json}（JSON 数组）。
 * {@code put} 覆盖单值条目（如 TEST_COMMAND）；{@code append} 追加多值条目（如 FIX_HISTORY）。
 */
public class MemoryStore {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Path storageFile;
    private final List<MemoryEntry> entries;

    public MemoryStore(Path projectDir) {
        this.storageFile = projectDir.resolve(".fixloop/memory.json");
        this.entries = new ArrayList<>(load());
    }

    public void put(EntryType type, String key, String value) {
        entries.removeIf(e -> e.type() == type && e.key().equals(key));
        entries.add(new MemoryEntry(type, key, value, System.currentTimeMillis()));
        save();
    }

    public void append(EntryType type, String key, String value) {
        entries.add(new MemoryEntry(type, key, value, System.currentTimeMillis()));
        save();
    }

    public Optional<String> get(EntryType type, String key) {
        MemoryEntry last = null;
        for (MemoryEntry e : entries) {
            if (e.type() == type && e.key().equals(key)) {
                last = e;
            }
        }
        return Optional.ofNullable(last).map(MemoryEntry::value);
    }

    public List<MemoryEntry> query(EntryType type, String key) {
        return entries.stream()
                .filter(e -> e.type() == type && e.key().equals(key))
                .toList();
    }

    public boolean containsValue(EntryType type, String key, String value) {
        return entries.stream().anyMatch(e -> e.type() == type && e.key().equals(key) && e.value().equals(value));
    }

    private List<MemoryEntry> load() {
        if (!Files.isRegularFile(storageFile)) {
            return List.of();
        }
        try {
            byte[] bytes = Files.readAllBytes(storageFile);
            if (bytes.length == 0) {
                return List.of();
            }
            return MAPPER.readValue(bytes, new TypeReference<>() {
            });
        } catch (IOException e) {
            return List.of();
        }
    }

    private void save() {
        try {
            Files.createDirectories(storageFile.getParent());
            Files.write(storageFile, MAPPER.writeValueAsBytes(entries));
        } catch (IOException e) {
            throw new IllegalStateException("cannot persist memory: " + e.getMessage(), e);
        }
    }
}
