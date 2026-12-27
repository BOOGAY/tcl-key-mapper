package com.tclkey.mapper;

import com.tclkey.mapper.KeyConfiguration.Result;
import com.tclkey.mapper.KeyConfigurationTest.Fake;
import static com.tclkey.mapper.WirelessSetting.*;

public final class WirelessSettingTest {
    private static final String MASTER = "master";

    public static void main(String[] args) {
        for (int i = 1; i <= 2; i++) {
            for (int mode = 0; mode < 3; mode++) {
                Fake fake = new Fake();
                fake.values.put(MASTER, "0");
                if (mode == 0) fake.deny = i;
                if (mode == 1) fake.throwAfter = i;
                if (mode == 2) fake.silentlyIgnore = i;
                assert change(fake, MASTER, true) == Result.FAILED;
                assert "0".equals(fake.get(MASTER)) && fake.get(WIFI) == null;
            }
        }
        Fake other = new Fake() {
            @Override public boolean put(String key, String value) {
                if (WIFI.equals(key)) {
                    values.put(MASTER, "other");
                    return false;
                }
                return super.put(key, value);
            }
        };
        assert change(other, MASTER, true) == Result.ROLLBACK_INCOMPLETE;
        assert "other".equals(other.get(MASTER));
        Fake tv = new Fake();
        tv.values.put(WIFI, "unexpected");
        assert change(tv, MASTER, true) == Result.FAILED && tv.writes == 0;
        tv.values.put(WIFI, "1");
        tv.values.put(MASTER, "1");
        assert change(tv, MASTER, false) == Result.OK;
        assert "1".equals(tv.get(MASTER)) && "0".equals(tv.get(WIFI)) && tv.writes == 1;
        assert change(tv, MASTER, false) == Result.OK && tv.writes == 1;
        System.out.println("Partial settings failure, external changes and independent disable tests passed.");
    }
}
