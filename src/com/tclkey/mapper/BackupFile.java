package com.tclkey.mapper;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** App-private, all-or-nothing snapshot. Read v1 only when v2 has never been written. */
final class BackupFile {
    interface Legacy {
        Snapshot read();
    }

    static final class Snapshot implements KeyConfiguration.Reader {
        final long timestamp;
        private final Map<String, String> values;

        Snapshot(long timestamp, KeyConfiguration.Reader source) {
            this.timestamp = timestamp;
            this.values = KeyConfiguration.snapshot(source);
        }

        @Override public String get(String key) { return values.get(key); }

        byte[] encode() throws JSONException {
            JSONObject data = new JSONObject();
            for (Map.Entry<String, String> entry : values.entrySet()) {
                String value = entry.getValue();
                data.put(entry.getKey(), value == null ? JSONObject.NULL : value);
            }
            return new JSONObject().put("version", 2).put("time", timestamp)
                    .put("bindings", data).toString().getBytes(StandardCharsets.UTF_8);
        }

        static Snapshot decode(byte[] bytes) throws JSONException, CharacterCodingException {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            // Android JSONTokener uses NUL as its end-of-input sentinel.
            if (text.indexOf('\0') >= 0) throw new JSONException("Unexpected NUL in backup");
            JSONTokener input = new JSONTokener(text);
            Object parsed = input.nextValue();
            if (!(parsed instanceof JSONObject) || input.nextClean() != 0) {
                throw new JSONException("Invalid snapshot");
            }
            JSONObject root = (JSONObject) parsed;
            Object version = root.get("version");
            if (!Integer.valueOf(2).equals(version) && !Long.valueOf(2).equals(version)) {
                throw new JSONException("Unsupported snapshot version");
            }
            Object time = root.get("time");
            if (!(time instanceof Long || time instanceof Integer) || ((Number) time).longValue() <= 0) {
                throw new JSONException("Invalid backup timestamp");
            }
            JSONObject data = root.getJSONObject("bindings");
            Map<String, String> values = new LinkedHashMap<>();
            for (KeySlot slot : KeySlot.ALL) readValue(data, values, slot.settingKey);
            readValue(data, values, KeyConfiguration.LIST);
            return new Snapshot(((Number) time).longValue(), values::get);
        }

        private static void readValue(JSONObject data, Map<String, String> values, String key)
                throws JSONException {
            // A missing property means corruption. Only an explicit null clears a binding.
            Object value = data.get(key);
            if (value != JSONObject.NULL && (!(value instanceof String)
                    || !StandardCharsets.UTF_8.newEncoder().canEncode((String) value))) {
                throw new JSONException("Invalid snapshot field " + key);
            }
            values.put(key, value == JSONObject.NULL ? null : (String) value);
        }
    }

    private final Path path;
    private final Path initialized;
    private final Legacy legacy;

    BackupFile(Path directory, Legacy legacy) {
        path = directory.resolve("tcl-key-backup-v2.json");
        initialized = directory.resolve("tcl-key-backup-v2.initialized");
        this.legacy = legacy;
    }

    Snapshot read() throws IOException, JSONException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (NoSuchFileException missing) {
            if (!Files.notExists(initialized)) throw missing;
            return legacy.read();
        }
        // A v2 created by an earlier build supersedes v1 even if it is corrupt.
        markInitialized();
        return Snapshot.decode(bytes);
    }

    private void markInitialized() throws IOException {
        if (Files.isRegularFile(initialized)) return;
        try {
            Files.createFile(initialized);
        } catch (FileAlreadyExistsException collision) {
            if (!Files.isRegularFile(initialized)) throw collision;
        }
    }

    boolean ensure(KeyConfiguration.Reader current) {
        try {
            return read() != null || save(current);
        } catch (IOException | JSONException | RuntimeException invalid) {
            // Never silently replace a damaged or unreadable backup at startup.
            return false;
        }
    }

    boolean save(KeyConfiguration.Reader current) {
        try {
            Snapshot snapshot = new Snapshot(System.currentTimeMillis(), current);
            if (!snapshot.values.equals(KeyConfiguration.snapshot(current))) return false;
            Path tmp = Files.createTempFile(path.getParent(), "binding-", ".tmp");
            try {
                try (FileOutputStream stream = new FileOutputStream(tmp.toFile())) {
                    stream.write(snapshot.encode());
                    stream.getFD().sync();
                }
                Snapshot check = Snapshot.decode(Files.readAllBytes(tmp));
                if (check.timestamp != snapshot.timestamp || !check.values.equals(snapshot.values)) return false;
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                // Publishing the marker before the first rename would strand v1
                // after an interrupted save. A later read also repairs the marker.
                try { markInitialized(); } catch (IOException | SecurityException ignored) {}
                return true;
            } finally {
                // A cleanup error after a successful rename must not report a failed save.
                try { Files.deleteIfExists(tmp); } catch (IOException | SecurityException ignored) {}
            }
        } catch (IOException | JSONException | RuntimeException failure) {
            return false;
        }
    }
}
