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

import android.app.settings.SettingsEnums;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.Objects;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.R;
import com.android.settings.core.InstrumentedFragment;

import java.util.ArrayList;
import java.util.List;

import android.widget.Button;

public class VibrationPatternRecorderFragment extends InstrumentedFragment {
    private VibrationRecorderView mRecorderView;
    private Button mPreviewButton;
    private Button mSaveButton;
    private Button mClearButton;
    //private Button mDefaultButton;
    private TextView mCurrentPatternText;

    private Vibrator mVibrator;
    private List<Long> mRecordedPattern;
    

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mVibrator = getContext().getSystemService(Vibrator.class);
        mRecordedPattern = new ArrayList<>();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.vibration_pattern_editor, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        mRecorderView = view.findViewById(R.id.vibration_recorder);
        mPreviewButton = view.findViewById(R.id.preview_button);
        mSaveButton = view.findViewById(R.id.save_button);
        mClearButton = view.findViewById(R.id.clear_button);
        //mDefaultButton = view.findViewById(R.id.reset_default_button);
        mCurrentPatternText = view.findViewById(R.id.current_pattern_text);


        mRecorderView.setVibrationRecordListener(pattern -> {
            mRecordedPattern = pattern;
            updateButtonStates();
        });

        mPreviewButton.setOnClickListener(v -> previewPattern());
        mSaveButton.setOnClickListener(v -> savePattern());
        mClearButton.setOnClickListener(v -> clearPattern());
        //mDefaultButton.setOnClickListener(v -> resetToDefault());
        if (mRecordedPattern != null && !mRecordedPattern.isEmpty()) {
            mCurrentPatternText.setText("Current Pattern: " + VibrationPatternPreferenceController.formatVibrationPattern(mRecordedPattern.stream().mapToLong(Long::longValue).toArray(), false));
        }

        updateButtonStates();
    }

    private void updateButtonStates() {
        boolean hasPattern = mRecordedPattern != null && !mRecordedPattern.isEmpty();
        mPreviewButton.setEnabled(hasPattern);
        mSaveButton.setEnabled(hasPattern);
        mClearButton.setEnabled(hasPattern);
    }

    private void previewPattern() {
        if (mRecordedPattern == null || mRecordedPattern.isEmpty() || mVibrator == null) {
            return;
        }

        long[] pattern = new long[mRecordedPattern.size()];
        for (int i = 0; i < mRecordedPattern.size(); i++) {
            pattern[i] = mRecordedPattern.get(i);
        }

        VibrationEffect effect = VibrationEffect.createWaveform(pattern, -1);
        mVibrator.vibrate(effect);
    }

    private void savePattern() {
        if (mRecordedPattern == null || mRecordedPattern.isEmpty()) {
            return;
        }
        // TODO: Save pattern to channel
        Intent result = new Intent();
        long[] patternArray = new long[mRecordedPattern.size()];
        result.putExtra(VibrationPatternUtils.EXTRA_VIBRATION_PATTERN, mRecordedPattern.stream().mapToLong(Long::longValue).toArray());
        getActivity().setResult(Activity.RESULT_OK, result);
        getActivity().finish();
    }

    private void clearPattern() {
        mRecordedPattern.clear();
        mRecorderView.clearPattern();
        updateButtonStates();
    }

    // private void resetToDefault() {
    //     mRecordedPattern.clear();
    //     mRecorderView.clearPattern();
    //     Intent result = new Intent();
    //     result.putExtra(VibrationPatternPreferenceController.EXTRA_VIBRATION_PATTERN, new long[0]); // Indicate cleared pattern
    //     getActivity().setResult(Activity.RESULT_OK, result);
    //     getActivity().finish();
    // }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.NOTIFICATION_TOPIC_NOTIFICATION;
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mVibrator != null) {
            mVibrator.cancel();
        }
    }

    @Override
    public void onDestroy() {
        // This is the "Nuclear Option"
        Vibrator v = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null) {
            v.cancel();
        }
        super.onDestroy();
    }
}