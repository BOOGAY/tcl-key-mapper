package com.tclkey.mapper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Shared write path for one binding and a full Q10L backup. No Android context required. */
final class KeyConfiguration {
    static final String LIST = "CustomKeyList";
    private static final String VOICE = "tclkey_voice_slot";

    interface Reader {
        String get(String key);
    }

    interface Settings extends Reader {
        boolean put(String key, String value);
    }

    enum Result {
        OK, FAILED, CONFLICT, BACKUP_FAILED, ROLLBACK_INCOMPLETE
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
        return restore(settings, backup, null);
    }

    static Result restore(Settings settings, Reader backup, Map<String, String> expected) {
        try {
            Map<String, String> values = snapshot(backup);
            Map<String, String> current = snapshot(settings);
            if (expected != null && !sameManagedKeys(expected, current)) return Result.CONFLICT;
            values.put(LIST, mergeList(current.get(LIST), values.get(LIST)));
            return applyChecked(settings, values, current);
        } catch (JSONException | RuntimeException failure) {
            return Result.FAILED;
        }
    }

    private static boolean sameManagedKeys(Map<String, String> before, Map<String, String> now) throws JSONException {
        JSONArray previous = parseList(before.get(LIST));
        JSONArray current = parseList(now.get(LIST));
        for (KeySlot slot : KeySlot.ALL) {
            if (!Objects.equals(before.get(slot.settingKey), now.get(slot.settingKey))) return false;
            String code = Integer.toString(slot.keycode);
            if (slot.inCustomKeyList && contains(previous, code) != contains(current, code)) return false;
        }
        return true;
    }

    // A slot can be disabled by removing its code without deleting its JSON.
    // Do not pin other codes in the list while the picker is open.
    static final class SlotReview {
        final KeySlot slot;
        final String raw;
        final boolean enabled;

        SlotReview(Reader settings, KeySlot slot) throws JSONException {
            this.slot = slot;
            raw = settings.get(slot.settingKey);
            enabled = !slot.inCustomKeyList || contains(parseList(settings.get(LIST)), Integer.toString(slot.keycode));
        }

        boolean matches(SlotReview other) {
            return other != null && slot == other.slot && Objects.equals(raw, other.raw) && enabled == other.enabled;
        }
    }

    static Result bind(Settings settings, KeySlot slot, String binding) {
        try {
            return bind(settings, slot, binding, new SlotReview(settings, slot));
        } catch (JSONException | RuntimeException unavailable) {
            return Result.FAILED;
        }
    }

    static Result bind(Settings settings, KeySlot slot, String binding, SlotReview reviewed) {
        if (reviewed == null || reviewed.slot != slot) return Result.FAILED;
        Map<String, String> values = new LinkedHashMap<>();
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put(slot.settingKey, reviewed.raw);
        values.put(slot.settingKey, binding);
        try {
            if (!Objects.equals(reviewed.raw, settings.get(slot.settingKey))) return Result.CONFLICT;
            if (slot.inCustomKeyList) {
                String current = settings.get(LIST);
                expected.put(LIST, current);
                JSONArray list = parseList(current);
                String code = Integer.toString(slot.keycode);
                if (reviewed.enabled != contains(list, code)) return Result.CONFLICT;
                values.put(LIST, reviewed.enabled ? current : encodeList(list.put(code)));
            }
            return applyChecked(settings, values, expected);
        } catch (JSONException | RuntimeException failure) {
            return Result.FAILED;
        }
    }

    private static JSONArray parseList(String raw) throws JSONException {
        if (raw == null) return new JSONArray();
        // A JSON escape in the outer backup can decode to the tokener's EOF sentinel.
        if (raw.indexOf('\0') >= 0) throw new JSONException("Unexpected NUL in CustomKeyList");
        if (raw.trim().isEmpty()) return new JSONArray();
        JSONTokener input = new JSONTokener(raw);
        Object parsed = input.nextValue();
        if (!(parsed instanceof JSONArray) || input.nextClean() != 0) {
            throw new JSONException("Invalid CustomKeyList");
        }
        JSONArray list = (JSONArray) parsed;
        // Android can parse an overflowing number but fail to encode it.
        // Reject such input before accepting a snapshot or changing any key.
        encodeList(list);
        return list;
    }

