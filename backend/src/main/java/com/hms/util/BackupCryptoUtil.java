package com.hms.util;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Utility for streaming AES-256-GCM authenticated encryption and decryption.
 * Stream format: "HMSBACKUP" (9 bytes) || salt (16 bytes) || iv (12 bytes) || ciphertext+tag.
 */
public final class BackupCryptoUtil {

    private static final byte[] MAGIC_HEADER = "HMSBACKUP".getBytes(StandardCharsets.US_ASCII);
    private static final int SALT_LEN = 16;
    private static final int IV_LEN_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int ITERATION_COUNT = 100_000;
    private static final int KEY_LEN_BITS = 256;
    private static final int BUFFER_SIZE = 8192;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private BackupCryptoUtil() {}

    /**
     * Encrypts input stream into output stream using AES-256-GCM with a random salt and IV.
     */
    public static void encrypt(InputStream in, OutputStream out, String password)
            throws IOException, GeneralSecurityException {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password cannot be empty");
        }

        byte[] salt = new byte[SALT_LEN];
        SECURE_RANDOM.nextBytes(salt);
        byte[] ivBytes = new byte[IV_LEN_BYTES];
        SECURE_RANDOM.nextBytes(ivBytes);

        out.write(MAGIC_HEADER);
        out.write(salt);
        out.write(ivBytes);

        SecretKey secretKey = deriveKey(password.toCharArray(), salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, ivBytes));

        try (CipherOutputStream cos = new CipherOutputStream(out, cipher)) {
            byte[] buf = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buf)) != -1) {
                cos.write(buf, 0, read);
            }
            cos.flush();
        }
    }

    /**
     * Creates an InputStream that decrypts on-the-fly, reading the header, salt, and IV.
     */
    public static InputStream createDecryptionStream(InputStream in, String password)
            throws IOException, GeneralSecurityException {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password cannot be empty");
        }

        byte[] magic = new byte[MAGIC_HEADER.length];
        int readMagic = in.readNBytes(magic, 0, magic.length);
        if (readMagic != magic.length || !Arrays.equals(magic, MAGIC_HEADER)) {
            throw new IllegalArgumentException("Invalid backup file: missing HMSBACKUP header");
        }

        byte[] salt = new byte[SALT_LEN];
        if (in.readNBytes(salt, 0, salt.length) != salt.length) {
            throw new IllegalArgumentException("Invalid backup file: truncated salt header");
        }

        byte[] ivBytes = new byte[IV_LEN_BYTES];
        if (in.readNBytes(ivBytes, 0, ivBytes.length) != ivBytes.length) {
            throw new IllegalArgumentException("Invalid backup file: truncated IV header");
        }

        SecretKey secretKey = deriveKey(password.toCharArray(), salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, ivBytes));

        return new CipherInputStream(in, cipher);
    }

    /**
     * Decrypts input stream into output stream.
     */
    public static void decrypt(InputStream in, OutputStream out, String password)
            throws IOException, GeneralSecurityException {
        try (InputStream cis = createDecryptionStream(in, password)) {
            byte[] buf = new byte[BUFFER_SIZE];
            int read;
            while ((read = cis.read(buf)) != -1) {
                out.write(buf, 0, read);
            }
            out.flush();
        }
    }

    private static SecretKey deriveKey(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATION_COUNT, KEY_LEN_BITS);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(keyBytes, "AES");
    }
}
