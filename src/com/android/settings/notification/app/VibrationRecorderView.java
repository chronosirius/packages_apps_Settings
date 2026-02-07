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

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

public class VibrationRecorderView extends View {
    private static final int BASE_RADIUS_DP = 48;
    private static final int MAX_RADIUS_DP = 96;
    private static final int ANIMATION_DURATION = 150;
    
    private Paint mCirclePaint;
    private Paint mRipplePaint;
    private float mCurrentRadius;
    private float mBaseRadius;
    private float mMaxRadius;
    // Add these variables to your class members
    private Paint mWaveformPaint;
    private static final int WAVEFORM_HEIGHT_DP = 64;
    private ValueAnimator mAnimator;
    private Vibrator mVibrator;
    
    private List<Long> mRecordedTaps;
    private long mLastTapTime;
    private VibrationRecordListener mListener;
    private boolean mIsVibrating = false;

    private final Runnable mRedrawRunnable = new Runnable() {
        @Override
        public void run() {
            if (mIsVibrating) {
                invalidate();
                postDelayed(this, 16); // ~60fps
            }
        }
    };

    public interface VibrationRecordListener {
        void onPatternRecorded(List<Long> pattern);
    }

    public VibrationRecorderView(Context context) {
        this(context, null);
    }

    public VibrationRecorderView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public VibrationRecorderView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        mBaseRadius = BASE_RADIUS_DP * density;
        mMaxRadius = MAX_RADIUS_DP * density;
        mCurrentRadius = mBaseRadius;

        int primaryColor = MaterialColors.getColor(this, 
                com.google.android.material.R.attr.colorPrimary);
        
        mCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mCirclePaint.setColor(primaryColor);
        mCirclePaint.setStyle(Paint.Style.FILL);

        mRipplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mRipplePaint.setColor(primaryColor);
        mRipplePaint.setStyle(Paint.Style.STROKE);
        mRipplePaint.setStrokeWidth(4 * density);
        mRipplePaint.setAlpha(100);

        mWaveformPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mWaveformPaint.setColor(primaryColor);
        mWaveformPaint.setStrokeWidth(8 * density);
        mWaveformPaint.setStrokeCap(Paint.Cap.ROUND);

        mVibrator = context.getSystemService(Vibrator.class);
        mRecordedTaps = new ArrayList<>();
        mLastTapTime = 0;
    }

    public void setVibrationRecordListener(VibrationRecordListener listener) {
        mListener = listener;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        
        int centerX = getWidth() / 2;
        int centerY = getHeight() / 2;
        
        // Draw main circle
        canvas.drawCircle(centerX, centerY, mCurrentRadius, mCirclePaint);

        drawWaveform(canvas);
    }

    private void drawWaveform(Canvas canvas) {
        if (mRecordedTaps.isEmpty()) return;

        float xOffset = getWidth() - 50; // Start drawing from the right
        float yBase = getHeight() - 100; // Position near the bottom
        float scale = 0.2f; // Adjust this to change how "fast" the wave moves

        // We iterate backwards to show the most recent taps on the right
        for (int i = mRecordedTaps.size() - 1; i >= 0; i--) {
            long duration = mRecordedTaps.get(i);
            
            // If it's the current segment being recorded, update its duration live
            if (i == mRecordedTaps.size() - 1 && mIsVibrating) {
                duration = System.currentTimeMillis() - mLastTapTime;
            }

            float segmentWidth = duration * scale;
            
            // Only draw a line if it's an "ON" segment (odd index)
            if (i % 2 != 0) {
                canvas.drawLine(
                    xOffset - segmentWidth, yBase - 30, 
                    xOffset, yBase - 30, 
                    mWaveformPaint
                );
            }
            
            xOffset -= segmentWidth;
            
            // Stop drawing if we go off-screen to the left
            if (xOffset < 0) break;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                onTapStart();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                onTapEnd();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void onTapStart() {
        long currentTime = System.currentTimeMillis();
        
        if (mLastTapTime == 0) {
            // First tap
            mRecordedTaps.clear();
            mRecordedTaps.add(0L); // Initial delay
        } else {
            // Calculate delay since last tap
            long delay = currentTime - mLastTapTime;
            mRecordedTaps.add(delay);
        }
        
        // Add vibration duration (will be updated on release)
        mRecordedTaps.add(0L);
        mLastTapTime = currentTime;
        
        animateExpand();
        Log.d("VibrationRec", "Starting vibration on tap " + mVibrator.toString());
        if (!mIsVibrating) {
            mVibrator.vibrate(VibrationEffect.createOneShot(18000, VibrationEffect.DEFAULT_AMPLITUDE)); 
            mIsVibrating = true;
        }
        post(mRedrawRunnable);
    }

    private void onTapEnd() {
        long stopTime = System.currentTimeMillis();
        long duration = stopTime - mLastTapTime;
        Log.d("VibrationRec", "Stopping vibration on tap " + mVibrator.toString());
        mVibrator.cancel();
        mVibrator.cancel(); // what if...
        // Safety: Post a delayed cancel to catch any "late" vibration starts
        postDelayed(() -> {
            mVibrator.cancel();
            Log.d("VibrationRec", "stop 1 " + mVibrator.toString());
        }, 50);
        postDelayed(() -> {
            mVibrator.cancel();
            Log.d("VibrationRec", "stop 2 " + mVibrator.toString());
        }, 100);
        postDelayed(() -> {
            mIsVibrating = false;
            Log.d("VibrationRec", "re-enabling vibe");
        }, 300);
        // Update the last vibration duration
        if (!mRecordedTaps.isEmpty()) {
            mRecordedTaps.set(mRecordedTaps.size() - 1, Math.max(50, duration));
        }

        mLastTapTime = stopTime; // the delay should be from the time I STOPPED holding it, not started
        
        animateContract();
        
        if (mListener != null) {
            mListener.onPatternRecorded(new ArrayList<>(mRecordedTaps));
        }
    }

    private void animateExpand() {
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        
        mAnimator = ValueAnimator.ofFloat(mCurrentRadius, mMaxRadius);
        mAnimator.setDuration(ANIMATION_DURATION);
        mAnimator.setInterpolator(new DecelerateInterpolator());
        mAnimator.addUpdateListener(animation -> {
            mCurrentRadius = (float) animation.getAnimatedValue();
            invalidate();
        });
        mAnimator.start();
    }

    private void animateContract() {
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        
        mAnimator = ValueAnimator.ofFloat(mCurrentRadius, mBaseRadius);
        mAnimator.setDuration(ANIMATION_DURATION);
        mAnimator.setInterpolator(new DecelerateInterpolator());
        mAnimator.addUpdateListener(animation -> {
            mCurrentRadius = (float) animation.getAnimatedValue();
            invalidate();
        });
        mAnimator.start();
    }

    private void beginVibration() {
        if (mVibrator != null && mVibrator.hasVibrator()) {
            Log.d("VibrationRec", "Starting vibration");
            mVibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 1000, 0, 1000}, 0));
        }
    }

    private void stopVibration() {
        if (mVibrator != null) {
            Log.d("VibrationRec", "Stopping vibration");
            mVibrator.cancel();
        }
    }

    public void clearPattern() {
        mRecordedTaps.clear();
        mLastTapTime = 0;
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        mCurrentRadius = mBaseRadius;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = (int) (mMaxRadius * 2.5f);
        setMeasuredDimension(size, size);
    }

    
}