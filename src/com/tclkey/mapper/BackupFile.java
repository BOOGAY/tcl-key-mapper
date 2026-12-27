package com.tclkey.mapper;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

        static Snapshot decode(byte[] bytes) throws JSONException {
            JSONTokener input = new JSONTokener(new String(bytes, StandardCharsets.UTF_8));
            Object parsed = input.nextValue();
            if (!(parsed instanceof JSONObject) || input.nextClean() != 0) {
                throw new JSONException("Invalid snapshot");
            }
            JSONObject root = (JSONObject) parsed;
            if (root.getInt("version") != 2) throw new JSONException("Unsupported snapshot version");
            JSONObject data = root.getJSONObject("bindings");
            Map<String, String> values = new LinkedHashMap<>();
            for (KeySlot slot : KeySlot.ALL) readValue(data, values, slot.settingKey);
            readValue(data, values, KeyConfiguration.LIST);
            return new Snapshot(root.getLong("time"), values::get);
        }

        private static void readValue(JSONObject data, Map<String, String> values, String key)
                throws JSONException {
            // A missing property means corruption. Only an explicit null clears a binding.
            Object value = data.get(key);
            if (value != JSONObject.NULL && !(value instanceof String)) {
                throw new JSONException("Invalid snapshot field " + key);
            }
            values.put(key, value == JSONObject.NULL ? null : (String) value);
        }
    }

    private final Path path;
    private final Legacy legacy;

    BackupFile(Path directory, Legacy legacy) {
        path = directory.resolve("tcl-key-backup-v2.json");
        this.legacy = legacy;
    }

    Snapshot read() throws IOException, JSONException {
        try {
            return Snapshot.decode(Files.readAllBytes(path));
        } catch (NoSuchFileException missing) {
            return legacy.read();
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
