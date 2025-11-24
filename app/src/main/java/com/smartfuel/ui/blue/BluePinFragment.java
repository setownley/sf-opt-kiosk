package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ProgressBar;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;

public class BluePinFragment extends Fragment {

    public interface OnPinListener {
        void onPinEntered(String pin);
        void onPinCancelled();
        void onPinTimeout();
    }

    private final int tintColor;
    private final OnPinListener listener;

    private TextView txtInput;
    private TextView txtError;
    private BlueButton1 btnOk;
    private BlueButton1 btnCancel;
    private ProgressBar inactivityProgressBar;

    private final StringBuilder pinBuffer = new StringBuilder();

    private final long inactivityTimeoutMs = 60000L;
    private final long inactivityUpdateIntervalMs = 1000L;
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
            long remaining = inactivityTimeoutMs - idle;
            if (remaining <= 0) {
                remaining = 0;
                updateInactivityProgress(0);
                inactivityActive = false;
                if (listener != null) {
                    listener.onPinTimeout();
                }
                return;
            }
            int percent = (int) ((remaining * 100L) / inactivityTimeoutMs);
            updateInactivityProgress(percent);
            inactivityHandler.postDelayed(this, inactivityUpdateIntervalMs);
        }
    };

    public BluePinFragment(int tintColor, OnPinListener listener) {
        this.tintColor = tintColor;
        this.listener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_pin, container, false);

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        TextView txtInfo = view.findViewById(R.id.txtInfo);
        txtInput = view.findViewById(R.id.txtInput);
        txtError = view.findViewById(R.id.txtError);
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
                if (pinBuffer.length() == 4 && listener != null) {
                    stopInactivityTimer();
                    listener.onPinEntered(pinBuffer.toString());
                }
            });
        }

        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> {
                stopInactivityTimer();
                if (listener != null) {
                    listener.onPinCancelled();
                }
            });
        }

        resetPin();

        return view;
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

    public void startPinEntry() {
        startInactivityTimer();
    }

    private void resetPin() {
        pinBuffer.setLength(0);
        updatePinDisplay();
        hideError();
        if (btnOk != null) {
            btnOk.setEnabled(false);
        }
        lastActivityAt = SystemClock.uptimeMillis();
    }

    private void appendDigit(char c) {
        if (pinBuffer.length() >= 4) {
            return;
        }
        pinBuffer.append(c);
        lastActivityAt = SystemClock.uptimeMillis();
        updatePinDisplay();
        hideError();
        if (btnOk != null) {
            btnOk.setEnabled(pinBuffer.length() == 4);
        }
    }

    private void removeLastDigit() {
        if (pinBuffer.length() == 0) {
            return;
        }
        pinBuffer.deleteCharAt(pinBuffer.length() - 1);
        lastActivityAt = SystemClock.uptimeMillis();
        updatePinDisplay();
        hideError();
        if (btnOk != null) {
            btnOk.setEnabled(false);
        }
    }

    private void updatePinDisplay() {
        if (txtInput == null) return;
        int length = pinBuffer.length();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i < length) {
                sb.append('\u2022');
            } else {
                sb.append(' ');
            }
        }
        txtInput.setText(sb.toString());
    }

    public void showIncorrectPinError() {
        pinBuffer.setLength(0);
        updatePinDisplay();
        if (btnOk != null) {
            btnOk.setEnabled(false);
        }
        if (txtError != null) {
            txtError.setVisibility(View.VISIBLE);
        }
        lastActivityAt = SystemClock.uptimeMillis();
    }

    private void hideError() {
        if (txtError != null) {
            txtError.setVisibility(View.GONE);
        }
    }

    private void startInactivityTimer() {
        inactivityActive = true;
        lastActivityAt = SystemClock.uptimeMillis();
        updateInactivityProgress(100);
        inactivityHandler.removeCallbacksAndMessages(null);
        inactivityHandler.postDelayed(inactivityRunnable, inactivityUpdateIntervalMs);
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

