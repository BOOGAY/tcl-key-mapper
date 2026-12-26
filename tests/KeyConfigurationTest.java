package com.tclkey.mapper;

import java.util.HashMap;
import java.util.Map;

import static com.tclkey.mapper.KeyConfiguration.*;

public final class KeyConfigurationTest {
    private static final String RED = KeySlot.RED.settingKey;
    private static final String APP = KeySlot.BILI.settingKey;

    static class Fake implements Settings {
        final Map<String, String> values = new HashMap<>();
        int writes;
        int deny, throwAfter, silentlyIgnore, refuseRollback;

        public String get(String key) { return values.get(key); }

        public boolean put(String key, String value) {
            writes++;
            if (writes == deny || writes == refuseRollback) return false;
            if (writes == silentlyIgnore) return true;
            if (value == null) values.remove(key); else values.put(key, value);
            if (writes == throwAfter) throw new SecurityException();
            return true;
        }
    }

    public static void main(String[] args) {
        Fake tv = new Fake();
        tv.values.put(RED, "old");
        Map<String, String> saved = snapshot(tv);
        assert saved.size() == 6 && saved.containsKey(APP) && saved.get(APP) == null;
        assert bind(tv, KeySlot.BILI, "app") == Result.OK;
        assert "[\"4171\"]".equals(tv.get(LIST));
        assert bind(tv, KeySlot.BILI, "app") == Result.OK && tv.writes == 2;
        assert bind(tv, KeySlot.RED, "new") == Result.OK;
        assert restore(tv, saved::get) == Result.OK;
        assert "old".equals(tv.get(RED)) && tv.get(APP) == null && tv.get(LIST) == null;

        tv.values.put(LIST, "[123,\"0\",\"231\",\"4171\"]");
        saved.put(LIST, "[\"4176\",\"456\",\"4176\"]");
        assert restore(tv, saved::get) == Result.OK;
        assert "[123,\"4176\"]".equals(tv.get(LIST));
        tv.values.put(LIST, "invalid");
        assert bind(tv, KeySlot.BILI, "new") == Result.FAILED;
        assert restore(tv, saved::get) == Result.FAILED;
        assert tv.get(APP) == null && "invalid".equals(tv.get(LIST));
        try {
            snapshot(tv);
            throw new AssertionError("An invalid list must not replace a working backup");
        } catch (IllegalArgumentException expected) {
            assert expected.getCause() instanceof org.json.JSONException;
        }

        Fake concurrent = new Fake() {
            @Override public boolean put(String key, String value) {
                if (APP.equals(key) && value != null) values.put(LIST, "[123]");
                return super.put(key, value);
            }
        };
        assert bind(concurrent, KeySlot.BILI, "new") == Result.FAILED;
        assert "[123]".equals(concurrent.get(LIST)) && concurrent.get(APP) == null;

        for (int failedWrite = 1; failedWrite <= 6; failedWrite++) {
            for (int mode = 0; mode < 3; mode++) {
                Fake device = new Fake();
                for (KeySlot slot : KeySlot.ALL) device.values.put(slot.settingKey, "changed");
                device.values.put(LIST, "[\"4171\"]");
                Map<String, String> before = snapshot(device);
                if (mode == 0) device.deny = failedWrite;
                if (mode == 1) device.throwAfter = failedWrite;
                if (mode == 2) device.silentlyIgnore = failedWrite;
                assert restore(device, saved::get) == Result.FAILED;
                assert before.equals(snapshot(device)) : "rollback at " + failedWrite;
            }
        }
        Fake partial = new Fake();
        partial.deny = 2;
        partial.refuseRollback = 3;
        assert bind(partial, KeySlot.BILI, "new") == Result.ROLLBACK_INCOMPLETE;
        assert "new".equals(partial.get(APP));
        Fake denied = new Fake();
        denied.deny = 2;
        assert bind(denied, KeySlot.BILI, "new") == Result.FAILED;
        assert denied.values.isEmpty();
        assert restore(denied, key -> { throw new SecurityException(); }) == Result.FAILED;
        System.out.println("Snapshot, key list, binding, read-back and rollback tests passed.");
    }
}
