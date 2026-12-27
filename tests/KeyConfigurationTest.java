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

    public static void main(String[] args) throws Exception {
        Fake tv = new Fake();
        tv.values.put(RED, "old");
        Map<String, String> saved = snapshot(tv);
        assert saved.size() == 6 && saved.containsKey(APP) && saved.get(APP) == null;
        assert bind(tv, KeySlot.BILI, "app") == Result.OK;
        assert "[\"4171\"]".equals(tv.get(LIST));
        assert bind(tv, KeySlot.BILI, "app") == Result.OK && tv.writes == 2;
        assert bind(tv, KeySlot.RED, "new") == Result.OK;
        SlotReview appReview = new SlotReview(tv, KeySlot.BILI);
        SlotReview redReview = new SlotReview(tv, KeySlot.RED);
        assert restore(tv, saved::get) == Result.OK;
        assert "old".equals(tv.get(RED)) && tv.get(APP) == null && tv.get(LIST) == null;
        int writesBeforeConflict = tv.writes;
        assert bind(tv, KeySlot.RED, "stale", redReview) == Result.CONFLICT;
        assert bind(tv, KeySlot.BILI, "stale", appReview) == Result.CONFLICT;
        SlotReview disabled = new SlotReview(tv, KeySlot.BILI);
        tv.values.put(LIST, "[4171]");
        assert bind(tv, KeySlot.BILI, "stale", disabled) == Result.CONFLICT;
        assert bind(tv, KeySlot.IQIYI, "wrong slot", disabled) == Result.FAILED;
        assert bind(tv, KeySlot.BILI, "no review", null) == Result.FAILED;
        assert tv.writes == writesBeforeConflict;
        tv.values.put(LIST, "[4171, 123]");
        Map<String, String> noChange = snapshot(tv);
        assert restore(tv, noChange::get) == Result.OK && tv.writes == writesBeforeConflict;

        tv.values.put(LIST, "[123,\"0\",\"231\",\"4171\"]");
        saved.put(LIST, "[\"4176\",\"456\",\"4176\"]");
        assert restore(tv, saved::get) == Result.OK;
        assert "[123,\"0\",\"231\",\"4176\"]".equals(tv.get(LIST));
        saved.put(LIST, "[4176,\"4171\",4176]");
        assert restore(tv, saved::get) == Result.OK;
        assert "[123,\"0\",\"231\",4176,\"4171\"]".equals(tv.get(LIST));
        saved.put(LIST, "[\"4176\",\"456\",\"4176\"]");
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

        for (String damaged : new String[]{"\0", "[123]\0[4171]", " \0 "}) {
            Fake invalid = new Fake();
            invalid.values.put(LIST, damaged);
            assert bind(invalid, KeySlot.BILI, "new") == Result.FAILED;
            assert restore(invalid, saved::get) == Result.FAILED;
            invalid.values.put(LIST, "[4171,123]");
            assert restore(invalid, key -> LIST.equals(key) ? damaged : null) == Result.FAILED;
            assert invalid.writes == 0;
        }

        Fake concurrent = new Fake() {
            @Override public boolean put(String key, String value) {
                if (APP.equals(key) && value != null) values.put(LIST, "[123]");
                return super.put(key, value);
            }
        };
        assert bind(concurrent, KeySlot.BILI, "new") == Result.FAILED;
        assert "[123]".equals(concurrent.get(LIST)) && concurrent.get(APP) == null;

        Fake late = new Fake() {
            @Override public boolean put(String key, String value) {
                if (LIST.equals(key) && value != null) values.put(APP, "external update");
                return super.put(key, value);
            }
        };
        assert bind(late, KeySlot.BILI, "mine") == Result.ROLLBACK_INCOMPLETE;
        assert "external update".equals(late.get(APP)) && late.get(LIST) == null;

        Fake overwrite = new Fake() {
            @Override public boolean put(String key, String value) {
                if (LIST.equals(key)) {
                    values.put(APP, "external app");
                    values.put(LIST, "[99]");
                    return false;
                }
                return super.put(key, value);
            }
        };
        assert bind(overwrite, KeySlot.BILI, "mine") == Result.ROLLBACK_INCOMPLETE;
        assert "external app".equals(overwrite.get(APP)) && "[99]".equals(overwrite.get(LIST));

        Fake legacy = new Fake();
        legacy.values.put(LIST, "[123, \"4171\",0,231]");
        legacy.values.put("CustomKey_0", "unused");
        legacy.values.put("CustomKey_231", "foreign");
        assert cleanupLegacy(legacy) == Result.OK && legacy.writes == 0;
        assert "[123, \"4171\",0,231]".equals(legacy.get(LIST));
        legacy.values.put("tclkey_voice_slot", "unused");
        Map<String, String> oldState = new HashMap<>(legacy.values);
        legacy.deny = 3;
        assert cleanupLegacy(legacy) == Result.FAILED;
        assert legacy.values.equals(oldState);
        assert cleanupLegacy(legacy) == Result.OK;
        assert "[123,\"4171\",231]".equals(legacy.get(LIST));
        assert "foreign".equals(legacy.get("CustomKey_231"));
        assert legacy.get("tclkey_voice_slot") == null && legacy.get("CustomKey_0") == null;
        int count = legacy.writes;
        assert cleanupLegacy(legacy) == Result.OK && legacy.writes == count;
        legacy.values.put(LIST, "[1,2] garbage");
        assert bind(legacy, KeySlot.BILI, "mine") == Result.FAILED && legacy.writes == count;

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
