package com.tclkey.mapper;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Physical controls on the Q10L. Highlight by identity, never by row number. */
enum KeySlot {
    RED("custom_key1", 4149, "红键", "红键", 0xFFFF4D42, false),
    GREEN("custom_key2", 4150, "绿键", "绿键", 0xFF39D353, false),
    BLUE("custom_key3", 4151, "蓝键", "蓝键", 0xFF4C9BFF, false),
    BILI("CustomKey_4171", 4171, "bilibili 键", "bilibili", 0xFFFB7299, true),
    IQIYI("CustomKey_4176", 4176, "奇异果TV 键", "奇异果TV", 0xFF2ED573, true);

    static final List<KeySlot> ALL = Collections.unmodifiableList(Arrays.asList(values()));
    static final List<KeySlot> COLOR_KEYS = Collections.unmodifiableList(Arrays.asList(RED, GREEN, BLUE));

    public final String settingKey;
    public final int keycode;
    public final String title;
    public final String badge;
    public final int accentColor;
    public final boolean inCustomKeyList;

    KeySlot(String settingKey, int keycode, String title, String badge, int accentColor,
            boolean inCustomKeyList) {
        this.settingKey = settingKey;
        this.keycode = keycode;
        this.title = title;
        this.badge = badge;
        this.accentColor = accentColor;
        this.inCustomKeyList = inCustomKeyList;
    }
}
