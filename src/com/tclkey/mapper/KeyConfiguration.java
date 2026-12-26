package com.tclkey.mapper;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Shared write path for one binding and a full Q10L backup. No Android context required. */
final class KeyConfiguration {
    static final String LIST = "CustomKeyList";

    interface Reader {
        String get(String key);
    }

    interface Settings extends Reader {
        boolean put(String key, String value);
    }

    enum Result {
        OK, FAILED, BACKUP_FAILED, ROLLBACK_INCOMPLETE
    }

    // A missing value in the v1 backup is a real unbound slot, not "skip this key".
    static Map<String, String> snapshot(Reader source) {
        Map<String, String> saved = new LinkedHashMap<>();
        for (KeySlot slot : KeySlot.ALL) saved.put(slot.settingKey, source.get(slot.settingKey));
        String list = source.get(LIST);
        try {
            parseList(list);
        } catch (JSONException invalid) {
            throw new IllegalArgumentException("Unreadable CustomKeyList", invalid);
        }
        saved.put(LIST, list);
        return saved;
    }

    static Result restore(Settings settings, Reader backup) {
        try {
            Map<String, String> values = snapshot(backup);
            String current = settings.get(LIST);
            values.put(LIST, mergeList(current, values.get(LIST)));
            return apply(settings, values, current);
        } catch (JSONException | RuntimeException failure) {
            return Result.FAILED;
        }
    }

    static Result bind(Settings settings, KeySlot slot, String binding) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(slot.settingKey, binding);
        if (slot.inCustomKeyList) {
            try {
                String current = settings.get(LIST);
                JSONArray list = parseList(current);
                String code = Integer.toString(slot.keycode);
                values.put(LIST, contains(list, code) ? current : list.put(code).toString());
                return apply(settings, values, current);
            } catch (JSONException | RuntimeException failure) {
                return Result.FAILED;
            }
        }
        return apply(settings, values, null);
    }

    private static JSONArray parseList(String raw) throws JSONException {
        return raw == null || raw.trim().isEmpty() ? new JSONArray() : new JSONArray(raw);
    }

    private static boolean contains(JSONArray list, String code) {
        for (int i = 0; i < list.length(); i++) {
            if (code.equals(list.optString(i))) return true;
        }
        return false;
    }

    // Other apps may have added their own keys since the backup. Leave those keys alone.
    private static String mergeList(String current, String saved) throws JSONException {
        JSONArray before = parseList(current);
        JSONArray requested = parseList(saved);
        JSONArray merged = new JSONArray();
        for (int i = 0; i < before.length(); i++) {
            String code = before.optString(i);
            if ("0".equals(code) || "231".equals(code)) continue;
            boolean managed = false;
            for (KeySlot slot : KeySlot.ALL) {
                if (slot.inCustomKeyList && code.equals(Integer.toString(slot.keycode))) {
                    managed = true;
                    break;
                }
            }
            if (!managed) merged.put(before.get(i));
        }
        for (KeySlot slot : KeySlot.ALL) {
            String code = Integer.toString(slot.keycode);
            if (slot.inCustomKeyList && contains(requested, code)) merged.put(code);
        }
        return merged.length() == 0 && saved == null ? null : merged.toString();
    }

    // Settings.Global has no multi-key transaction. Verify every write and unwind in reverse.
    private static Result apply(Settings settings, Map<String, String> desired, String listRead) {
        Map<String, String> original = new LinkedHashMap<>();
        List<String> attempted = new ArrayList<>();
        try {
            for (String key : desired.keySet()) {
                original.put(key, LIST.equals(key) ? listRead : settings.get(key));
            }
            for (Map.Entry<String, String> entry : desired.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if (!Objects.equals(settings.get(key), original.get(key))) {
                    return rollback(settings, original, attempted);
                }
                if (Objects.equals(original.get(key), value)) continue;
                attempted.add(key);
                if (!settings.put(key, value) || !Objects.equals(settings.get(key), value)) {
                    return rollback(settings, original, attempted);
                }
            }
            return Result.OK;
        } catch (RuntimeException failure) {
            return rollback(settings, original, attempted);
        }
    }

    private static Result rollback(Settings settings, Map<String, String> old, List<String> attempted) {
        Result result = Result.FAILED;
        for (int i = attempted.size() - 1; i >= 0; --i) {
            String key = attempted.get(i);
            String value = old.get(key);
            try {
                if (Objects.equals(settings.get(key), value)) continue;
                if (!settings.put(key, value) || !Objects.equals(settings.get(key), value)) {
                    result = Result.ROLLBACK_INCOMPLETE;
                }
            } catch (RuntimeException failure) {
                result = Result.ROLLBACK_INCOMPLETE;
            }
        }
        return result;
    }
}
