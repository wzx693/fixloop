package io.fixloop.cred;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Map;
import java.util.Optional;

/**
 * 凭据安全存储（§3.1 必做）。
 *
 * <p>主存储：带主密码的加密文件（JCA AES-GCM，主密码经 PBKDF2WithHmacSHA256 派生密钥）。
 * 文件格式：salt(16) ‖ iv(12) ‖ ciphertext。
 *
 * <p>便利回退：{@link #loadFromEnv(Map)} 从环境变量读 OPENAI_API_KEY（明文，须在 SPEC 标风险）。
 * key 绝不进日志；{@link #status()} 只回显"已设置/未设置"。
 */
public class CredentialStore {

    private static final String ENV_VAR = "OPENAI_API_KEY";
    private static final int SALT_LEN = 16;
    private static final int IV_LEN = 12;
    private static final int ITERATIONS = 65536;
    private static final int KEY_BITS = 256;
    private static final int GCM_TAG_BITS = 128;

    private final Path storageFile;
    private final SecureRandom random = new SecureRandom();

    public CredentialStore(Path storageFile) {
        this.storageFile = storageFile;
    }

    public void store(String masterPassword, String apiKey) {
        try {
            byte[] salt = new byte[SALT_LEN];
            random.nextBytes(salt);
            byte[] iv = new byte[IV_LEN];
            random.nextBytes(iv);
            SecretKey key = deriveKey(masterPassword, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(apiKey.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Files.createDirectories(storageFile.getParent() == null ? Path.of(".") : storageFile.getParent());
            Files.write(storageFile, concat(salt, iv, cipherText));
        } catch (Exception e) {
            throw new IllegalStateException("cannot store credential: " + e.getMessage(), e);
        }
    }

    public String load(String masterPassword) {
        if (!isSet()) {
            throw new IllegalStateException("credential not set");
        }
        try {
            byte[] all = Files.readAllBytes(storageFile);
            byte[] salt = new byte[SALT_LEN];
            byte[] iv = new byte[IV_LEN];
            byte[] cipherText = new byte[all.length - SALT_LEN - IV_LEN];
            System.arraycopy(all, 0, salt, 0, SALT_LEN);
            System.arraycopy(all, SALT_LEN, iv, 0, IV_LEN);
            System.arraycopy(all, SALT_LEN + IV_LEN, cipherText, 0, cipherText.length);
            SecretKey key = deriveKey(masterPassword, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(cipherText);
            return new String(plain, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("cannot load credential (wrong master password or corrupted): " + e.getMessage(), e);
        }
    }

    public boolean isSet() {
        return Files.isRegularFile(storageFile);
    }

    public String status() {
        return isSet() ? "已设置（不回显明文）" : "未设置";
    }

    public void clear() {
        try {
            Files.deleteIfExists(storageFile);
        } catch (IOException e) {
            throw new IllegalStateException("cannot clear credential: " + e.getMessage(), e);
        }
    }

    public static Optional<String> loadFromEnv(Map<String, String> env) {
        String v = env.get(ENV_VAR);
        return v == null || v.isBlank() ? Optional.empty() : Optional.of(v);
    }

    private SecretKey deriveKey(String masterPassword, byte[] salt) throws Exception {
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        PBEKeySpec spec = new PBEKeySpec(masterPassword.toCharArray(), salt, ITERATIONS, KEY_BITS);
        byte[] derived = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(derived, "AES");
    }

    private static byte[] concat(byte[] a, byte[] b, byte[] c) {
        byte[] out = new byte[a.length + b.length + c.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        System.arraycopy(c, 0, out, a.length + b.length, c.length);
        return out;
    }
}
