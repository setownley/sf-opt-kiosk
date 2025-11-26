package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;

public class BlueReceiptDeliveryPromptFragment extends Fragment {

    private static final String TAG = "ReceiptDeliveryPrompt";
    private static final long TIMEOUT_MS = 10000L; // 10 seconds
    private static final int PROGRESS_UPDATE_INTERVAL_MS = 100;

    private final int tintColor;
    private final OnSelectionListener listener;

    private ProgressBar inactivityProgressBar;
    private Handler handler;
    private long startTimeMs;
    private boolean selectionMade = false;

    public enum ReceiptDeliveryOption {
        EMAIL, PRINT, NONE
    }

    public BlueReceiptDeliveryPromptFragment(int tintColor, OnSelectionListener listener) {
        this.tintColor = tintColor;
        this.listener = listener;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_receipt_delivery_prompt, container, false);

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        txtTitle.setTextColor(tintColor);

        inactivityProgressBar = view.findViewById(R.id.inactivityProgressBar);
        if (inactivityProgressBar != null) {
            inactivityProgressBar.setMax(100);
            inactivityProgressBar.setProgress(100);
        }

        BlueButton1 btnEmail = view.findViewById(R.id.btnEmail);
        btnEmail.setBackgroundColor(tintColor);
        btnEmail.setOnClickListener(v -> onOptionSelected(ReceiptDeliveryOption.EMAIL));

        // TEMPORARILY DISABLED: Print receipt functionality (2025-11-26)
        // Will be re-enabled in future release
        BlueButton1 btnPrint = view.findViewById(R.id.btnPrint);
        btnPrint.setVisibility(View.GONE);  // Hide Print button temporarily
        /*
        btnPrint.setBackgroundColor(tintColor);
        btnPrint.setOnClickListener(v -> onOptionSelected(ReceiptDeliveryOption.PRINT));
        */

        BlueButton1 btnNone = view.findViewById(R.id.btnNone);
        btnNone.setBackgroundColor(tintColor);
        btnNone.setOnClickListener(v -> onOptionSelected(ReceiptDeliveryOption.NONE));

        handler = new Handler();
        startTimeMs = System.currentTimeMillis();
        startTimeoutTimer();

        return view;
    }

    private void startTimeoutTimer() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (selectionMade) return;

                long elapsedMs = System.currentTimeMillis() - startTimeMs;
                if (elapsedMs >= TIMEOUT_MS) {
                    Log.i(TAG, "Receipt delivery preference timeout – defaulted to None");
                    onOptionSelected(ReceiptDeliveryOption.NONE);
                    return;
                }

                int progressPercent = (int) ((TIMEOUT_MS - elapsedMs) * 100 / TIMEOUT_MS);
                updateInactivityProgress(progressPercent);
                handler.postDelayed(this, PROGRESS_UPDATE_INTERVAL_MS);
            }
        });
    }

    private void updateInactivityProgress(int percent) {
        try {
            if (inactivityProgressBar != null) {
                int clamped = Math.max(0, Math.min(100, percent));
                inactivityProgressBar.setProgress(clamped);
                float alpha = (clamped / 100f) * 0.6f + 0.4f;
                inactivityProgressBar.setAlpha(alpha);
            }
        } catch (Throwable ignored) {}
    }

    private void onOptionSelected(ReceiptDeliveryOption option) {
        if (selectionMade) return;
        selectionMade = true;
        handler.removeCallbacksAndMessages(null);

        if (listener != null) {
            listener.onReceiptDeliveryOptionSelected(option);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (handler != null) handler.removeCallbacksAndMessages(null);
    }

    public interface OnSelectionListener {
        void onReceiptDeliveryOptionSelected(ReceiptDeliveryOption option);
    }
}

