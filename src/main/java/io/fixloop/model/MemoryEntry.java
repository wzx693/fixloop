package io.fixloop.model;

/**
 * 持久化的记忆条目。
 *
 * @param type      条目类型
 * @param key       检索键（如失败签名）
 * @param value      值（如试过的动作）
 * @param timestamp 时间戳
 */
public record MemoryEntry(EntryType type, String key, String value, long timestamp) {
}
