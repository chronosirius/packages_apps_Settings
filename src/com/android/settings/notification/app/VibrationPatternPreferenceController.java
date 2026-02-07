/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.notification.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.Bundle;
import android.util.Log;

import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.PreferenceControllerMixin;
import com.android.settings.core.SubSettingLauncher;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.notification.NotificationBackend;
import android.preference.PreferenceManager;
import android.content.Intent;


public class VibrationPatternPreferenceController extends NotificationPreferenceController
        implements PreferenceControllerMixin, Preference.OnPreferenceClickListener, PreferenceManager.OnActivityResultListener {

    private static final String KEY_VIBRATION_PATTERN = "vibration_pattern";
    protected static final int CODE = 1001;
    private final Vibrator mVibrator;
    private final NotificationSettings.DependentFieldListener mDependentFieldListener;
    private final SettingsPreferenceFragment mFragment;

    public VibrationPatternPreferenceController(Context context, SettingsPreferenceFragment fragment, NotificationSettings.DependentFieldListener dep, NotificationBackend backend) {
        super(context, backend);
        mVibrator = context.getSystemService(Vibrator.class);
        mDependentFieldListener = dep;
        mFragment = fragment;
    }

    @Override
    public String getPreferenceKey() {
        return KEY_VIBRATION_PATTERN;
    }

    @Override
    public boolean isAvailable() {
        if (!super.isAvailable() || mChannel == null) {
            return false;
        }
        return checkCanBeVisible(NotificationManager.IMPORTANCE_DEFAULT)
                && !isDefaultChannel()
                && mVibrator != null
                && mVibrator.hasVibrator()
                && mChannel.shouldVibrate();
    }

    @Override
    public void displayPreference(androidx.preference.PreferenceScreen screen) {
        super.displayPreference(screen);
        Preference preference = screen.findPreference(getPreferenceKey());
        if (preference != null) {
            preference.setOnPreferenceClickListener(this);
        }
    }

    @Override
    boolean isIncludedInFilter() {
        return mPreferenceFilter.contains(NotificationChannel.EDIT_VIBRATION);
    }

    @Override
    public void updateState(Preference preference) {
        if (mChannel != null && mChannel.shouldVibrate()) {
            long[] vibrationPattern = mChannel.getVibrationPattern();
            if (vibrationPattern != null && vibrationPattern.length > 0) {
                preference.setSummary(formatVibrationPattern(vibrationPattern, true));
            } else {
                preference.setSummary("Default vibration pattern");
            }
        }
    }

    /**
     * Formats the vibration pattern array into a readable string representation.
     * The pattern alternates between wait time and vibrate time in milliseconds.
     */
    public static String formatVibrationPattern(long[] pattern, boolean truncate) {
        if (pattern == null || pattern.length == 0) {
            return "None";
        }

        StringBuilder sb = new StringBuilder();
        if (truncate) sb.append("Pattern: ");
        
        // Create a simple waveform visualization
        for (int i = 0; i < Math.min(pattern.length, truncate ? 10 : pattern.length); i++) {
            if (i % 2 == 0) {
                // Wait time - show as spaces or dots
                sb.append("·");
            } else {
                // Vibrate time - show as blocks
                long duration = pattern[i];
                if (duration > 300) {
                    sb.append("▓▓▓");
                } else if (duration > 150) {
                    sb.append("▓▓");
                } else {
                    sb.append("▓");
                }
            }
            sb.append(" ");
        }
        
        if (pattern.length > 10 && truncate) {
            sb.append("...");
        }
        
        return sb.toString().trim();
    }

    @Override
    public boolean onPreferenceClick(Preference preference) {
        if (mChannel != null && mAppRow != null) {
            Bundle args = new Bundle();
            VibrationEffect cVibrationEffect = mChannel.getVibrationEffect();
            long[] cVibrationPattern = mChannel.getVibrationPattern();
            if (cVibrationPattern != null && cVibrationPattern.length > 0) {
                args.putLongArray(VibrationPatternUtils.EXTRA_VIBRATION_PATTERN, cVibrationPattern);
            } else {
                args.putLongArray(VibrationPatternUtils.EXTRA_VIBRATION_PATTERN, new long[0]);
            }
            new SubSettingLauncher(mContext)
                    .setDestination(VibrationPatternSelectFragment.class.getName())
                    .setTitleText("Edit vibration pattern")
                    .setArguments(args)
                    .setSourceMetricsCategory(0)
                    .setResultListener(mFragment, CODE)
                    .launch();
            return true;
        }
        return false;
    }

    @Override
    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == CODE && resultCode == android.app.Activity.RESULT_OK && data != null) {
            long[] newPattern = data.getLongArrayExtra(
                    VibrationPatternUtils.EXTRA_VIBRATION_PATTERN); // return empty array for cleared pattern
            if (newPattern != null && mChannel != null) {
                mChannel.setVibrationPattern(newPattern);
                mChannel.enableVibration(true);
                mBackend.updateChannel(mAppRow.pkg, mAppRow.uid, mChannel);
                mDependentFieldListener.onFieldValueChanged();
                return true;
            }
        }
    return false;
    }
}
