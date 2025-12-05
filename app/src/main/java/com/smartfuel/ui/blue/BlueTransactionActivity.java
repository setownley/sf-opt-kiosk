package com.smartfuel.ui.blue;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.smartfuel.R;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.logger.Log;
import com.smartfuel.service.models.forecourt.FuelPoint;
import com.smartfuel.service.models.forecourt.GradePrice;
import com.smartfuel.service.models.kiosk.response.AccountCardCapabilities;
import com.smartfuel.service.sqlite.models.RewardCardDiscount;
import com.smartfuel.ui.BaseActivity;
import com.smartfuel.ui.TransactionProcessActivity;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class BlueTransactionActivity extends BaseActivity implements IServiceEvents {

    private final String TAG = this.getClass().getSimpleName();

    BlueAppBarFragment appBarFragment;
    BlueStepIndicatorFragment stepsFragment;
    BluePumpSelectFragment pumpSelectFragment;
    BlueGradeSelectFragment gradeSelectFragment;

    BlueAmountFragment amountFragment;
    BluePreAuthFragment preAuthFragment;
    BluePaymentMethodFragment paymentMethodFragment;
    BlueTransactionProcessFragment transactionProcessFragment;
    BlueTransactionDeclinedFragment transactionDeclinedFragment;
    BlueVehicleFragment vehicleFragment;
    BlueOdometerFragment odometerFragment;
    BluePinFragment pinFragment;
    BlueTransactionSuccessFragment transactionSuccessFragment;
    BlueRewardCardPromptFragment rewardCardPromptFragment;
    BlueRewardCardFragment rewardCardFragment;
    BlueRewardDeclinedFragment rewardDeclinedFragment;
    BlueErrorMessageFragment errorMessageFragment;
    BlueReceiptDeliveryPromptFragment receiptDeliveryPromptFragment;
    BlueEmailEntryFragment emailEntryFragment;

    long timeOut = 15000L;
    long transactionTimeOut = 65000L;

    private GradePrice gradeSelected = null;

    private ArrayList<FuelPoint> fuelPoints;
    private FuelPoint pumpSelected = null;
    private String accountBarcode = null;

    private int amountSelected = 0;
    private String rewardText;

    protected long externalReference;
    protected String im30Reference;

    // Receipt delivery state
    private long currentTransactionNo = 0;
    private int currentPumpNo = 0;
    private String[] currentAuthorizedGrades = null;
	    // Pending receipt/email preference for the current kiosk session (before the
	    // Transaction record is created by the service after pre-auth approval).
	    // These values are captured on the Receipt/Email screens and reused on
	    // pre-auth retry, then persisted into the Transaction once pumpAuthorised
	    // is received. They must be cleared whenever the flow is cancelled back
	    // to the home screen.
	    private String pendingReceiptChoice = null;   // e.g. "Email", "None", "Print"
	    private String pendingReceiptEmail = null;
	    private boolean receiptCapturedForSession = false;
    private enum PaymentMode {
        TERMINAL,
        ACCOUNT_ONLY,
        BOTH
    }

    private enum ProcessingMode {
        NONE,
        ACCOUNT_SCAN,
        ACCOUNT_AUTH,
        DMG
    }

    private PaymentMode paymentMode = PaymentMode.TERMINAL;
    private volatile ProcessingMode processingMode = ProcessingMode.NONE;


    protected AccountCardCapabilities capabilities;

    protected String tintColor = "#1A588E";
    protected String logoUrl = "";
    protected String contact = "";

    private boolean accountScanActive = false;
    private final StringBuilder accountScanBuffer = new StringBuilder();

    protected boolean optQRCodeEnabled = false;
    private static final int BARCODE_TIMEOUT = 500;
    // Only allow preauth initialisation when explicitly triggered from the Amount or
    // payment-method screen (in BOTH mode).
    private volatile boolean userInitiatedPaymentStart = false;
    // Tracks if user explicitly chose Bank Card in BOTH mode payment-method screen.
    private volatile boolean userChoseBankCardFromPaymentMethod = false;

    // Track if a DMG card transaction is currently in progress (controls prompt mirroring/UI moves)
    private volatile boolean processingActive = false;

    // Keep-alive for processing screen while terminal is active (prevents kiosk timeout)
    private final long processingHeartbeatMs = 20000L; // 20s
    private final Handler processingHandler = new Handler(Looper.getMainLooper());
    private final Runnable processingHeartbeat = new Runnable() {
        @Override
        public void run() {
            if (!processingActive) return;
            try { Log.d(TAG, "UI heartbeat: processing active"); } catch (Throwable ignored) {}
            // no auto-abort timer while processing
            processingHandler.postDelayed(this, processingHeartbeatMs);
        }
    };

    // Absolute fail-safe to avoid indefinite wait if DMG/service goes silent (per spec: abort on network/timeout/unexpected error)
    private final long processingAbsoluteTimeoutMs = 300000L; // 5 minutes
    private final Handler processingAbsoluteHandler = new Handler(Looper.getMainLooper());
    private final Runnable processingAbsoluteTimeout = new Runnable() {
        @Override
        public void run() {
            if (!processingActive) return;
            try { Log.w(TAG, "Processing exceeded absolute fail-safe. Aborting per spec (Timeout/Network error)."); } catch (Throwable ignored) {}
            // Ensure processing UI is visible and show cancelling state
            try {
                Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
                if (current != transactionProcessFragment) {
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }
                suppressPromptWatch = true;
                if (transactionProcessFragment != null) {
                    transactionProcessFragment.setDisplayMessage("Cancelling on terminal...");
                }
            } catch (Throwable ignored) {}
            // Trigger Abort -> service will status poll up to 90s
            cancelTransaction(true);
        }
    };


    // Short sync-hold after service reports cancel/timeout to allow POI to visually clear
    private final long syncHoldMs = 25000L; // 25s grace window after service timeout/cancel
    // Track last display/input activity from POI to detect "quiet" periods
    private volatile long lastDmgActivityAt = 0L;
    private volatile long lastProcessingStartedAt = 0L;
    private volatile boolean localCancelIssued = false; // set when kiosk requests cancel
    private final long cancelQuietThresholdMs = 10000L; // 10s since last POI activity -> treat 'cancel' as timeout-like
    private volatile boolean suppressPromptWatch = false; // do not overwrite UI when we're explicitly showing Cancelling
    private volatile boolean syncHoldActive = false; // true when we're in the post-timeout cancelling hold
    private final long longRunTimeoutLikeMs = 60000L; // after ~60s, a Cancel is likely a timeout
    // Flag to indicate terminal transaction is complete (pre-auth approved) - stop 60s watchdog
    private volatile boolean terminalTransactionComplete = false;


    private final long promptQuietMs = 7000L; // 7s of silence -> show awaiting message
    private final Handler promptWatchHandler = new Handler(Looper.getMainLooper());
    private final Runnable promptWatch = new Runnable() {
        @Override
        public void run() {
            if (!processingActive || suppressPromptWatch) return;
            long idle = SystemClock.uptimeMillis() - lastDmgActivityAt;
            if (idle >= promptQuietMs) {
                try {
                    if (transactionProcessFragment != null) {
                        transactionProcessFragment.setDisplayMessage("Awaiting terminal response...");
                    }
                } catch (Throwable ignored) {}
            }
            // keep watching while processing is active
            promptWatchHandler.postDelayed(this, promptQuietMs);
        }
    };

    private final Handler syncHoldHandler = new Handler(Looper.getMainLooper());

    // 60s of no DMG display activity while processing -> treat as inactivity timeout and cancel via Abort
    private final long terminalInactivityTimeoutMs = 60000L;
    private final Handler terminalInactivityHandler = new Handler(Looper.getMainLooper());
    private final Runnable terminalInactivityTimeout = new Runnable() {
        @Override
        public void run() {
            if (!processingActive || localCancelIssued) {
                return;
            }
            long idle = SystemClock.uptimeMillis() - lastDmgActivityAt;
            if (idle < terminalInactivityTimeoutMs) {
                try { Log.d(TAG, "Terminal inactivity watchdog fired but idle=" + idle + " < " + terminalInactivityTimeoutMs + ", re-arming"); } catch (Throwable ignored) {}
                scheduleTerminalInactivityWatch();
                return;
            }
            try {
                Log.w(TAG, "Terminal inactive for " + idle + " ms during DMG processing - issuing cancel.");
            } catch (Throwable ignored) {}
            try {
                Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
                if (current != transactionProcessFragment) {
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }
                if (transactionProcessFragment != null) {
                    suppressPromptWatch = true;
                    // Inactivity path -> Abort + TransactionStatus error handling; reflect spec/demo UI
                    transactionProcessFragment.setDisplayMessage("Checking transaction status...");
                    transactionProcessFragment.setCancelEnabled(false);
                    transactionProcessFragment.updateInactivityProgress(0);
                }
            } catch (Throwable ignored) {}
            try {
                // Do not mark as localCancelIssued; treat as inactivity timeout, not explicit user cancel
                getService().cancelCardTransaction(getPumpNo(), "User Cancelled");
            } catch (InterruptedException e) {
                Log.e(TAG, e);
            }
        }
    };

    private final Handler inactivityProgressUiHandler = new Handler(Looper.getMainLooper());
    private final long inactivityProgressUpdateIntervalMs = 1000L;
    private final Runnable inactivityProgressUpdater = new Runnable() {
        @Override
        public void run() {
            if (!processingActive) {
                inactivityProgressUiHandler.removeCallbacksAndMessages(null);
                return;
            }
            long idle = SystemClock.uptimeMillis() - lastDmgActivityAt;
            long remaining = terminalInactivityTimeoutMs - idle;
            if (remaining < 0) remaining = 0;
            int percent = (int) ((remaining * 100L) / terminalInactivityTimeoutMs);
            if (transactionProcessFragment != null) {
                transactionProcessFragment.updateInactivityProgress(percent);
            }
            if (processingActive && remaining > 0) {
                inactivityProgressUiHandler.postDelayed(this, inactivityProgressUpdateIntervalMs);
            }
        }
    };

    private void scheduleTerminalInactivityWatch() {
        terminalInactivityHandler.removeCallbacksAndMessages(null);
        if (!processingActive) {
            return;
        }
        // Don't re-arm watchdog if terminal transaction is complete (pre-auth approved)
        if (terminalTransactionComplete) {
            try { Log.d(TAG, "Terminal inactivity watchdog NOT armed - terminal transaction complete"); } catch (Throwable ignored) {}
            return;
        }
        try { Log.d(TAG, "Arming terminal inactivity watchdog (timeout=" + terminalInactivityTimeoutMs + "ms)"); } catch (Throwable ignored) {}
        terminalInactivityHandler.postDelayed(terminalInactivityTimeout, terminalInactivityTimeoutMs);
    }

    private void startProcessingHeartbeat() {
        processingHandler.removeCallbacksAndMessages(null);
        processingHandler.postDelayed(processingHeartbeat, processingHeartbeatMs);
        // Quiet prompt watcher disabled per DMG spec: rely on DMG display updates only
        promptWatchHandler.removeCallbacksAndMessages(null);
    }

    private void stopProcessingHeartbeat() {
        processingHandler.removeCallbacksAndMessages(null);
        syncHoldHandler.removeCallbacksAndMessages(null);
        terminalInactivityHandler.removeCallbacksAndMessages(null);
        promptWatchHandler.removeCallbacksAndMessages(null);
        processingAbsoluteHandler.removeCallbacksAndMessages(null);
        inactivityProgressUiHandler.removeCallbacksAndMessages(null);
    }

    // 60s inactivity timer for account/white card scan using the same progress bar UI
    private final long accountScanTimeoutMs = 60000L;
    private final long accountScanProgressIntervalMs = 1000L;
    private final Handler accountScanHandler = new Handler(Looper.getMainLooper());
    private final Handler accountScanProgressHandler = new Handler(Looper.getMainLooper());
    private long lastAccountScanActivityAt = 0L;
    private boolean accountScanTimedOut = false;

    private final Runnable accountScanTimeout = new Runnable() {
        @Override
        public void run() {
            if (!accountScanActive) {
                return;
            }
            long idle = SystemClock.uptimeMillis() - lastAccountScanActivityAt;
            if (idle < accountScanTimeoutMs) {
                accountScanHandler.postDelayed(this, accountScanTimeoutMs - idle);
                return;
            }
            accountScanTimedOut = true;
            cancelAccountScanToAmount();
        }
    };

    private final Runnable accountScanProgressUpdater = new Runnable() {
        @Override
        public void run() {
            if (!accountScanActive) {
                accountScanProgressHandler.removeCallbacksAndMessages(null);
                return;
            }
            long idle = SystemClock.uptimeMillis() - lastAccountScanActivityAt;
            long remaining = accountScanTimeoutMs - idle;
            if (remaining < 0) {
                remaining = 0;
            }
            int percent = (int) ((remaining * 100L) / accountScanTimeoutMs);
            if (transactionProcessFragment != null) {
                transactionProcessFragment.updateInactivityProgress(percent);
            }
            if (accountScanActive && remaining > 0) {
                accountScanProgressHandler.postDelayed(this, accountScanProgressIntervalMs);
            }
        }
    };

    private void startAccountScanTimers() {
        lastAccountScanActivityAt = SystemClock.uptimeMillis();
        accountScanHandler.removeCallbacksAndMessages(null);
        accountScanHandler.postDelayed(accountScanTimeout, accountScanTimeoutMs);
        accountScanProgressHandler.removeCallbacksAndMessages(null);
        accountScanProgressHandler.postDelayed(accountScanProgressUpdater, accountScanProgressIntervalMs);
    }

    private void stopAccountScanTimers() {
        accountScanHandler.removeCallbacksAndMessages(null);
        accountScanProgressHandler.removeCallbacksAndMessages(null);
    }

    private void cancelAccountScanToAmount() {
        boolean timedOut = accountScanTimedOut;
        accountScanTimedOut = false;

        accountScanActive = false;
        stopAccountScanTimers();
        accountScanBuffer.setLength(0);

        try {
            Log.i(TAG, "cancelAccountScanToAmount(timedOut=" + timedOut + ")");
        } catch (Throwable ignored) {}

        if (transactionProcessFragment != null) {
            transactionProcessFragment.setCancelEnabled(false);
            transactionProcessFragment.updateInactivityProgress(0);
            if (timedOut) {
                transactionProcessFragment.setDisplayMessage("No account card scanned in time - transaction cancelled");
            }
        }

	        if (timedOut) {
	            accountScanHandler.postDelayed(() -> {
	                resetReceiptSessionState();
	                Intent intent = new Intent(this, BlueHomeActivity.class);
	                this.startActivity(intent);
	                this.finish();
	            }, 3000L);
	        } else {
	            resetReceiptSessionState();
	            Intent intent = new Intent(this, BlueHomeActivity.class);
	            this.startActivity(intent);
	            this.finish();
	        }
    }


    private void startInactivityProgressUpdates() {
        inactivityProgressUiHandler.removeCallbacksAndMessages(null);
        if (!processingActive) {
            return;
        }
        if (transactionProcessFragment != null) {
            transactionProcessFragment.updateInactivityProgress(100);
            transactionProcessFragment.setCancelEnabled(true);
        }
        inactivityProgressUiHandler.postDelayed(inactivityProgressUpdater, inactivityProgressUpdateIntervalMs);
    }

    private void stopInactivityProgressUpdates() {
        inactivityProgressUiHandler.removeCallbacksAndMessages(null);
    }

    private Handler barcodeHandler = new Handler(Looper.getMainLooper());
    private StringBuilder barcodeBuffer = new StringBuilder();
    private Runnable barcodeRunnable = new Runnable() {
        @Override
        public void run() {
            startTimer(transactionTimeOut);
            //barcodeHandler.removeCallbacks(barcodeRunnable);
            getService().validateRewardCard(externalReference, barcodeBuffer.toString());
            barcodeBuffer.setLength(0);
        }
    };

	    protected List<String> steps = new ArrayList<>(Arrays.asList(
	        "Select pump",
	        "Select grade",
	        "Enter $ amount",
	        "Receipt",
	        "Pre-auth payment",
	        "Fuel up at selected pump"
	    ));

    private void setupTimeOut(){
        setupTimer(timeOut, () -> {
            // Do not auto-abort while a payment is active; only cancel if we're not processing
            if (!processingActive) {
                cancelTransaction(false);
            } else {
                // ignore and avoid aborting a live terminal prompt
            }
        });
    }

    @Override
    public void onServiceConnected(ComponentName componentName, IBinder binder) {
        super.onServiceConnected(componentName, binder);
        try{
            getService().registerClient(this);
            initialize();
        }catch (Exception e){
            Log.e(TAG, e);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        connectToService(this);
    }

    private void initialize(){
        setContentView(R.layout.activity_blue_transaction);

        tintColor = getService().getConfiguration("tint_color", "#1A588E");
        int tintColorInt = Color.parseColor(tintColor);

        logoUrl = getService().getConfiguration("logo_url", "");

        String paymentModeConfig = getService().getConfiguration("blue.account_payment_mode", "terminal");
        paymentMode = parsePaymentMode(paymentModeConfig);

        appBarFragment = (BlueAppBarFragment) getSupportFragmentManager()
                .findFragmentById(R.id.fragment_custom_app_bar);

        if (appBarFragment != null) {
            appBarFragment.setBackClickListener(v -> {
                backTransaction();
            });

            appBarFragment.setCancelClickListener(v -> {
                cancelTransaction(true);
            });

            appBarFragment.setDoneClickListener(v -> {
                cancelTransaction(true);
            });

            appBarFragment.setTintColor(tintColor);

            appBarFragment.setLogo(logoUrl);
        }

        stepsFragment = BlueStepIndicatorFragment.newInstance(new ArrayList<>(steps), tintColorInt);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.replace(R.id.fragment_steps, stepsFragment);

        fuelPoints = getService().getConfiguredFuelPoints();
        pumpSelectFragment = new BluePumpSelectFragment(tintColorInt, fuelPoints);
        pumpSelectFragment.setOnItemClickListener((param1View, param1Int) -> {
            pumpSelected = fuelPoints.get(param1Int);
            gradeSelected = null;
            String gradeColors = getService().getConfiguration("grade_colors", "");
            gradeSelectFragment = new BlueGradeSelectFragment(tintColorInt, pumpSelected.getGradePrices(), gradeColors);
            gradeSelectFragment.setOnItemClickListener((v, i) -> {
                gradeSelected = pumpSelected.getGradePrices().get(i);
                moveTo(amountFragment, true, true, timeOut);
            });
            moveTo(gradeSelectFragment, true, true, timeOut);
        });
        transaction.replace(R.id.fragment_container, pumpSelectFragment);
        transaction.commit();

	        // Start each transaction flow with a clean receipt/email session state.
	        pendingReceiptChoice = null;
	        pendingReceiptEmail = null;
	        receiptCapturedForSession = false;

	        int maxMoney = Integer.parseInt(getService().getConfiguration("max_amount", "999999"));
        boolean showQuickFuel = !getService().getConfiguration("show_quickfuel", "hide").equals("hide");
        int amountQuickFuel = Integer.parseInt(getService().getConfiguration("quickfuel_amount", "500"));
        amountFragment = new BlueAmountFragment(tintColorInt, maxMoney, showQuickFuel, amountQuickFuel, amount ->{
            amountSelected = amount;
            if (amountSelected < 10) {
                showMessageError("Minimum amount is $10.00");
                return;
            }
            // Explicit user action from Amount screen
            userInitiatedPaymentStart = true;
            userChoseBankCardFromPaymentMethod = false;

            if (paymentMode == PaymentMode.ACCOUNT_ONLY) {
                startAccountScan(true);
            } else if (paymentMode == PaymentMode.BOTH) {
	                // Move to payment-method chooser. We keep userInitiatedPaymentStart=true
	                // so that a subsequent explicit Bank Card selection can start preauth.
	                // Do NOT advance the step indicator here; per SF-51, step 4 is the
	                // Receipt step, which will be shown after the user chooses Bank Card.
	                moveTo(paymentMethodFragment, true, false, transactionTimeOut);
            } else {
	                // TERMINAL (DMG) flow: show Receipt step before starting pre-auth.
	                if (!receiptCapturedForSession) {
	                    moveTo(receiptDeliveryPromptFragment, true, true, transactionTimeOut);
	                } else {
	                    // Pre-auth retry in the same session – reuse the previously
	                    // captured receipt choice/email without re-prompting.
	                    preAuthFragment.setAmount(amountSelected);
	                    moveTo(preAuthFragment, true, true, transactionTimeOut);
	                }
            }
        });

        boolean showAmex = !getService().getConfiguration("show_amex", "hide").equals("hide");
        boolean showEftpos = !getService().getConfiguration("show_eftpos", "hide").equals("hide");
        boolean showWhiteCard = !getService().getConfiguration("show_whitecard", "hide").equals("hide");
        boolean showRewardCard = !getService().getConfiguration("rewardcard_status", "disabled").equals("disabled");
        rewardText = getService().getConfiguration("reward_text", "Reward Card");
        String whiteCardURL = getService().getConfiguration("whitecard_url", "");

        // In account-only / both modes, hide the White Card button on the terminal payment screen
        if (paymentMode != PaymentMode.TERMINAL) {
            showWhiteCard = false;
        }

        preAuthFragment = new BluePreAuthFragment(tintColorInt, showAmex, showEftpos, showWhiteCard, showRewardCard, rewardText, whiteCardURL);

        transactionProcessFragment = new BlueTransactionProcessFragment(tintColorInt, logoUrl);

        String paymentMethodTitle = getService().getConfiguration("blue.account_payment_title", "Choose payment method");
	        paymentMethodFragment = new BluePaymentMethodFragment(tintColorInt, paymentMethodTitle, new BluePaymentMethodFragment.OnClickListener() {
	            @Override
	            public void onBankCard() {
	                runOnUiThread(() -> {
	                    // Explicit user selection from payment-method screen in BOTH mode.
	                    // This is treated as a continuation of the user-initiated flow
	                    // from the Amount screen and, per SF-51, the Receipt step comes
	                    // before pre-auth. Only once Receipt/Email is completed do we
	                    // start DMG pre-auth.
	                    userChoseBankCardFromPaymentMethod = true;
	                    if (!receiptCapturedForSession) {
	                        // First attempt in this session – show Receipt options.
	                        moveTo(receiptDeliveryPromptFragment, true, true, transactionTimeOut);
	                    } else {
	                        // Retry path – reuse saved receipt/email without re-prompting.
	                        preAuthFragment.setAmount(amountSelected);
	                        moveTo(preAuthFragment, true, true, transactionTimeOut);
	                    }
	                });
	            }

            @Override
            public void onAccountCard() {
                runOnUiThread(() -> startAccountScan(false));
            }
        });

        contact = getService().getConfiguration("contact_text", "");
        transactionDeclinedFragment = new BlueTransactionDeclinedFragment(tintColorInt, logoUrl, contact, new BlueTransactionDeclinedFragment.DeclinedListener() {
            @Override
            public void onTimeOut() {
                runOnUiThread(() -> {
                    // After Cancelled/Declined screen times out, return to Amount selection (do NOT auto-start preauth)
                    // Per SF-51 spec: step 3 is "Enter Amount", so set step indicator back to 3
                    if (stepsFragment != null) {
                        stepsFragment.setStep(3);
                    }
                    moveTo(amountFragment, false, false, transactionTimeOut);
                });
            }

            @Override
            public void onCancelClick() {
                runOnUiThread(() ->{
                    cancelTransaction(true);
                });
            }
        });

        vehicleFragment = new BlueVehicleFragment(tintColorInt, value -> {
            runOnUiThread(() -> {
                capabilities.setInputVehicleRegistration(value);
                if(!capabilities.validateVehicle()) {
                    showMessageError(capabilities.getErrorMessage());
                    return;
                }
                if(capabilities != null && capabilities.isPromptOdometer())
                    moveTo(odometerFragment, true, true, transactionTimeOut);
                else {
                    getService().validateTransaction(externalReference, im30Reference, capabilities);
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }

            });
        });

        odometerFragment = new BlueOdometerFragment(tintColorInt, value -> {
            runOnUiThread(() -> {
                capabilities.setInputOdometer(value != 0 ? String.valueOf(value) : "");
                if (!capabilities.validateOdometer())
                    showMessageError(capabilities.getErrorMessage());
                else {
                    getService().validateTransaction(externalReference, im30Reference, capabilities);
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }
            });
        });

        String gradeColors = getService().getConfiguration("grade_colors", "");
        transactionSuccessFragment = new BlueTransactionSuccessFragment(tintColorInt, getService().getConfiguredGradePrices().getGradePrices(), gradeColors);

        boolean showQr = !getService().getConfiguration("show_qr", "hide").equals("hide");
        String qrUrl = getService().getConfiguration("qr_url", "");
        String rewardUrl = getService().getConfiguration("reward_url", "");
        rewardCardPromptFragment = new BlueRewardCardPromptFragment(tintColorInt, rewardText, showQr, qrUrl, rewardUrl, new BlueRewardCardPromptFragment.OnClickListener() {
            @Override
            public void onClickYes() {
                runOnUiThread(() ->{
                    moveTo(rewardCardFragment, true, false, transactionTimeOut);
                });
            }

            @Override
            public void onClickNo() {
                proceedPrepaidTransaction();
            }
        });

        rewardCardFragment = new BlueRewardCardFragment(tintColorInt, rewardText, showQr, qrUrl, rewardUrl);

        rewardDeclinedFragment = new BlueRewardDeclinedFragment(tintColorInt, rewardText, showQr, qrUrl, rewardUrl, new BlueRewardDeclinedFragment.DeclinedListener() {
            @Override
            public void onTimeOut(boolean repeat) {
                if(repeat) {
                    runOnUiThread(() -> {
                        moveTo(rewardCardFragment, false, false, transactionTimeOut);
                    });
                }
                else
                    proceedPrepaidTransaction();
            }

            @Override
            public void onCancelClick() {
                proceedPrepaidTransaction();
            }
        });

        errorMessageFragment = new BlueErrorMessageFragment(tintColorInt, logoUrl, contact, new BlueErrorMessageFragment.OnErrorMessageListener() {
            @Override
            public void onTimeOut(Fragment currentFragment) {
                runOnUiThread(() -> {
                    moveTo(currentFragment, false, false, transactionTimeOut);
                });
            }

            @Override
            public void onBackClick(Fragment currentFragment) {
                runOnUiThread(() ->{
                    moveTo(currentFragment, false, false, transactionTimeOut);
                });
            }
        });

        receiptDeliveryPromptFragment = new BlueReceiptDeliveryPromptFragment(tintColorInt, option -> {
            runOnUiThread(() -> onReceiptDeliveryOptionSelected(option));
        });

	        emailEntryFragment = new BlueEmailEntryFragment(tintColorInt, new BlueEmailEntryFragment.OnEmailSubmitListener() {
	            @Override
	            public void onEmailSubmitted(String email) {
	                // Fragment callback is already on UI thread, call directly to avoid infinite recursion
	                BlueTransactionActivity.this.onEmailSubmitted(email);
	            }

	            @Override
	            public void onEmailCancelled() {
	                runOnUiThread(() -> onEmailEntryCancelledOrTimeout());
	            }

	            @Override
	            public void onEmailTimeout() {
	                runOnUiThread(() -> onEmailEntryCancelledOrTimeout());
	            }
	        });

        setupTimeOut();
    }

    private void proceedPrepaidTransaction(){
        runOnUiThread(()-> {
            moveTo(transactionProcessFragment, true, false, transactionTimeOut);
            new Thread(() ->{
                try {
                    getService().ProceedPrepaidTransaction(externalReference);
                } catch (InterruptedException e) {
                    Log.e(TAG, e);
                }
            }).start();
        });
    }

    private String getPumpNo(){
        if(pumpSelected != null)
            return String.valueOf(Integer.parseInt((pumpSelected.getId())));
        else return "0";
    }

    private void moveTo(Fragment fragment, boolean forward, boolean moveStep, long timeOut){
        if (fragment == transactionProcessFragment) {
            // No global auto-abort while on the processing screen; each flow
            // (DMG, scan, manual entry, PIN) manages its own 60s timeout.
            removeTimer();
        } else if (fragment instanceof BlueAccountManualFragment) {
            // Manual account entry has its own 60s inactivity timer and progress bar.
            // Do not run the global transaction timer as well, otherwise the real
            // timeout can fire earlier than the visual bar.
            removeTimer();
        } else {
            startTimer(timeOut);
        }
	        FragmentManager fragmentManager = getSupportFragmentManager();

	        Fragment currentFragment = fragmentManager.findFragmentById(R.id.fragment_container);

	        try {
	            if (fragment == preAuthFragment) {
	                if (gradeSelected == null) {
	                    showMessageError("Please select a grade");
	                    return;
	                }
	                // Only start payment if explicitly triggered by the user. For DMG
	                // (TERMINAL mode) the user must:
	                //  - press Next on the Amount screen, and
	                //  - complete the Receipt/Email step for the session.
	                //
	                // In BOTH mode, the user must additionally choose Bank Card on
	                // the payment-method screen. We then allow pre-auth to begin
	                // from the payment-method, receipt, or email screens without
	                // re-prompting.
	                boolean comingFromAmount = (currentFragment == amountFragment);
	                boolean comingFromPaymentMethod = (currentFragment == paymentMethodFragment);
	                boolean comingFromReceipt = (currentFragment == receiptDeliveryPromptFragment);
	                boolean comingFromEmail = (currentFragment == emailEntryFragment);

	                boolean allowed = false;
	                if (paymentMode == PaymentMode.TERMINAL) {
	                    // Terminal-only DMG flow.
	                    allowed = userInitiatedPaymentStart && (comingFromAmount || comingFromReceipt || comingFromEmail);
	                } else if (paymentMode == PaymentMode.BOTH) {
	                    // BOTH mode DMG flow (Bank Card path only).
	                    allowed = userInitiatedPaymentStart
	                            && userChoseBankCardFromPaymentMethod
	                            && (comingFromPaymentMethod || comingFromReceipt || comingFromEmail || comingFromAmount);
	                }
	                if (!allowed) {
	                    try { Log.w(TAG, "Blocked unintended preauth start: from=" + (currentFragment != null ? currentFragment.getClass().getSimpleName() : "null") + ", paymentMode=" + paymentMode); } catch (Throwable ignored) {}
	                } else {
	                    userInitiatedPaymentStart = false;
	                    userChoseBankCardFromPaymentMethod = false;
	                    getService().setSelectedGrade(getPumpNo(), gradeSelected.getId());
	                    try { Log.i(TAG, "Starting preauth: pump=" + getPumpNo() + " cents=" + (amountSelected * 100)); } catch (Throwable ignored) {}
	                    getService().initialiseTransaction(getPumpNo(), amountSelected * 100);
	                }
	            }
            else if (fragment == rewardCardFragment){
                barcodeBuffer.setLength(0);
                this.optQRCodeEnabled = true;
                appBarFragment.showCancel(true);
                getService().initialiseMagnetic();
            }
            if(fragment == rewardCardPromptFragment || fragment == rewardDeclinedFragment || fragment == errorMessageFragment
                    || fragment == vehicleFragment || (fragment == odometerFragment && capabilities != null && !capabilities.isPromptVehicle())
                    || fragment == receiptDeliveryPromptFragment || fragment == emailEntryFragment)
                appBarFragment.showBack(false);
            else
                appBarFragment.showBack(true);

            // Hide Cancel in app bar for receipt and email entry screens
            if (fragment == receiptDeliveryPromptFragment || fragment == emailEntryFragment) {
                appBarFragment.showCancel(false);
            }
            if(fragment == transactionSuccessFragment){
                appBarFragment.showBack(false);
                appBarFragment.showCancel(false);
                appBarFragment.showDone(true);
            }

            if (fragment == transactionProcessFragment || fragment == transactionDeclinedFragment){
                if (appBarFragment != null && appBarFragment.getView() != null) {
                    appBarFragment.getView().setVisibility(View.GONE);
                }
                if (stepsFragment != null && stepsFragment.getView() != null) {
                    stepsFragment.getView().setVisibility(View.GONE);
                }
            } else {
                if (appBarFragment != null && appBarFragment.getView() != null) {
                    appBarFragment.getView().setVisibility(View.VISIBLE);
                }
                if (stepsFragment != null && stepsFragment.getView() != null) {
                    stepsFragment.getView().setVisibility(View.VISIBLE);
                }
            }
            if (currentFragment != null) {
                if (currentFragment == preAuthFragment && fragment != transactionProcessFragment) {
                    getService().cancelCardTransaction(getPumpNo());
                }
                if (currentFragment == rewardCardFragment) {
                    this.optQRCodeEnabled = false;
                    getService().cancelCardTransaction();
                }
                if(currentFragment == transactionDeclinedFragment && fragment == transactionDeclinedFragment){
                    return;
                }
                if(currentFragment == rewardDeclinedFragment && fragment == rewardDeclinedFragment){
                    return;
                }
                if(currentFragment == errorMessageFragment && fragment == errorMessageFragment){
                    return;
                }
                if(fragment == errorMessageFragment)
                    errorMessageFragment.setCurrentFragment(currentFragment);
            }

            FragmentTransaction transaction = fragmentManager.beginTransaction();
            int animEnter = 0;
            int animExit = 0;
            int animPopEnter = 0;
            int animPopExit = 0;
            if(fragment == errorMessageFragment){
                animEnter = R.anim.enter_from_bottom;
                animExit = R.anim.exit_to_top;
                animPopEnter = R.anim.enter_from_top;
                animPopExit = R.anim.exit_to_bottom;
            }
            else if(currentFragment == errorMessageFragment){
                animEnter = R.anim.enter_from_top;
                animExit = R.anim.exit_to_bottom;
                animPopEnter = R.anim.enter_from_bottom;
                animPopExit = R.anim.exit_to_top;
            }
            else if(forward) {
                if(moveStep)
                    stepsFragment.nextStep();
                animEnter = R.anim.slide_in_right;
                animExit = R.anim.slide_out_left;
                animPopEnter = R.anim.slide_in_right;
                animPopExit = R.anim.slide_out_left;
            }
            else {
                if(moveStep)
                    stepsFragment.previousStep();
                animEnter = R.anim.slide_in_left;
                animExit = R.anim.slide_out_right;
                animPopEnter = R.anim.slide_in_left;
                animPopExit = R.anim.slide_out_right;
            }
            transaction.setCustomAnimations(animEnter, animExit, animPopEnter, animPopExit);
            transaction.replace(R.id.fragment_container, fragment);
            transaction.addToBackStack(null);
            transaction.commitAllowingStateLoss();
        } catch (InterruptedException e) {
            systemError(TAG, e);
        }
    }
    private PaymentMode parsePaymentMode(String value) {
        if (value == null) {
            return PaymentMode.TERMINAL;
        }
        String normalised = value.trim().toLowerCase(Locale.ROOT);
        switch (normalised) {
            case "account_only":
                return PaymentMode.ACCOUNT_ONLY;
            case "both":
                return PaymentMode.BOTH;
            default:
                return PaymentMode.TERMINAL;
        }
    }

    private void startAccountScan(boolean moveStep) {
        if (amountSelected <= 0) {
            try { Log.w(TAG, "startAccountScan(moveStep=" + moveStep + ") ignored because amountSelected=" + amountSelected); } catch (Throwable ignored) {}
            return;
        }
        processingMode = ProcessingMode.ACCOUNT_SCAN;
        accountScanActive = true;
        accountScanBuffer.setLength(0);
        lastAccountScanActivityAt = SystemClock.uptimeMillis();

        try {
            Log.i(TAG, "startAccountScan(moveStep=" + moveStep + ", amountSelected=" + amountSelected + ", processingMode=" + processingMode + ")");
        } catch (Throwable ignored) {}

        runOnUiThread(() -> {
            if (transactionProcessFragment != null) {
                transactionProcessFragment.setDisplayMessage("Scan Account Card - please scan your account card now.");
                transactionProcessFragment.setCancelEnabled(true);
                transactionProcessFragment.setManualEntryEnabled(true);
                transactionProcessFragment.updateInactivityProgress(100);
            }
            moveTo(transactionProcessFragment, true, moveStep, transactionTimeOut);
            startAccountScanTimers();
        });
    }

    private void handleAccountScanKey(int keyCode, KeyEvent event) {
        if (!accountScanActive) {
            return;
        }
        if (keyCode == KeyEvent.KEYCODE_ENTER) {
            return;
        }
        char c = (char) event.getUnicodeChar();
        if (c == 0) {
            return;
        }
        lastAccountScanActivityAt = SystemClock.uptimeMillis();

        if (c == '|') {
            final String barcode = accountScanBuffer.toString();
            accountScanActive = false;
            stopAccountScanTimers();
            accountScanBuffer.setLength(0);

            runOnUiThread(() -> {
                accountBarcode = barcode;
                startAccountAuthorisationWithoutPin();
            });
        } else {
            accountScanBuffer.append(c);
        }
    }

    private void ensurePinFragment(int tintColorInt) {
        if (pinFragment == null) {
            pinFragment = new BluePinFragment(tintColorInt, new BluePinFragment.OnPinListener() {
                @Override
                public void onPinEntered(String pin) {
                    startAccountAuthorisationWithPin(pin);
                }

                @Override
                public void onPinCancelled() {
                    cancelTransaction(true);
                }

                @Override
                public void onPinTimeout() {
                    cancelTransaction(false);
                }
            });
        }
    }

    private void startAccountAuthorisationWithoutPin() {
        processingMode = ProcessingMode.ACCOUNT_AUTH;
        try {
            Log.i(TAG, "startAccountAuthorisationWithoutPin called (amountSelected=" + amountSelected + ", accountBarcode=" + (accountBarcode != null ? accountBarcode : "null") + ")");
        } catch (Throwable ignored) {}
        runOnUiThread(() -> {
            // Always show the processing screen while we call the service so
            // the user sees immediate feedback after pressing OK.
            moveTo(transactionProcessFragment, true, false, transactionTimeOut);
            if (transactionProcessFragment != null) {
                transactionProcessFragment.setDisplayMessage("Authorising account... please wait");
                // While the account is being authorised, this is a blocking
                // operation from the user's perspective; don't expose Cancel
                // here to avoid misrouting into DMG cancel logic.
                transactionProcessFragment.setCancelEnabled(false);
                transactionProcessFragment.setManualEntryEnabled(false);
                transactionProcessFragment.updateInactivityProgress(100);
            }
        });

        new Thread(() -> {
            try {
                long amountCents = amountSelected * 100L;
                String pumpNo = getPumpNo();
                String barcode = accountBarcode;
                try {
                    Log.i(TAG, "AuthoriseAccountCardByBarcode(barcode=" + barcode + ", pumpNo=" + pumpNo + ", amountCents=" + amountCents + ", pin=null) starting");
                } catch (Throwable ignored) {}
                getService().AuthoriseAccountCardByBarcode(barcode, pumpNo, amountCents, null);
                try {
                    Log.i(TAG, "AuthoriseAccountCardByBarcode returned for barcode=" + barcode);
                } catch (Throwable ignored) {}
            } catch (Exception e) {
                systemError("Account card authorisation interrupted", e);
            }
        }).start();
    }

    private void startAccountAuthorisationWithPin(String pin) {
        processingMode = ProcessingMode.ACCOUNT_AUTH;
        runOnUiThread(() -> {
            if (transactionProcessFragment != null) {
                transactionProcessFragment.setDisplayMessage("Authorising account... please wait");
                transactionProcessFragment.setCancelEnabled(false);
                transactionProcessFragment.setManualEntryEnabled(false);
                transactionProcessFragment.updateInactivityProgress(100);
            }
        });

        new Thread(() -> {
            try {
                long amountCents = amountSelected * 100L;
                String pumpNo = getPumpNo();
                String barcode = accountBarcode;
                getService().AuthoriseAccountCardByBarcode(barcode, pumpNo, amountCents, pin);
            } catch (Exception e) {
                systemError("Account card authorisation interrupted", e);
            }
        }).start();
    }




    public void onProcessingCancelRequested() {
        // Route cancel based on the current processing mode so account flows
        // never leak into the DMG "Cancelling on terminal" path.
        try {
            Log.i(TAG, "onProcessingCancelRequested (processingMode=" + processingMode + ")");
        } catch (Throwable ignored) {}
        if (processingMode == ProcessingMode.ACCOUNT_SCAN) {
            accountScanTimedOut = false;
            cancelAccountScanToAmount();
        } else if (processingMode == ProcessingMode.ACCOUNT_AUTH) {
            // For account authorisation we simply cancel the account flow and
            // return to the home/amount screen – no DMG cancel and no
            // misleading "No account card scanned in time" text.
            processingMode = ProcessingMode.NONE;
            accountScanTimedOut = false;
            cancelAccountScanToAmount();
        } else {
            // DMG transaction cancel
            cancelTransaction(true);
        }
    }

    public void onManualAccountEntryRequested() {
        if (!accountScanActive) {
            try {
                Log.w(TAG, "onManualAccountEntryRequested ignored because accountScanActive=false (processingMode=" + processingMode + ")");
            } catch (Throwable ignored) {}
            return;
        }
        accountScanActive = false;
        stopAccountScanTimers();
        accountScanBuffer.setLength(0);

        try {
            Log.i(TAG, "onManualAccountEntryRequested -> showing BlueAccountManualFragment");
        } catch (Throwable ignored) {}

        runOnUiThread(() -> {
            BlueAccountManualFragment manualFragment = new BlueAccountManualFragment(Color.parseColor(tintColor), new BlueAccountManualFragment.OnAccountManualListener() {
                @Override
                public void onAccountEntered(String accountNumber) {
                    try {
                        Log.i(TAG, "onAccountEntered from manual entry, length=" + (accountNumber != null ? accountNumber.length() : 0));
                    } catch (Throwable ignored) {}
                    accountBarcode = accountNumber;
                    startAccountAuthorisationWithoutPin();
                }

                @Override
                public void onAccountEntryCancelled() {
                    try {
                        Log.i(TAG, "onAccountEntryCancelled from manual entry -> returning to account scan");
                    } catch (Throwable ignored) {}
                    // Return to scan screen
                    startAccountScan(false);
                }

                @Override
                public void onAccountEntryTimeout() {
                    try {
                        Log.w(TAG, "onAccountEntryTimeout from manual entry -> cancelling account scan to amount");
                    } catch (Throwable ignored) {}
                    // Treat like scan timeout -> behave the same as scan timeout
                    accountScanTimedOut = true;
                    cancelAccountScanToAmount();
                }
            });
            moveTo(manualFragment, true, false, transactionTimeOut);
            manualFragment.startManualEntry();
        });
    }

    private void cancelTransaction(boolean removeTimer){
        if(removeTimer)
            removeTimer();

        FragmentManager fragmentManager = getSupportFragmentManager();
        Fragment currentFragment = fragmentManager.findFragmentById(R.id.fragment_container);

        if (currentFragment != null) {
            if (currentFragment == preAuthFragment) {
                try {
                    localCancelIssued = true;
                    getService().cancelCardTransaction(getPumpNo(), removeTimer ? "User Cancelled" : "Timeout");
                } catch (InterruptedException e) {
                    Log.e(TAG, e);
                }
            }
            else if (currentFragment == rewardCardFragment) {
                try {
                    localCancelIssued = true;
                    getService().cancelCardTransaction();
                } catch (InterruptedException e) {
                    Log.e(TAG, e);
                }
            }
            else if (currentFragment == transactionProcessFragment){
                try {
                    localCancelIssued = true;
                    getService().cancelCardTransaction(getPumpNo(), removeTimer ? "User Cancelled" : "Timeout");
                } catch (InterruptedException e) {
                    Log.e(TAG, e);
                }
            }
        }

        // Hold per error-handling spec: show Cancelling and wait for service resolution
        if (currentFragment == transactionProcessFragment || currentFragment == preAuthFragment) {
            try {
                if (currentFragment == preAuthFragment) {
                    // Move to processing UI to show a clear cancelling state
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }
                if (transactionProcessFragment != null) {
                    lastDmgActivityAt = SystemClock.uptimeMillis();
                    suppressPromptWatch = true;
                    transactionProcessFragment.setDisplayMessage("Cancelling on terminal...");
                    transactionProcessFragment.setCancelEnabled(false);
                    stopInactivityProgressUpdates();
                }
                Log.i(TAG, "Cancel in progress - holding for terminal to clear (status polling up to ~90s)");
            } catch (Throwable ignored) {}
            return;
        }
	        // For other screens, fall back to previous behavior: end the session and
	        // return to the home screen. Per SF-51, any pending receipt/email
	        // preference belongs to the session and must be cleared when we go
	        // back to home.
	        resetReceiptSessionState();
	        Intent intent = new Intent(this, BlueHomeActivity.class);
	        this.startActivity(intent);
	        this.finish();
    }

	    private void resetReceiptSessionState() {
	        pendingReceiptChoice = null;
	        pendingReceiptEmail = null;
	        receiptCapturedForSession = false;
	    }

    private void backTransaction(){
        FragmentManager fragmentManager = getSupportFragmentManager();
        Fragment currentFragment = fragmentManager.findFragmentById(R.id.fragment_container);

        if (currentFragment != null) {
            if (currentFragment == pumpSelectFragment) {
                cancelTransaction(true);
            }
            else if (currentFragment == amountFragment) {
                moveTo(gradeSelectFragment, false, true, timeOut);
            }
            else if (currentFragment == paymentMethodFragment) {
                moveTo(amountFragment, false, true, timeOut);
            }
            else if (currentFragment == gradeSelectFragment) {
                moveTo(pumpSelectFragment, false, true, timeOut);
            }
            else if (currentFragment == preAuthFragment) {
                // Going back from Pre-auth (step 5) to Amount (step 3) - set step explicitly
                // because we skip the Receipt step (step 4) on back navigation
                if (stepsFragment != null) {
                    stepsFragment.setStep(3);
                }
                moveTo(amountFragment, false, false, timeOut);
            }
            else if (currentFragment == rewardCardFragment) {
                moveTo(rewardCardPromptFragment,false, false, transactionTimeOut);
            }
            else if (currentFragment == odometerFragment) {
                if(capabilities != null && capabilities.isPromptVehicle())
                    moveTo(vehicleFragment,false, true, transactionTimeOut);
            }
        }
    }

    @Override
    public void systemError(String paramString, Throwable paramThrowable) {
        try {
            if (paramThrowable != null) {
                Log.e(paramString, paramThrowable);
            } else {
                Log.e(TAG, paramString);
            }

            runOnUiThread(() -> {
                StringWriter stringWriter = new StringWriter();
                if (paramThrowable != null) {
                    paramThrowable.printStackTrace(new PrintWriter(stringWriter));
                } else {
                    stringWriter.write("FAILED");
                }

                Intent intent = new Intent(this, BlueErrorActivity.class);
                String message = (paramThrowable != null && paramThrowable.getMessage() != null)
                        ? paramThrowable.getMessage()
                        : paramString;
                intent.putExtra(BlueErrorActivity.ERROR_MESSAGE, message);
                intent.putExtra(BlueErrorActivity.ERROR_DETAIL, stringWriter.toString());
                intent.putExtra(BlueErrorActivity.TINT_COLOR, tintColor);
                intent.putExtra(BlueErrorActivity.LOGO_URL, logoUrl);
                startActivity(intent);
            });
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void emailSendingFailed(String errorMessage) {
        try {
            Log.e(TAG, "Email sending failed: " + errorMessage);
            notifyEmailSendingFailed(errorMessage);
        } catch (Throwable e) {
            Log.e(TAG, "Error handling email sending failure", e);
        }
    }

    @Override
    public void accountAuthorisationDeclined(String hostResponse, String message) {
        try {
            Log.w(TAG, "accountAuthorisationDeclined hostResponse=" + hostResponse + ", message=" + message);
        } catch (Throwable ignored) {}
        runOnUiThread(() -> {
            // End any account processing state.
            processingMode = ProcessingMode.NONE;
            stopProcessingHeartbeat();
            processingActive = false;
            suppressPromptWatch = false;

            String displayMsg;
            if (hostResponse != null && !hostResponse.isEmpty()) {
                // Map hostResponse codes to user-friendly messages per SF-49.
                switch (hostResponse) {
                    case "56":
                        displayMsg = getString(R.string.account_error_invalid_number);
                        break;
                    case "55":
                        // For PIN-related errors we should already be on the PIN screen via
                        // accountPinRequired/accountPinIncorrect. If we ever see 55 here,
                        // fall back to a generic incorrect PIN message.
                        displayMsg = getString(R.string.account_error_incorrect_pin);
                        break;
                    case "54":
                        displayMsg = getString(R.string.account_error_expired_card);
                        break;
                    case "51":
                        displayMsg = getString(R.string.account_error_insufficient_funds);
                        break;
                    case "61":
                        displayMsg = getString(R.string.account_error_exceeds_limit);
                        break;
                    case "62":
                        displayMsg = getString(R.string.account_error_not_valid_for_kiosk);
                        break;
                    case "03":
                        displayMsg = getString(R.string.account_error_inactive_account);
                        break;
                    case "05":
                        displayMsg = getString(R.string.account_error_user_not_permitted);
                        break;
                    case "96":
                    case "99":
                        displayMsg = getString(R.string.account_error_system_failure);
                        break;
                    default:
                        // For any other host response, use the provided message if any,
                        // otherwise fall back to a generic decline plus the code.
                        displayMsg = (message != null && !message.isEmpty())
                                ? message
                                : getString(R.string.account_error_declined);
                        displayMsg = displayMsg + " (" + hostResponse + ")";
                        break;
                }
            } else {
                // No hostResponse – use provided message or a generic decline.
                displayMsg = (message != null && !message.isEmpty())
                        ? message
                        : getString(R.string.account_error_declined);
            }

            transactionDeclinedFragment.setBankResponse(displayMsg);
            transactionDeclinedFragment.setRetryMessage(getString(R.string.account_error_info));
            moveTo(transactionDeclinedFragment, true, false, transactionTimeOut);
        });
    }

    @Override
    public void accountPinRequired() {
        try {
            Log.i(TAG, "accountPinRequired()");
        } catch (Throwable ignored) {}
        runOnUiThread(() -> {
            int tintColorInt = Color.parseColor(tintColor);
            ensurePinFragment(tintColorInt);
            moveTo(pinFragment, true, false, transactionTimeOut);
            pinFragment.startPinEntry();
        });
    }

    @Override
    public void accountPinIncorrect() {
        try {
            Log.w(TAG, "accountPinIncorrect()");
        } catch (Throwable ignored) {}
        runOnUiThread(() -> {
            if (pinFragment != null) {
                pinFragment.showIncorrectPinError();
                moveTo(pinFragment, true, false, transactionTimeOut);
                pinFragment.startPinEntry();
            }
        });
    }

    public void serviceReady() {
        // Ignore in transaction flow to avoid unintended bounce-back to home.
        // Other activities (e.g., receipts) handle serviceReady appropriately.
        Log.i(TAG, "serviceReady() ignored in BlueTransactionActivity");
    }

    @Override
    public void cardTransactionDeclined(String bankResponse, String cardMask) {
        runOnUiThread(() -> {
            try { Log.i(TAG, "cardTransactionDeclined: " + bankResponse); } catch (Throwable ignored) {}

            String displayMsg = bankResponse;
            try {
                String br = (bankResponse != null ? bankResponse.toLowerCase() : "");
                boolean timeoutLike = br.contains("timeout after 90") ||
                        (br.contains("timeout") && (br.contains("no") || br.contains("unknown") || br.contains("response")));

                if (timeoutLike) {
                    // Distinguish user-initiated cancel from true inactivity/network timeouts
                    if (localCancelIssued) {
                        displayMsg = "Transaction cancelled. Please try again.";
                    } else {
                        displayMsg = "Transaction cancelled due to inactivity. Please try again.";
                    }
                }
            } catch (Throwable ignored2) {}

            // Show Declined (final)
            stopProcessingHeartbeat();
            processingActive = false;
            suppressPromptWatch = false;
            transactionDeclinedFragment.setBankResponse(displayMsg);
            moveTo(transactionDeclinedFragment, true, false, transactionTimeOut);
            localCancelIssued = false;
        });
    }

    @Override
    public void cardTransactionInProgress(String pumpNo, long processAmount) {
        runOnUiThread(() ->{
            processingMode = ProcessingMode.DMG;
            processingActive = true;
            terminalTransactionComplete = false; // Reset flag for new transaction
            startProcessingHeartbeat();
            lastProcessingStartedAt = SystemClock.uptimeMillis();
            lastDmgActivityAt = lastProcessingStartedAt;
            scheduleTerminalInactivityWatch();
            localCancelIssued = false;
            suppressPromptWatch = false;
            // Schedule absolute fail-safe to avoid indefinite waiting
            processingAbsoluteHandler.removeCallbacksAndMessages(null);
            processingAbsoluteHandler.postDelayed(processingAbsoluteTimeout, processingAbsoluteTimeoutMs);

            syncHoldActive = false;
            try { Log.i(TAG, "cardTransactionInProgress pump=" + pumpNo + " amount=" + processAmount); } catch (Throwable ignored) {}
            // No kiosk auto-abort while terminal is active (per DMG spec)
            moveTo(transactionProcessFragment, true, false, transactionTimeOut);
            // Show a neutral guidance immediately; terminal prompts will override via dmgDisplayUpdate
            if (transactionProcessFragment != null) {
                transactionProcessFragment.setDisplayMessage("Please follow terminal prompts");
                transactionProcessFragment.setCancelEnabled(true);
            }
            startInactivityProgressUpdates();
        });
    }

    @Override
    public void dmgDisplayUpdate(String text, String infoQualify) {
        runOnUiThread(() -> {
            try {
                if (!processingActive) {
                    try { Log.i(TAG, "dmgDisplayUpdate ignored (no active processing) info=" + infoQualify); } catch (Throwable ignored2) {}
                    return;
                }

                String display = (text != null) ? text.trim() : "";
                if (display.isEmpty()) {
                    // Ignore empty/suppressed messages; keep current visible prompt/animation
                    return;
                }

                // Extra safety: suppress DMG terminal last-login/logout advisories at UI level,
                // even if service-side filtering misses them.
                String displayLower = display.toLowerCase(java.util.Locale.US);
                if (displayLower.contains("last logout")
                        || displayLower.contains("last log out")
                        || displayLower.contains("last login")
                        || displayLower.contains("last log in")
                        || displayLower.contains("last logged out")
                        || displayLower.contains("last logged in")) {
                    try { Log.i(TAG, "dmgDisplayUpdate suppressed benign last-logout/login advisory: " + display); } catch (Throwable ignored2) {}
                    return;
                }

                // WORKAROUND: Detect pre-auth approval message and stop 60s UI watchdog
                // We cannot reliably rely on service-side callback at the moment, so use display text as signal.
                boolean looksLikePreauthApproved =
                        displayLower.contains("payment") &&
                        displayLower.contains("authori") && // matches authorised/authorized
                        displayLower.contains("prepar") &&
                        displayLower.contains("pump");
                if (looksLikePreauthApproved) {
                    terminalTransactionComplete = true;
                    terminalInactivityHandler.removeCallbacksAndMessages(null);
                    inactivityProgressUiHandler.removeCallbacksAndMessages(null);
                    try { Log.i(TAG, "Pre-auth approved - 60s watchdog stopped (detected via display message): " + display); } catch (Throwable ignored2) {}
                }

                // No kiosk auto-abort based on POI display/input updates (per DMG spec)
                lastDmgActivityAt = SystemClock.uptimeMillis();
                if (!terminalTransactionComplete) {
                    scheduleTerminalInactivityWatch();
                    startInactivityProgressUpdates();
                }

                try { Log.i(TAG, "dmgDisplayUpdate info=" + infoQualify + " text=" + display); } catch (Throwable ignored2) {}

                // Ensure we're on the processing screen when DMG is prompting
                Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
                if (current != transactionProcessFragment) {
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }

                if (transactionProcessFragment != null) {
                    transactionProcessFragment.setDisplayMessage(display);
                }
            } catch (Throwable ignored) {}
        });
    }

    @Override
    public void dmgTerminalTransactionComplete() {
        runOnUiThread(() -> {
            // Terminal transaction is complete (pre-auth approved) - stop the 60s inactivity watchdog
            terminalTransactionComplete = true;
            terminalInactivityHandler.removeCallbacksAndMessages(null);
            inactivityProgressUiHandler.removeCallbacksAndMessages(null);
            try { Log.i(TAG, "dmgTerminalTransactionComplete - 60s watchdog stopped"); } catch (Throwable ignored) {}
        });
    }

    @Override
    public void pumpAuthorised(long trxNo, int pumpNo, String[] authorizedGrades) {
        runOnUiThread(() -> {
	            // Terminal transaction is complete - stop the 60s inactivity watchdog
	            terminalTransactionComplete = true;
	            stopProcessingHeartbeat();
	            processingActive = false;
	            // Store transaction data for receipt delivery / success screen
	            currentTransactionNo = trxNo;
	            currentPumpNo = pumpNo;
	            currentAuthorizedGrades = authorizedGrades;

	            // Per SF-51, the Receipt/Email choice and address were captured in
	            // kiosk session state *before* pre-auth. Now that the local
	            // Transaction exists, persist the saved preference into the
	            // Transaction record.
	            String choiceToPersist = pendingReceiptChoice;
	            String emailToPersist = pendingReceiptEmail;
	            if (choiceToPersist == null || choiceToPersist.trim().isEmpty()) {
	                // Defensive default: if, for any reason, the session state was
	                // not populated, treat this as "None" to avoid blocking.
	                choiceToPersist = "None";
	                emailToPersist = null;
	            }
	            saveReceiptDeliveryChoice(choiceToPersist, emailToPersist);

	            // Move directly to the success / Fuel at pump step.
	            authorisePump();
        });
    }

	    private void onReceiptDeliveryOptionSelected(BlueReceiptDeliveryPromptFragment.ReceiptDeliveryOption option) {
	        try {
	            Log.i(TAG, "Receipt delivery option selected: " + option);
	            switch (option) {
	                case EMAIL:
	                    // Show email entry screen to collect email address (still
	                    // part of the Receipt step, before pre-auth).
	                    moveTo(emailEntryFragment, true, false, transactionTimeOut);
	                    break;
	                // TEMPORARILY DISABLED: Print receipt functionality (2025-11-26)
	                // Will be re-enabled in future release
	                /*
	                case PRINT:
	                    pendingReceiptChoice = "Print";
	                    pendingReceiptEmail = null;
	                    receiptCapturedForSession = true;
	                    proceedToPreAuthAfterReceiptDecision();
	                    break;
	                */
	                case NONE:
	                    // Save NONE choice in kiosk session state and continue to
	                    // pre-auth. The Transaction record does not yet exist; we
	                    // will persist this choice after pre-auth succeeds.
	                    pendingReceiptChoice = "None";
	                    pendingReceiptEmail = null;
	                    receiptCapturedForSession = true;
	                    proceedToPreAuthAfterReceiptDecision();
	                    break;
	            }
	        } catch (Throwable e) {
	            Log.e(TAG, "Error handling receipt delivery option", e);
	            // On error, default to no receipt and continue with pre-auth to
	            // avoid blocking the user.
	            pendingReceiptChoice = "None";
	            pendingReceiptEmail = null;
	            receiptCapturedForSession = true;
	            proceedToPreAuthAfterReceiptDecision();
	        }
	    }

	    private void onEmailSubmitted(String email) {
	        try {
	            Log.i(TAG, "Email submitted: " + email + " (session-level, before pre-auth)");

	            // The fragment has already validated the email format; keep a
	            // defensive check here in case this method is ever re-used.
	            if (email == null || email.trim().isEmpty()) {
	                Log.e(TAG, "Email address is empty in onEmailSubmitted");
	                notifyEmailSendingFailed("Email address is required");
	                return;
	            }

	            // Save EMAIL choice and email address in kiosk session state. The
	            // Transaction record will be created only after pre-auth is
	            // approved; we will persist these values in pumpAuthorised.
	            pendingReceiptChoice = "Email";
	            pendingReceiptEmail = email;
	            receiptCapturedForSession = true;
	            proceedToPreAuthAfterReceiptDecision();
	        } catch (Throwable e) {
	            Log.e(TAG, "Error in onEmailSubmitted", e);
	            // On error, fall back to no email and continue with pre-auth so we
	            // do not block the transaction flow.
	            pendingReceiptChoice = "None";
	            pendingReceiptEmail = null;
	            receiptCapturedForSession = true;
	            proceedToPreAuthAfterReceiptDecision();
	        }
	    }

	    private void onEmailEntryCancelledOrTimeout() {
	        try {
	            Log.i(TAG, "Email entry cancelled/timeout  defaulting to no email for this session");
	            // Treat cancel/timeout as "no email" for this session and
	            // continue to pre-auth without re-prompting.
	            pendingReceiptChoice = "None";
	            pendingReceiptEmail = null;
	            receiptCapturedForSession = true;
	            proceedToPreAuthAfterReceiptDecision();
	        } catch (Throwable e) {
	            Log.e(TAG, "Error in onEmailEntryCancelledOrTimeout", e);
	            pendingReceiptChoice = "None";
	            pendingReceiptEmail = null;
	            receiptCapturedForSession = true;
	            proceedToPreAuthAfterReceiptDecision();
	        }
	    }

    private void notifyEmailSendingFailed(String errorMessage) {
        try {
            runOnUiThread(() -> {
                if (emailEntryFragment != null) {
                    emailEntryFragment.onEmailSendingFailed(errorMessage);
                }
            });
        } catch (Throwable e) {
            Log.e(TAG, "Error notifying email sending failure", e);
        }
    }

    private void handlePrintReceipt() {
        try {
            Log.i(TAG, "Printing receipt for transaction: " + currentTransactionNo);
            // Fetch receipt data and print in background thread
            new Thread(() -> {
                try {
                    if (getService() != null) {
                        getService().printTransactionReceipt(currentTransactionNo);
                    }
                } catch (Throwable e) {
                    Log.e(TAG, "Error printing receipt", e);
                }
            }).start();
            // Continue with pump authorisation regardless of print result
            authorisePump();
        } catch (Throwable e) {
            Log.e(TAG, "Error in handlePrintReceipt", e);
            // Continue with pump authorisation even if print fails
            authorisePump();
        }
    }

    private void saveReceiptDeliveryChoice(String choice, String email) {
        try {
            Log.i(TAG, "Saving receipt delivery choice: " + choice + " for transaction: " + currentTransactionNo);
            new Thread(() -> {
                try {
                    if (getService() != null) {
                        getService().saveReceiptDeliveryChoice(currentTransactionNo, choice, email);
                        Log.i(TAG, "Receipt delivery choice saved successfully: " + choice);
                    } else {
                        Log.e(TAG, "Service is null, cannot save receipt delivery choice");
                    }
                } catch (Throwable e) {
                    Log.e(TAG, "Error saving receipt delivery choice", e);
                }
            }).start();
        } catch (Throwable e) {
            Log.e(TAG, "Error in saveReceiptDeliveryChoice", e);
        }
    }

	    /**
	     * Called after the user has definitively chosen their receipt preference
	     * (Email/None/Print) for this session. This method advances the step
	     * indicator from "Receipt" to "Pre-auth payment" and moves to the
	     * preAuthFragment, which will in turn start DMG pre-authorisation via the
	     * guarded logic in moveTo.
	     */
	    private void proceedToPreAuthAfterReceiptDecision() {
	        // Ensure the amount is still valid; if not, send the user back.
	        if (amountSelected < 10) {
	            showMessageError("Minimum amount is $10.00");
	            // Set step back to 3 (Enter Amount) when returning from Receipt step
	            if (stepsFragment != null) {
	                stepsFragment.setStep(3);
	            }
	            moveTo(amountFragment, false, false, transactionTimeOut);
	            return;
	        }
	        // Keep userInitiatedPaymentStart / userChoseBankCardFromPaymentMethod as
	        // previously set when leaving the Amount / PaymentMethod screens so
	        // that moveTo(preAuthFragment, ...) can still verify explicit intent.
	        preAuthFragment.setAmount(amountSelected);
	        moveTo(preAuthFragment, true, true, transactionTimeOut);
	    }

    private void authorisePump() {
        try {
            Log.i(TAG, "Authorising pump after receipt delivery");
            transactionSuccessFragment.setTransactionNo(currentTransactionNo);
            transactionSuccessFragment.setPumpNo(currentPumpNo);
            transactionSuccessFragment.setAmount(amountSelected);
            transactionSuccessFragment.setAuthorizedGrades(currentAuthorizedGrades);
            moveTo(transactionSuccessFragment, true, true, timeOut);
        } catch (Throwable e) {
            Log.e(TAG, "Error authorising pump", e);
        }
    }

    @Override
    public void getWhiteCardUserInformation(long externalReference, String im30Reference, AccountCardCapabilities capabilities){
        this.externalReference = externalReference;
        this.im30Reference = im30Reference;
        this.capabilities = capabilities;
        runOnUiThread(() -> {
            if(capabilities != null) {
                odometerFragment.setRequest(capabilities.isValidateOdometer());
                if (capabilities.isPromptVehicle()) {
                    steps.add(3, "Enter vehicle registration");
                    if(capabilities.isPromptOdometer())
                        steps.add(4, "Enter odometer");
                    moveTo(vehicleFragment, true, true, transactionTimeOut);
                }
                else if (capabilities.isPromptOdometer()) {
                    steps.add(3, "Enter odometer");
                    moveTo(odometerFragment, true, true, transactionTimeOut);
                }
                stepsFragment.setupSteps(steps);
            }
        });
    }

    @Override
    public void getRewardCardUserInformation(long externalReference){
        this.externalReference = externalReference;
        runOnUiThread(() -> {
            steps.add(3, rewardText);
            stepsFragment.setupSteps(steps);
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Log.e(TAG, e);
            }
            moveTo(rewardCardPromptFragment, true, true, transactionTimeOut);
        });
    }

    @Override
    public void rewardCardApplied(List<RewardCardDiscount> discounts){
        //transactionSuccessFragment.setLitres(discounts.stream().max(Comparator.comparingLong(p -> p.getCap() == null ? 0 : p.getCap())).get().getCap());
        Optional<Long> maxCap = discounts.stream()
                .map(p -> p.getCap() == null ? 0L : p.getCap())
                .max(Long::compare);

        if (maxCap.isPresent()) {
            transactionSuccessFragment.setLitres(maxCap.get());
        }
        proceedPrepaidTransaction();
    }

    @Override
    public void rewardCardDeclined(String message){
        runOnUiThread(() -> {
            rewardDeclinedFragment.setError(message);
            moveTo(rewardDeclinedFragment, true, false, transactionTimeOut);
        });
    }

    @Override
    public void cardMagneticComplete(String track2){
        startTimer(transactionTimeOut);
        getService().validateRewardCard(externalReference, track2);
    }

    @Override
    public void cardMagneticDeclined(String message){
        if(!message.equals("Card Reader Cancelled")) {
            if(message.equals("Card Reader Timeout"))
                rewardDeclinedFragment.setRepeat(false);
            rewardCardDeclined(message);
        }
    }

    @Override
    public void fuellingStatusUpdate(){
        runOnUiThread(() -> {
            fuelPoints = getService().getConfiguredFuelPoints();
            pumpSelectFragment.updateFuelPoints(fuelPoints);
        });
    }

    @Override
    public boolean onKeyDown(int paramInt, KeyEvent paramKeyEvent) {
        if (accountScanActive) {
            handleAccountScanKey(paramInt, paramKeyEvent);
            return true;
        }

        if (this.optQRCodeEnabled && paramInt != KeyEvent.KEYCODE_ENTER) {
            appBarFragment.showBack(false);
            appBarFragment.showCancel(false);
            char c = (char) paramKeyEvent.getUnicodeChar();
            barcodeBuffer.append(c);

            barcodeHandler.removeCallbacks(barcodeRunnable);
            barcodeHandler.postDelayed(barcodeRunnable, BARCODE_TIMEOUT);
            return true;
        }
        return super.onKeyDown(paramInt, paramKeyEvent);
    }

    public void showMessageError(String message) {
        errorMessageFragment.setErrorMessage(message);
        moveTo(errorMessageFragment, true, false, transactionTimeOut);
    }
}