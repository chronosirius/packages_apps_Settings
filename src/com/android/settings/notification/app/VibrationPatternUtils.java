package com.android.settings.notification.app;

import com.android.internal.R;
import android.content.Context;

class VibrationPatternUtils {
    public static final String VIBRATION_PATTERN_FILE = "vibration_patterns.xml";
    public static final String EXTRA_VIBRATION_PATTERN = "vibration_pattern";

    // stolen from NotificationManagerService VibratorHelper.java
    public static long[] getDefaultPattern(Context context) {
        int[] s = context.getResources().getIntArray(
            com.android.internal.R.array.config_defaultNotificationVibePattern);
        if (s == null) {
            return new long[]{0, 250, 250, 250};
        }
        long[] pattern = new long[s.length];
        for (int i = 0; i < s.length; i++) {
            pattern[i] = s[i];
        }
        return pattern;
    }
}