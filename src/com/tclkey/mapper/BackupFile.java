package com.tclkey.mapper;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** App-private, all-or-nothing snapshot. Read v1 only when v2 has never been written. */
final class BackupFile {
    private static final Object PUBLICATION = new Object();

    interface Legacy {
        Map<String, ?> read();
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

    // Keep the exact file shown by the dialog, even when its JSON is damaged.
    // A timestamp alone does not distinguish two replacements in one millisecond.
    static final class Revision {
        private final byte[] bytes;
        private final Map<String, Object> legacy = new LinkedHashMap<>();
        private final boolean lost;

        private Revision(byte[] bytes, Map<String, ?> preferences, boolean lost) {
            this.bytes = bytes;
            this.lost = lost;
            // Take one copy before decoding. Even invalid types must participate
            // in conflict detection. Wireless preferences share this file.
            if (preferences != null) {
                legacy.put("has_backup", preferences.get("has_backup"));
                legacy.put("backup_time", preferences.get("backup_time"));
                legacy.put(KeyConfiguration.LIST, preferences.get(KeyConfiguration.LIST));
                for (KeySlot slot : KeySlot.ALL) legacy.put(slot.settingKey, preferences.get(slot.settingKey));
            }
        }

        Snapshot decode() throws IOException, JSONException {
            if (lost) throw new IOException("Missing v2 backup");
            if (bytes != null) return Snapshot.decode(bytes);
            Object present = legacy.get("has_backup");
            if (present == null || Boolean.FALSE.equals(present)) return null;
            Object time = legacy.get("backup_time");
            if (!Boolean.TRUE.equals(present) || (time != null && (!(time instanceof Long) || (Long) time < 0))) {
                throw new IOException("Invalid v1 backup");
            }
            return new Snapshot(time == null ? 0L : (Long) time, key -> (String) legacy.get(key));
        }

        boolean matches(Revision other) {
            return lost == other.lost && Arrays.equals(bytes, other.bytes) && legacy.equals(other.legacy);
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
        return inspect().decode();
    }

    Revision inspect() throws IOException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (NoSuchFileException missing) {
            if (!markerAbsent()) return new Revision(null, null, true);
            Revision revision = new Revision(null, legacy.read(), false);
            if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS) || !markerAbsent()) {
                throw new IOException("Backup changed while reading v1");
            }
            return revision;
        }
        // A v2 created by an earlier build supersedes v1 even if it is corrupt.
        markInitialized();
        return new Revision(bytes, null, false);
    }

    private boolean markerAbsent() {
        return Files.notExists(initialized, LinkOption.NOFOLLOW_LINKS);
    }

    private void markInitialized() {
        // The marker only prevents a stale v1 fallback when v2 disappears.
        // A readable v2 does not require a writable directory. Retry on the next inspection.
        try {
            if (markerAbsent()) Files.createFile(initialized);
        } catch (IOException | SecurityException ignored) {
        }
    }

    boolean ensure(KeyConfiguration.Reader current) {
        try {
            Revision observed = inspect();
            return observed.decode() != null || saveChecked(current, null, observed) == KeyConfiguration.Result.OK;
        } catch (IOException | JSONException | RuntimeException invalid) {
            // Never silently replace a damaged or unreadable backup at startup.
            return false;
        }
    }

    boolean save(KeyConfiguration.Reader current) {
        return saveChecked(current, null, null) == KeyConfiguration.Result.OK;
    }

    KeyConfiguration.Result saveChecked(KeyConfiguration.Reader current, Map<String, String> expected, Revision observed) {
        try {
            Snapshot snapshot = new Snapshot(System.currentTimeMillis(), current);
            if (expected != null && !snapshot.values.equals(expected)) return KeyConfiguration.Result.CONFLICT;
            Path tmp = Files.createTempFile(path.getParent(), "binding-", ".tmp");
            try {
                try (FileOutputStream stream = new FileOutputStream(tmp.toFile())) {
                    stream.write(snapshot.encode());
                    stream.getFD().sync();
                }
                Snapshot check = Snapshot.decode(Files.readAllBytes(tmp));
                if (check.timestamp != snapshot.timestamp || !check.values.equals(snapshot.values)) {
                    return KeyConfiguration.Result.BACKUP_FAILED;
                }
                // Check both sources after the slow write and immediately before publication.
                synchronized (PUBLICATION) {
                    if (!snapshot.values.equals(KeyConfiguration.snapshot(current))
                            || (observed != null && !observed.matches(inspect()))) return KeyConfiguration.Result.CONFLICT;
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    // Publish the marker only after the first rename. A later read also repairs it.
                    markInitialized();
                }
                return KeyConfiguration.Result.OK;
            } finally {
                // A cleanup error after a successful rename must not report a failed save.
                try { Files.deleteIfExists(tmp); } catch (IOException | SecurityException ignored) {}
            }
        } catch (IOException | JSONException | RuntimeException failure) {
            return KeyConfiguration.Result.BACKUP_FAILED;
        }
    }
}
