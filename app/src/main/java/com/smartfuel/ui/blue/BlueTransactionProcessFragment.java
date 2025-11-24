package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.utils.ImageDownloader;

public class BlueTransactionProcessFragment extends Fragment {

    private final int tintColor;
    private final String logoURL;

    private TextView txtProcessing;
    private TextView txtPleaseWait;
    private ProgressBar inactivityProgressBar;
    private Button cancelBtn;
    private Button manualEntryBtn;

    private int dotCount = 0;
    private String baseText = "Processing transaction";
    private boolean animate = true;

    private Handler handler;

    private ImageDownloader imageDownloader;

    // If a message arrives before views are created, hold it and apply onCreateView
    private String pendingMessage = null;
    // Track desired manual-entry state even before views are created
    private boolean manualEntryEnabled = false;

    public BlueTransactionProcessFragment(int tintColor, String logoURL) {
        this.tintColor = tintColor;
        this.logoURL = logoURL;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_transaction_process, container, false);

        imageDownloader = new ImageDownloader(getContext());

        ((CardView)view.findViewById(R.id.cardInfo)).setCardBackgroundColor(tintColor);

        if(!logoURL.isEmpty()) {
            ImageView logo = view.findViewById(R.id.logo);
            imageDownloader.loadImage(logoURL, bitmap -> {
                if (bitmap != null) {
                    logo.setImageBitmap(bitmap);
                }
            });
        }

        txtProcessing = view.findViewById(R.id.txtProcessing);
        txtPleaseWait = view.findViewById(R.id.txtPleaseWait);
        inactivityProgressBar = view.findViewById(R.id.inactivityProgressBar);
        if (inactivityProgressBar != null) {
            inactivityProgressBar.setMax(100);
            inactivityProgressBar.setProgress(100);
        }

        cancelBtn = view.findViewById(R.id.cancelBtn);
        if (cancelBtn != null) {
            cancelBtn.setOnClickListener(v -> {
                if (getActivity() instanceof BlueTransactionActivity) {
                    ((BlueTransactionActivity) getActivity()).onProcessingCancelRequested();
                }
            });
        }

        manualEntryBtn = view.findViewById(R.id.manualEntryBtn);
        if (manualEntryBtn != null) {
            manualEntryBtn.setOnClickListener(v -> {
                if (getActivity() instanceof BlueTransactionActivity) {
                    ((BlueTransactionActivity) getActivity()).onManualAccountEntryRequested();
                }
            });
            // Apply any pending manual-entry visibility state now that the view exists
            setManualEntryEnabled(manualEntryEnabled);
        }

        handler = new Handler();

        // If we already have a message (e.g., set before view created), apply it now and skip animation
        if (pendingMessage != null && pendingMessage.trim().length() > 0) {
            animate = false;
            if (txtProcessing != null) txtProcessing.setText(pendingMessage);
            if (txtPleaseWait != null) txtPleaseWait.setVisibility(View.GONE);
        } else {
            startDotAnimation();
        }
        return view;
    }

    private void startDotAnimation() {
        if (!animate) return;
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!animate) return; // stop if a prompt took over
                StringBuilder dots = new StringBuilder();
                for (int i = 0; i < dotCount; i++) {
                    dots.append(".");
                }

                txtProcessing.setText(baseText + dots);

                dotCount++;
                if (dotCount > 3) {
                    dotCount = 0;
                }

                handler.postDelayed(this, 500);
            }
        }, 500);

    }


    public void setDisplayMessage(String message) {
        try {
            // Only override animation/text when message is non-empty. Empty => keep current display.
            if (message != null && message.trim().length() > 0) {
                animate = false;
                if (handler != null) handler.removeCallbacksAndMessages(null);
                if (txtProcessing != null) {
                    txtProcessing.setText(message);
                    if (txtPleaseWait != null) txtPleaseWait.setVisibility(View.GONE);
                } else {
                    // View not created yet; apply onCreateView
                    pendingMessage = message;
                }
            }
        } catch (Throwable ignored) {}
    }

    public void updateInactivityProgress(int percent) {
        try {
            if (inactivityProgressBar != null) {
                int clamped = Math.max(0, Math.min(100, percent));
                inactivityProgressBar.setProgress(clamped);
                // Visually dim the bar as it approaches timeout
                float alpha = (clamped / 100f) * 0.6f + 0.4f; // 100% -> 1.0, 0% -> 0.4
                inactivityProgressBar.setAlpha(alpha);
            }
        } catch (Throwable ignored) {}
    }

    public void setCancelEnabled(boolean enabled) {
        try {
            if (cancelBtn != null) {
                cancelBtn.setEnabled(enabled);
                cancelBtn.setAlpha(enabled ? 1f : 0.5f);
            }
        } catch (Throwable ignored) {}
    }

    public void setManualEntryEnabled(boolean enabled) {
        manualEntryEnabled = enabled;
        try {
            if (manualEntryBtn != null) {
                manualEntryBtn.setVisibility(enabled ? View.VISIBLE : View.GONE);
                manualEntryBtn.setEnabled(enabled);
                manualEntryBtn.setAlpha(enabled ? 1f : 0.5f);
            }
        } catch (Throwable ignored) {}
    }


    @Override
    public void onDestroy() {
        super.onDestroy();
        if (handler != null) handler.removeCallbacksAndMessages(null);
    }
}