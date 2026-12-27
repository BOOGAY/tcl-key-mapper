package com.tclkey.mapper;

import org.json.JSONObject;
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
        String red = KeySlot.RED.settingKey;
        Map<String, String> keys = new HashMap<>();
        keys.put(red, "初始设置 🎬");
        keys.put(KeyConfiguration.LIST, "[123,\"4171\"]");
        try {
            BackupFile store = new BackupFile(directory, () -> null);
            assert store.read() == null;
            BackupFile.Snapshot v1 = new BackupFile.Snapshot(123L, keys::get);
            BackupFile upgraded = new BackupFile(directory, () -> v1);
            assert upgraded.ensure(k -> { throw new AssertionError("must not overwrite v1"); });
            assert upgraded.read().timestamp == 123L && !Files.exists(file);
            assert store.ensure(keys::get);
            assert Files.isRegularFile(file);
            BackupFile.Snapshot first = store.read();
            assert first.timestamp > 0 && first.get(KeySlot.IQIYI.settingKey) == null;
            assert keys.get(red).equals(first.get(red));
            assert upgraded.read().timestamp == first.timestamp;
            byte[] original = Files.readAllBytes(file);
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
            for (byte[] damaged : new byte[][] {
                Arrays.copyOf(original, original.length / 2),
                partial.toString().getBytes(StandardCharsets.UTF_8),
                "{}".getBytes(StandardCharsets.UTF_8)
            }) {
                Files.write(file, damaged);
                assert !upgraded.ensure(keys::get);
                assert Arrays.equals(damaged, Files.readAllBytes(file));
            }
            assert store.save(keys::get);
            assert "other".equals(store.read().get(red));
            assert store.read().get(KeyConfiguration.LIST) == null;
            Files.delete(file);
            Files.createDirectory(file); // force move failure after writing a complete temp file
            assert !store.save(keys::get);
            assert Files.isDirectory(file);
            assert !store.ensure(keys::get);
        } finally {
            Files.deleteIfExists(file);
            Files.delete(directory); // also checks that failed writes leave no temporary files
        }
        System.out.println("Legacy, disk round-trip, concurrent capture, corruption and move failure tests passed.");
    }
}
