package com.smartfuel.ui.blue;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;
import org.apache.commons.validator.routines.EmailValidator;

public class BlueEmailEntryFragment extends Fragment {

    private static final String TAG = "EmailEntryFragment";
    private static final long TIMEOUT_MS = 60000L; // 60 seconds
    private static final int PROGRESS_UPDATE_INTERVAL_MS = 100;

    private final int tintColor;
    private final OnEmailSubmitListener listener;

    private EditText emailInput;
    private ProgressBar inactivityProgressBar;
    private Handler handler;
    private long startTimeMs;
    private boolean submitted = false;

    public BlueEmailEntryFragment(int tintColor, OnEmailSubmitListener listener) {
        this.tintColor = tintColor;
        this.listener = listener;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_email_entry, container, false);

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        txtTitle.setTextColor(tintColor);

        emailInput = view.findViewById(R.id.emailInput);
        // Hide device keyboard
        emailInput.setInputType(android.text.InputType.TYPE_NULL);
        emailInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                resetTimeout();
                // Hide device keyboard if it appears
                hideKeyboard(v);
            }
        });

        inactivityProgressBar = view.findViewById(R.id.inactivityProgressBar);
        if (inactivityProgressBar != null) {
            inactivityProgressBar.setMax(100);
            inactivityProgressBar.setProgress(100);
        }

        // Setup keyboard dynamically
        setupKeyboardDynamically(view);

        BlueButton1 btnSubmit = view.findViewById(R.id.btnSubmit);
        btnSubmit.setBackgroundColor(tintColor);
        btnSubmit.setOnClickListener(v -> onSubmitClicked());

        BlueButton1 btnCancel = view.findViewById(R.id.btnCancel);
        btnCancel.setBackgroundColor(tintColor);
        btnCancel.setOnClickListener(v -> onCancelClicked());

        BlueButton1 btnBackspace = view.findViewById(R.id.btnBackspace);
        btnBackspace.setBackgroundColor(tintColor);
        btnBackspace.setOnClickListener(v -> deleteCharacter());

        BlueButton1 btnClear = view.findViewById(R.id.btnClear);
        btnClear.setBackgroundColor(tintColor);
        btnClear.setOnClickListener(v -> clearAll());

        handler = new Handler(Looper.getMainLooper());
        startTimeMs = System.currentTimeMillis();
        startTimeoutTimer();

        return view;
    }

    private void setupKeyboardDynamically(View view) {
        try {
            android.widget.LinearLayout keyboardContainer = view.findViewById(R.id.keyboardContainer);
            if (keyboardContainer == null) return;

            // Row 1: QWERTY
            addKeyboardRow(keyboardContainer, new String[]{"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"}, 1f);

            // Row 2: ASDFGHJKL
            addKeyboardRow(keyboardContainer, new String[]{"A", "S", "D", "F", "G", "H", "J", "K", "L"}, 1f);

            // Row 3: ZXCVBNM .com
            addKeyboardRow(keyboardContainer, new String[]{"Z", "X", "C", "V", "B", "N", "M", ".com"}, 1f);

            // Row 4: Numbers and symbols
            addKeyboardRow(keyboardContainer, new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "@", ".", "-", "_"}, 1f);

        } catch (Throwable e) {
            Log.e(TAG, "Error setting up keyboard", e);
        }
    }

    private void addKeyboardRow(android.widget.LinearLayout container, String[] keys, float weight) {
        try {
            android.widget.LinearLayout rowLayout = new android.widget.LinearLayout(getContext());
            rowLayout.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            android.widget.LinearLayout.LayoutParams rowParams = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                100);
            rowParams.setMargins(0, 2, 0, 2);
            rowLayout.setLayoutParams(rowParams);
            rowLayout.setWeightSum(keys.length);

            for (String key : keys) {
                com.smartfuel.ui.blue.components.BlueButton3 btn =
                    new com.smartfuel.ui.blue.components.BlueButton3(getContext());
                btn.setText(key);
                btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                btn.setTypeface(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.NORMAL);
                android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                    0, 100, 1f);
                params.setMargins(2, 0, 2, 0);
                btn.setLayoutParams(params);
                btn.setOnClickListener(v -> {
                    if (".com".equals(key)) {
                        appendCharacter(".com");
                    } else {
                        appendCharacter(key.toLowerCase());
                    }
                });
                rowLayout.addView(btn);
            }
            container.addView(rowLayout);
        } catch (Throwable e) {
            Log.e(TAG, "Error adding keyboard row", e);
        }
    }

    private void hideKeyboard(View view) {
        try {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {}
    }

    private void startTimeoutTimer() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (submitted) return;

                long elapsedMs = System.currentTimeMillis() - startTimeMs;
                if (elapsedMs >= TIMEOUT_MS) {
                    Log.i(TAG, "Email entry timeout – receipt not sent");
                    onTimeout();
                    return;
                }

                int progressPercent = (int) ((TIMEOUT_MS - elapsedMs) * 100 / TIMEOUT_MS);
                updateInactivityProgress(progressPercent);
                handler.postDelayed(this, PROGRESS_UPDATE_INTERVAL_MS);
            }
        });
    }

    private void resetTimeout() {
        startTimeMs = System.currentTimeMillis();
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

    private void onSubmitClicked() {
        try {
            String email = emailInput.getText().toString().trim();
            if (email.isEmpty()) {
                showError("Email address is required");
                return;
            }
            if (!EmailValidator.getInstance().isValid(email)) {
                showError("Invalid email address");
                return;
            }
            submitted = true;
            handler.removeCallbacksAndMessages(null);
            if (listener != null) {
                listener.onEmailSubmitted(email);
            }
        } catch (Throwable e) {
            Log.e(TAG, "Error in onSubmitClicked", e);
            showError("Error processing email");
        }
    }

    public void onEmailSendingFailed(String errorMessage) {
        try {
            Log.e(TAG, "Email sending failed: " + errorMessage);
            submitted = false;
            // Show error message
            showError("Email failed: " + errorMessage + ". Please try again or select another option.");
            // Reset timeout for retry
            resetTimeout();
            startTimeoutTimer();
        } catch (Throwable e) {
            Log.e(TAG, "Error in onEmailSendingFailed", e);
        }
    }

    private void onCancelClicked() {
        try {
            submitted = true;
            handler.removeCallbacksAndMessages(null);
            if (listener != null) {
                listener.onEmailCancelled();
            }
        } catch (Throwable e) {
            Log.e(TAG, "Error in onCancelClicked", e);
        }
    }

    private void onTimeout() {
        try {
            submitted = true;
            if (listener != null) {
                listener.onEmailTimeout();
            }
        } catch (Throwable e) {
            Log.e(TAG, "Error in onTimeout", e);
        }
    }

    private void showError(String message) {
        try {
            Log.w(TAG, message);
            // Show error in a toast or similar
            if (getContext() != null) {
                android.widget.Toast.makeText(getContext(), message, android.widget.Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {}
    }

    public void appendCharacter(String character) {
        try {
            if (emailInput != null && !submitted) {
                String current = emailInput.getText().toString();
                emailInput.setText(current + character);
                emailInput.setSelection(emailInput.getText().length());
                resetTimeout();
            }
        } catch (Throwable ignored) {}
    }

    public void deleteCharacter() {
        try {
            if (emailInput != null && !submitted) {
                String current = emailInput.getText().toString();
                if (current.length() > 0) {
                    emailInput.setText(current.substring(0, current.length() - 1));
                    emailInput.setSelection(emailInput.getText().length());
                    resetTimeout();
                }
            }
        } catch (Throwable ignored) {}
    }

    public void clearAll() {
        try {
            if (emailInput != null && !submitted) {
                emailInput.setText("");
                resetTimeout();
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (handler != null) handler.removeCallbacksAndMessages(null);
    }

    public interface OnEmailSubmitListener {
        void onEmailSubmitted(String email);
        void onEmailCancelled();
        void onEmailTimeout();
    }
}