    private static String encodeList(JSONArray list) throws JSONException {
        String encoded = list.toString();
        // A null setting deletes the entire list, including unrelated codes.
        if (encoded == null) throw new JSONException("Unencodable CustomKeyList");
        return encoded;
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
        if (Objects.equals(current, saved)) return current;
        JSONArray merged = new JSONArray();
        for (int i = 0; i < before.length(); i++) {
            String code = before.optString(i);
            boolean managed = false;
            for (KeySlot slot : KeySlot.ALL) {
                if (slot.inCustomKeyList && code.equals(Integer.toString(slot.keycode))) {
                    managed = true;
                    break;
                }
            }
            if (!managed) merged.put(before.get(i));
        }
        for (int i = 0; i < requested.length(); ++i) {
            String code = requested.optString(i);
            for (KeySlot slot : KeySlot.ALL) {
                if (slot.inCustomKeyList && code.equals(Integer.toString(slot.keycode))
                        && !contains(merged, code)) merged.put(requested.get(i));
            }
        }
        return merged.length() == 0 && saved == null ? null : encodeList(merged);
    }

    // Codes 0 and 231 also exist outside this app. A number alone does not
    // identify a legacy mapping. Only remove values matching our own marker.
    static Result cleanupLegacy(Settings settings) {
        try {
            String marker = settings.get(VOICE);
            if (marker == null || marker.trim().isEmpty()) return Result.OK;
            String raw = settings.get(LIST);
            JSONArray list = parseList(raw);
            JSONArray kept = new JSONArray();
            Map<String, String> desired = new LinkedHashMap<>();
            Map<String, String> expected = new LinkedHashMap<>();
            for (String code : new String[]{"0", "231"}) {
                String key = "CustomKey_" + code;
                if (marker.equals(settings.get(key))) {
                    desired.put(key, null);
                    expected.put(key, marker);
                }
            }
            for (int i = 0; i < list.length(); i++) {
                if (!desired.containsKey("CustomKey_" + list.optString(i))) kept.put(list.get(i));
            }
            if (list.length() != kept.length()) {
                desired.put(LIST, encodeList(kept));
                expected.put(LIST, raw);
            }
            desired.put(VOICE, null);
            expected.put(VOICE, marker);
            return applyChecked(settings, desired, expected);
        } catch (JSONException | RuntimeException failure) {
            return Result.FAILED;
        }
    }

    // Settings.Global has no multi-key transaction. Verify every write and unwind in reverse.
    static Result applyChecked(Settings settings, Map<String, String> desired,
                               Map<String, String> original) {
        List<String> attempted = new ArrayList<>();
        try {
            for (Map.Entry<String, String> entry : desired.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if (!Objects.equals(settings.get(key), original.get(key))) {
                    return rollback(settings, original, desired, attempted);
                }
                if (Objects.equals(original.get(key), value)) continue;
                attempted.add(key);
                if (!settings.put(key, value) || !Objects.equals(settings.get(key), value)) {
                    return rollback(settings, original, desired, attempted);
                }
            }
            for (Map.Entry<String, String> entry : desired.entrySet()) {
                if (!Objects.equals(settings.get(entry.getKey()), entry.getValue())) {
                    return rollback(settings, original, desired, attempted);
                }
            }
            return Result.OK;
        } catch (RuntimeException failure) {
            return rollback(settings, original, desired, attempted);
        }
    }

    private static Result rollback(Settings settings, Map<String, String> old,
                                   Map<String, String> desired, List<String> attempted) {
        Result result = Result.FAILED;
        for (int i = attempted.size() - 1; i >= 0; --i) {
            String key = attempted.get(i);
            String value = old.get(key);
            try {
                String observed = settings.get(key);
                if (Objects.equals(observed, value)) continue;
                if (!Objects.equals(observed, desired.get(key))) {
                    // Another writer changed this slot. Its value takes precedence.
                    result = Result.ROLLBACK_INCOMPLETE;
                    continue;
                }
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
