package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.service.logger.Log;
import com.smartfuel.ui.blue.components.BlueButton1;

/**
 * Manual account number entry screen with on-screen numeric keypad
 * and a 60-second inactivity timeout (with progress bar).
 */
public class BlueAccountManualFragment extends Fragment {

    public interface OnAccountManualListener {
        void onAccountEntered(String accountNumber);
        void onAccountEntryCancelled();
        void onAccountEntryTimeout();
    }

    private static final long INACTIVITY_TIMEOUT_MS = 60000L;
    private static final long INACTIVITY_UPDATE_INTERVAL_MS = 1000L;

    private final int tintColor;
    private final OnAccountManualListener listener;

    private TextView txtInput;
    private BlueButton1 btnOk;
    private BlueButton1 btnCancel;
    private ProgressBar inactivityProgressBar;

    private final StringBuilder buffer = new StringBuilder();

    private final Handler inactivityHandler = new Handler(Looper.getMainLooper());
    private long lastActivityAt = 0L;
    private boolean inactivityActive = false;

    private final Runnable inactivityRunnable = new Runnable() {
        @Override
        public void run() {
            if (!inactivityActive) {
                return;
            }
            long idle = SystemClock.uptimeMillis() - lastActivityAt;
            long remaining = INACTIVITY_TIMEOUT_MS - idle;
            if (remaining <= 0) {
                remaining = 0;
                updateInactivityProgress(0);
                inactivityActive = false;
                if (listener != null) {
                    listener.onAccountEntryTimeout();
                }
                return;
            }
            int percent = (int) ((remaining * 100L) / INACTIVITY_TIMEOUT_MS);
            updateInactivityProgress(percent);
            inactivityHandler.postDelayed(this, INACTIVITY_UPDATE_INTERVAL_MS);
        }
    };

    public BlueAccountManualFragment(int tintColor, OnAccountManualListener listener) {
        this.tintColor = tintColor;
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_account_manual, container, false);

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        txtInput = view.findViewById(R.id.txtInput);
        btnOk = view.findViewById(R.id.btnOk);
        btnCancel = view.findViewById(R.id.btnCancel);
        inactivityProgressBar = view.findViewById(R.id.inactivityProgressBar);

        if (txtTitle != null) {
            txtTitle.setTextColor(tintColor);
        }
        if (btnOk != null) {
            btnOk.setBackgroundColor(tintColor);
        }
        if (btnCancel != null) {
            btnCancel.setBackgroundColor(tintColor);
        }

        setupKeypad(view);

        if (btnOk != null) {
            btnOk.setOnClickListener(v -> {
                if (buffer.length() > 0 && listener != null) {
                    stopInactivityTimer();
                    listener.onAccountEntered(buffer.toString());
                }
            });
            btnOk.setEnabled(false);
        }

        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> {
                stopInactivityTimer();
                if (listener != null) {
                    listener.onAccountEntryCancelled();
                }
            });
        }

        resetInput();
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        inactivityHandler.removeCallbacksAndMessages(null);
        inactivityActive = false;
    }

    public void startManualEntry() {
        startInactivityTimer();
    }

    private void setupKeypad(View root) {
        int[] digitIds = {R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4,
                R.id.btn5, R.id.btn6, R.id.btn7, R.id.btn8, R.id.btn9};

        View.OnClickListener digitClick = v -> {
            if (!(v instanceof TextView)) return;
            CharSequence text = ((TextView) v).getText();
            if (text == null || text.length() == 0) return;
            char c = text.charAt(0);
            if (!Character.isDigit(c)) return;
            appendDigit(c);
        };

        for (int id : digitIds) {
            View v = root.findViewById(id);
            if (v != null) {
                v.setOnClickListener(digitClick);
            }
        }

        View backspace = root.findViewById(R.id.btnBackspace);
        if (backspace != null) {
            backspace.setOnClickListener(v -> removeLastDigit());
        }
    }

    private void resetInput() {
        buffer.setLength(0);
        updateDisplay();
        if (btnOk != null) {
            btnOk.setEnabled(false);
        }
        lastActivityAt = SystemClock.uptimeMillis();
    }

    private void appendDigit(char c) {
        if (buffer.length() >= 20) {
            return;
        }
        buffer.append(c);
        lastActivityAt = SystemClock.uptimeMillis();
        updateDisplay();
        if (btnOk != null) {
            btnOk.setEnabled(buffer.length() > 0);
        }
    }

    private void removeLastDigit() {
        if (buffer.length() == 0) {
            return;
        }
        buffer.deleteCharAt(buffer.length() - 1);
        lastActivityAt = SystemClock.uptimeMillis();
        updateDisplay();
        if (btnOk != null) {
            btnOk.setEnabled(buffer.length() > 0);
        }
    }

    private void updateDisplay() {
        if (txtInput != null) {
            txtInput.setText(buffer.toString());
        }
    }

    private void startInactivityTimer() {
        inactivityActive = true;
        lastActivityAt = SystemClock.uptimeMillis();
        updateInactivityProgress(100);
        inactivityHandler.removeCallbacksAndMessages(null);
        inactivityHandler.postDelayed(inactivityRunnable, INACTIVITY_UPDATE_INTERVAL_MS);
    }

    private void stopInactivityTimer() {
        inactivityActive = false;
        inactivityHandler.removeCallbacksAndMessages(null);
    }

    private void updateInactivityProgress(int percent) {
        if (inactivityProgressBar != null) {
            inactivityProgressBar.setProgress(percent);
        }
    }
}
