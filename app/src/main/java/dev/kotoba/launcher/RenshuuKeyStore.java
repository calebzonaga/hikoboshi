package dev.kotoba.launcher;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Optional Renshuu credential. Storage operations belong on a worker, never the UI thread. */
final class RenshuuKeyStore {
  private static final String PROVIDER = "AndroidKeyStore";
  private static final String ALIAS = "hikoboshi.renshuu.aes.v1";
  private static final String FILE_NAME = "renshuu-credential.v1";
  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final byte[] HEADER = {'H', 'R', 'K', 1};
  private static final int IV_BYTES = 12, TAG_BITS = 128, MAX_TOKEN_LENGTH = 4096;
  private static final int OVERHEAD = HEADER.length + IV_BYTES + TAG_BITS / 8;
  // AtomicFile itself does not lock concurrent readers/writers. There is one app process.
  private static final Object LOCK = new Object();

  private final Context context;

  RenshuuKeyStore(Context context) {
    Context app = context.getApplicationContext();
    this.context = app == null ? context : app;
  }

  static boolean validToken(String token) {
    if (token == null || token.isEmpty() || token.length() > MAX_TOKEN_LENGTH) return false;
    for (int i = 0; i < token.length(); i++) {
      char c = token.charAt(i);
      if (c < '!' || c > '~') return false;
    }
    return true;
  }

  void save(String token) throws IOException {
    if (!validToken(token)) throw new IOException("Invalid Renshuu credential format.");
    synchronized (LOCK) {
      byte[] plain = token.getBytes(StandardCharsets.US_ASCII);
      try {
        AtomicFile file = credentialFile();
        SecretKey key = loadKey(keyStore(), true);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length != IV_BYTES) throw new IOException();
        cipher.updateAAD(HEADER);
        byte[] encrypted = cipher.doFinal(plain);
        byte[] record = new byte[HEADER.length + iv.length + encrypted.length];
        System.arraycopy(HEADER, 0, record, 0, HEADER.length);
        System.arraycopy(iv, 0, record, HEADER.length, iv.length);
        System.arraycopy(encrypted, 0, record, HEADER.length + iv.length, encrypted.length);

        FileOutputStream output = file.startWrite();
        boolean finished = false;
        try {
          output.write(record);
          // AtomicFile.finishWrite has no failure result. Surface a failed sync explicitly.
          output.getFD().sync();
          file.finishWrite(output);
          finished = true;
        } finally {
          if (!finished) file.failWrite(output);
        }
        // Confirm the atomic rename did not leave the older ciphertext in place.
        if (!Arrays.equals(record, readRecord(file))) throw new IOException();
      } catch (GeneralSecurityException | IOException | RuntimeException failure) {
        throw new IOException("Could not save the Renshuu credential.");
      } finally {
        Arrays.fill(plain, (byte) 0);
      }
    }
  }

  /** Returns null for an absent record. Invalid/corrupt records fail closed without rewriting. */
  String read() throws IOException {
    synchronized (LOCK) {
      byte[] plain = null;
      try {
        byte[] record = readRecord(credentialFile());
        if (record == null) return null;
        if (record.length <= OVERHEAD) throw new IOException();
        for (int i = 0; i < HEADER.length; i++) {
          if (record[i] != HEADER[i]) throw new IOException();
        }
        SecretKey key = loadKey(keyStore(), false);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, record,
            HEADER.length, IV_BYTES));
        cipher.updateAAD(HEADER);
        int cipherOffset = HEADER.length + IV_BYTES;
        plain = cipher.doFinal(record, cipherOffset, record.length - cipherOffset);
        String value = new String(plain, StandardCharsets.US_ASCII);
        if (!validToken(value)) throw new IOException();
        return value;
      } catch (GeneralSecurityException | IOException | RuntimeException failure) {
        throw new IOException("Could not read the Renshuu credential.");
      } finally {
        if (plain != null) Arrays.fill(plain, (byte) 0);
      }
    }
  }

  boolean hasToken() throws IOException {
    return read() != null;
  }

  /** Deletes both the encryption key and the local record. Safe to repeat after a partial failure. */
  void clear() throws IOException {
    synchronized (LOCK) {
      boolean failed = false;
      // Retire the key first, so a leftover encrypted record is no longer usable.
      try {
        KeyStore store = keyStore();
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS);
        failed = store.containsAlias(ALIAS);
      } catch (GeneralSecurityException | IOException | RuntimeException failure) {
        failed = true;
      }
      // Try the file even if AndroidKeyStore is temporarily unavailable.
      try {
        AtomicFile file = credentialFile();
        file.delete();
        File base = file.getBaseFile();
        failed |= base.exists() || adjacent(base, ".new").exists() || adjacent(base, ".bak").exists();
      } catch (IOException | RuntimeException failure) {
        failed = true;
      }
      if (failed) throw new IOException("Could not fully remove the Renshuu credential.");
    }
  }

  private AtomicFile credentialFile() throws IOException {
    File directory = context.getNoBackupFilesDir();
    if (directory == null || !directory.isDirectory()) throw new IOException();
    return new AtomicFile(new File(directory, FILE_NAME));
  }

  private static File adjacent(File base, String extension) {
    return new File(base.getPath() + extension);
  }

  /** Never trust file length or allocate relative to data read from disk. */
  private static byte[] readRecord(AtomicFile file) throws IOException {
    try (FileInputStream input = file.openRead()) {
      byte[] buffer = new byte[OVERHEAD + MAX_TOKEN_LENGTH + 1];
      int count = 0;
      while (count < buffer.length) {
        int read = input.read(buffer, count, buffer.length - count);
        if (read < 0) break;
        if (read == 0) throw new IOException();
        count += read;
      }
      if (count == buffer.length) throw new IOException();
      return Arrays.copyOf(buffer, count);
    } catch (FileNotFoundException missing) {
      File base = file.getBaseFile();
      if (base.exists() || adjacent(base, ".bak").exists()) throw missing;
      return null;
    }
  }

  private static KeyStore keyStore() throws GeneralSecurityException, IOException {
    KeyStore store = KeyStore.getInstance(PROVIDER);
    store.load(null);
    return store;
  }

  private static SecretKey loadKey(KeyStore store, boolean create) throws GeneralSecurityException {
    Key stored = store.getKey(ALIAS, null);
    if (stored instanceof SecretKey) return (SecretKey) stored;
    if (stored != null || !create) throw new GeneralSecurityException();
    KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
    generator.init(new KeyGenParameterSpec.Builder(ALIAS,
        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
        .setKeySize(256)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setRandomizedEncryptionRequired(true)
        .build());
    return generator.generateKey();
  }
}
