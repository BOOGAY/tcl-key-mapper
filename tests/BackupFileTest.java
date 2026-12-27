package com.tclkey.mapper;

import org.json.JSONObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class BackupFileTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("mapper-backup-");
        Path file = directory.resolve("tcl-key-backup-v2.json");
        Path marker = directory.resolve("tcl-key-backup-v2.initialized");
        String red = KeySlot.RED.settingKey;
        Map<String, String> keys = new HashMap<>();
        keys.put(red, "初始设置 🎬");
        keys.put(KeyConfiguration.LIST, "[123,\"4171\"]");
        try {
            BackupFile store = new BackupFile(directory, () -> null);
            assert store.read() == null;
            Map<String, Object> v1 = new HashMap<>(keys);
            v1.put("has_backup", true);
            v1.put("backup_time", 123L);
            BackupFile upgraded = new BackupFile(directory, () -> v1);
            assert upgraded.ensure(k -> { throw new AssertionError("must not overwrite v1"); });
            assert upgraded.read().timestamp == 123L && !Files.exists(file);
            // A v2 may arrive between the v1 existence check and preferences read.
            int[] legacyReads = {0};
            BackupFile racing = new BackupFile(directory, () -> {
                if (++legacyReads[0] == 2) {
                    assert store.save(key -> red.equals(key) ? "newer" : null);
                }
                return v1;
            });
            BackupFile.Revision observed = racing.inspect();
            assert racing.saveChecked(keys::get, KeyConfiguration.snapshot(keys::get), observed) != KeyConfiguration.Result.OK
                    : "replaced a newer backup during migration";
            assert "newer".equals(store.read().get(red));
            Files.delete(file);
            Files.delete(marker);
            Files.createDirectory(file);
            assert !upgraded.save(keys::get);
            Files.delete(file);
            assert !Files.exists(marker);
            assert upgraded.read().timestamp == 123L;
            assert store.ensure(keys::get);
            assert Files.isRegularFile(file);
            BackupFile.Snapshot first = store.read();
            assert first.timestamp > 0 && first.get(KeySlot.IQIYI.settingKey) == null;
            assert keys.get(red).equals(first.get(red));
            assert upgraded.read().timestamp == first.timestamp;
            byte[] original = Files.readAllBytes(file);
            Files.delete(marker); // Process exited after renaming, before marking.
            assert upgraded.read().timestamp == first.timestamp;
            assert Files.isRegularFile(marker);
            Files.delete(marker);
            Files.createDirectory(marker); // A marker collision must not hide a valid v2.
            assert store.save(keys::get);
            assert upgraded.read().timestamp != 123L;
            assert store.ensure(keys::get);
            Files.delete(file);
            assert !upgraded.ensure(keys::get) : "must not expose stale v1";
            assert !Files.exists(file);
            Files.write(file, original);
            Files.delete(marker); // A damaged snapshot from a pre-marker build.
            Files.write(file, new byte[]{'{'});
            assert !upgraded.ensure(keys::get);
            Files.delete(file);
            assert !upgraded.ensure(keys::get);
            Files.write(file, original);
            keys.put(red, "other");
            keys.put(KeyConfiguration.LIST, "broken");
            assert !store.save(keys::get);
            assert Arrays.equals(original, Files.readAllBytes(file));
            assert store.ensure(keys::get) && first.get(red).equals(store.read().get(red));
            keys.remove(KeyConfiguration.LIST);
            int[] reads = {0};
            assert !store.save(k -> red.equals(k) ? "moving-" + ++reads[0] : keys.get(k));
            assert Arrays.equals(original, Files.readAllBytes(file));
            JSONObject partial = new JSONObject(new String(original, StandardCharsets.UTF_8));
            partial.getJSONObject("bindings").remove(red);
            String encoded = new String(original, StandardCharsets.UTF_8);
            byte[] malformedUtf8 = original.clone();
            for (int i = 0; i < original.length; i++) {
                if (original[i] < 0) { malformedUtf8[i] = (byte) 0xff; break; }
            }
            for (byte[] damaged : new byte[][] {
                Arrays.copyOf(original, original.length / 2),
                partial.toString().getBytes(StandardCharsets.UTF_8),
                new JSONObject(encoded).put("version", 2.5).toString().getBytes(StandardCharsets.UTF_8),
                new JSONObject(encoded).put("version", "2").toString().getBytes(StandardCharsets.UTF_8),
                new JSONObject(encoded).put("time", "123").toString().getBytes(StandardCharsets.UTF_8),
                new JSONObject(encoded).put("time", -10).toString().getBytes(StandardCharsets.UTF_8),
                new JSONObject(encoded).put("time", 3.5).toString().getBytes(StandardCharsets.UTF_8),
                (encoded + "\0trailing").getBytes(StandardCharsets.UTF_8),
                malformedUtf8,
                "{}".getBytes(StandardCharsets.UTF_8)
            }) {
                Files.write(file, damaged);
                assert !upgraded.ensure(keys::get) : "accepted damaged snapshot: " + new String(damaged, StandardCharsets.UTF_8);
                assert Arrays.equals(damaged, Files.readAllBytes(file));
            }
            assert store.save(keys::get);
            assert "other".equals(store.read().get(red));
            assert store.read().get(KeyConfiguration.LIST) == null;
            Files.delete(file);
            assert !upgraded.ensure(keys::get);
            assert !Files.exists(file);
            try {
                upgraded.read();
                throw new AssertionError("stale v1 exposed after v2 was lost");
            } catch (IOException expected) {
                // Only an explicit choice to save a replacement can recover a missing v2.
            }
            assert upgraded.save(keys::get);
            assert upgraded.read().timestamp != 123L;
            Files.delete(file);
            Files.createDirectory(file); // force move failure after writing a complete temp file
            assert !store.save(keys::get);
            assert Files.isDirectory(file);
            assert !store.ensure(keys::get);
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(marker);
            Files.delete(directory); // also checks that failed writes leave no temporary files
        }
        System.out.println("Legacy, disk round-trip, concurrent capture, strict corruption, missing v2 and move failure tests passed.");
    }
}
