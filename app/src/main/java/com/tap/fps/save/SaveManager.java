package com.tap.fps.save;

import android.content.Context;
import android.util.Log;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.CRC32;

public class SaveManager {
    private static final String TAG = "SaveManager";
    private static final String PRIMARY_FILE = "frontline_save.json";
    private static final String BACKUP_FILE = "frontline_save.bak";
    private static final String TEMP_FILE = "frontline_save.tmp";

    private final File filesDir;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private volatile SaveData currentData;
    private boolean recoveredFromCorruption = false;

    public SaveManager(Context context) {
        this.filesDir = context.getApplicationContext().getFilesDir();
        this.currentData = loadInternal();
    }

    public SaveData getData() {
        return currentData;
    }

    public boolean wasRecoveredFromCorruption() {
        return recoveredFromCorruption;
    }

    public void saveAsync() {
        final String payload;
        try {
            JSONObject wrapper = new JSONObject();
            String jsonBody = currentData.toJson().toString();
            wrapper.put("crc", computeCrc(jsonBody));
            wrapper.put("payload", jsonBody);
            payload = wrapper.toString();
        } catch (Exception e) {
            Log.e(TAG, "Failed to serialize save data", e);
            return;
        }
        ioExecutor.execute(() -> writeAtomic(payload));
    }

    private void writeAtomic(String payload) {
        File primary = new File(filesDir, PRIMARY_FILE);
        File backup = new File(filesDir, BACKUP_FILE);
        File temp = new File(filesDir, TEMP_FILE);
        try {
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(temp)) {
                fos.write(bytes);
                fos.getFD().sync();
            }
            if (primary.exists()) {
                copyFile(primary, backup);
            }
            if (!temp.renameTo(primary)) {
                copyFile(temp, primary);
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to write save file", e);
        }
    }

    private SaveData loadInternal() {
        File primary = new File(filesDir, PRIMARY_FILE);
        File backup = new File(filesDir, BACKUP_FILE);
        SaveData loaded = tryLoadFile(primary);
        if (loaded != null) return loaded;

        if (primary.exists()) {
            recoveredFromCorruption = true;
            Log.w(TAG, "Primary save corrupted, trying backup");
        }
        loaded = tryLoadFile(backup);
        if (loaded != null) return loaded;

        return new SaveData();
    }

    private SaveData tryLoadFile(File file) {
        if (!file.exists() || file.length() == 0 || file.length() > 512_000) return null;
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = fis.read(buf)) != -1) {
                bos.write(buf, 0, r);
            }
            String raw = bos.toString(StandardCharsets.UTF_8.name());
            JSONObject wrapper = new JSONObject(raw);
            if (!wrapper.has("crc") || !wrapper.has("payload")) return null;
            String body = wrapper.getString("payload");
            long expectedCrc = wrapper.getLong("crc");
            if (computeCrc(body) != expectedCrc) {
                Log.w(TAG, "Checksum mismatch in " + file.getName());
                return null;
            }
            return SaveData.fromJson(new JSONObject(body));
        } catch (Exception e) {
            Log.w(TAG, "Could not parse " + file.getName(), e);
            return null;
        }
    }

    private static long computeCrc(String s) {
        CRC32 crc = new CRC32();
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        crc.update(bytes, 0, bytes.length);
        return crc.getValue();
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.getFD().sync();
        }
    }

    public void shutdown() {
        ioExecutor.shutdown();
    }
}
