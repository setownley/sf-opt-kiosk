package com.smartfuel.ui.blue;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.smartfuel.R;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.logger.Log;
import com.smartfuel.service.models.forecourt.FuelPoint;
import com.smartfuel.service.models.kiosk.response.AccountCardCapabilities;
import com.smartfuel.service.sqlite.models.RewardCardDiscount;
import com.smartfuel.ui.BaseActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class BlueTransactionActivity extends BaseActivity implements IServiceEvents {

    private final String TAG = this.getClass().getSimpleName();

    BlueAppBarFragment appBarFragment;
    BlueStepIndicatorFragment stepsFragment;
    BluePumpSelectFragment pumpSelectFragment;
    BlueAmountFragment amountFragment;
    BluePreAuthFragment preAuthFragment;
    BlueTransactionProcessFragment transactionProcessFragment;
    BlueTransactionDeclinedFragment transactionDeclinedFragment;
    BlueVehicleFragment vehicleFragment;
    BlueOdometerFragment odometerFragment;
    BlueTransactionSuccessFragment transactionSuccessFragment;
    BlueRewardCardFragment rewardCardFragment;
    BlueRewardDeclinedFragment rewardDeclinedFragment;
    BlueRewardSuccessFragment rewardSuccessFragment;

    long timeOut = 15000L;
    long transactionTimeOut = 65000L;

    private ArrayList<FuelPoint> fuelPoints;
    private FuelPoint pumpSelected = null;
    private int amountSelected = 0;
    private String rewardText;

    protected long externalReference;
    protected String im30Reference;
    protected AccountCardCapabilities capabilities;

    protected List<String> steps = new ArrayList<>(Arrays.asList(
        "Select pump",
        "Enter $ amount",
        "Pre-auth payment",
        "Fuel up at selected pump",
        "Return here for a receipt"
    ));

    private void setupTimeOut(){
        setupTimer(timeOut, () -> {
            cancelTransaction(false);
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

        String tintColor = getService().getConfiguration("tint_color", "#1A588E");
        int tintColorInt = Color.parseColor(tintColor);

        String logoUrl = getService().getConfiguration("logo_url", "");

        appBarFragment = (BlueAppBarFragment) getSupportFragmentManager()
                .findFragmentById(R.id.fragment_custom_app_bar);

        if (appBarFragment != null) {
            appBarFragment.setBackClickListener(v -> {
                backTransaction();
            });
            appBarFragment.setCancelClickListener(v -> {
                cancelTransaction(true);
            });

            appBarFragment.setTintColor(tintColor);

            appBarFragment.setLogo(logoUrl);
        }

        stepsFragment = new BlueStepIndicatorFragment(steps, tintColorInt);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.replace(R.id.fragment_steps, stepsFragment);

        fuelPoints = getService().getConfiguredFuelPoints();
        pumpSelectFragment = new BluePumpSelectFragment(tintColorInt, fuelPoints);
        pumpSelectFragment.setOnItemClickListener((param1View, param1Int) -> {
            pumpSelected = fuelPoints.get(param1Int);
            moveTo(amountFragment, true, true, timeOut);
        });
        transaction.replace(R.id.fragment_container, pumpSelectFragment);
        transaction.commit();

        int maxMoney = Integer.parseInt(getService().getConfiguration("max_amount", "999999"));
        boolean showQuickFuel = !getService().getConfiguration("show_quickfuel", "hide").equals("hide");
        int amountQuickFuel = Integer.parseInt(getService().getConfiguration("quickfuel_amount", "500"));
        amountFragment = new BlueAmountFragment(tintColorInt, maxMoney, showQuickFuel, amountQuickFuel, amount ->{
            amountSelected = amount;
            if(amountSelected < 10){
                showAlertDialog("Invalid amount", "Minimum amount is $10.00");
                return;
            }
            preAuthFragment.setAmount(amountSelected);
            moveTo(preAuthFragment, true, true, transactionTimeOut);
        });

        boolean showAmex = !getService().getConfiguration("show_amex", "hide").equals("hide");
        boolean showWhiteCard = !getService().getConfiguration("show_whitecard", "hide").equals("hide");
        String whiteCardURL = getService().getConfiguration("whitecard_url", "");
        preAuthFragment = new BluePreAuthFragment(tintColorInt, showAmex, showWhiteCard, whiteCardURL);

        transactionProcessFragment = new BlueTransactionProcessFragment(tintColorInt, logoUrl);
        transactionDeclinedFragment = new BlueTransactionDeclinedFragment(tintColorInt, logoUrl, new BlueTransactionDeclinedFragment.DeclinedListener() {
            @Override
            public void onTimeOut() {
                runOnUiThread(() -> {
                    moveTo(preAuthFragment, false, false, transactionTimeOut);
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
                    showAlertDialog("Vehicle Details", "Vehicle Registration is invalid.");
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
                    showAlertDialog("Vehicle Details", "Odometer is invalid.");
                else {
                    getService().validateTransaction(externalReference, im30Reference, capabilities);
                    moveTo(transactionProcessFragment, true, false, transactionTimeOut);
                }
            });
        });

        transactionSuccessFragment = new BlueTransactionSuccessFragment(tintColorInt, ()->{
            cancelTransaction(true);
        });

        rewardText = getService().getConfiguration("reward_text", "Reward Card");
        boolean showQr = !getService().getConfiguration("show_qr", "hide").equals("hide");
        String qrUrl = getService().getConfiguration("qr_url", "");
        String rewardUrl = getService().getConfiguration("reward_url", "");
        rewardCardFragment = new BlueRewardCardFragment(tintColorInt, rewardText, showQr, qrUrl, rewardUrl, () -> {
            proceedPrepaidTransaction();
        });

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

        rewardSuccessFragment = new BlueRewardSuccessFragment(tintColorInt, rewardText, () -> {
            proceedPrepaidTransaction();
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
        startTimer(timeOut);
        FragmentManager fragmentManager = getSupportFragmentManager();

        Fragment currentFragment = fragmentManager.findFragmentById(R.id.fragment_container);

        try {
            if(fragment == preAuthFragment){
                getService().initialiseTransaction(getPumpNo(), amountSelected * 100);
            }
            else if (fragment == rewardCardFragment){
                getService().initialiseMagnetic();
            }
            if(fragment == rewardCardFragment || fragment == rewardDeclinedFragment|| fragment == rewardSuccessFragment
                    || fragment == vehicleFragment || (fragment == odometerFragment && capabilities != null && !capabilities.isPromptVehicle()))
                appBarFragment.showBack(false);
            else
                appBarFragment.showBack(true);
            if(fragment == transactionSuccessFragment){
                appBarFragment.showBack(false);
                appBarFragment.showCancel(false);
            }

            if (fragment == transactionProcessFragment || fragment == transactionDeclinedFragment){
                appBarFragment.getView().setVisibility(View.GONE);
                stepsFragment.getView().setVisibility(View.GONE);
            }
            else{
                appBarFragment.getView().setVisibility(View.VISIBLE);
                stepsFragment.getView().setVisibility(View.VISIBLE);
            }
            if (currentFragment != null) {
                if (currentFragment == preAuthFragment && fragment != transactionProcessFragment) {
                    getService().cancelCardTransaction(getPumpNo());
                }
                if (currentFragment == rewardCardFragment) {
                    getService().cancelCardTransaction();
                }
                if(currentFragment == transactionDeclinedFragment && fragment == transactionDeclinedFragment){
                    return;
                }
                if(currentFragment == rewardDeclinedFragment && fragment == rewardDeclinedFragment){
                    return;
                }
            }

            FragmentTransaction transaction = fragmentManager.beginTransaction();
            if(forward) {
                if(moveStep)
                    stepsFragment.nextStep();
                transaction.setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left, R.anim.slide_in_right, R.anim.slide_out_left);
            }
            else {
                if(moveStep)
                    stepsFragment.previousStep();
                transaction.setCustomAnimations(R.anim.slide_in_left, R.anim.slide_out_right, R.anim.slide_in_left, R.anim.slide_out_right);
            }
            transaction.replace(R.id.fragment_container, fragment);
            transaction.addToBackStack(null);
            transaction.commitAllowingStateLoss();
        } catch (InterruptedException e) {
            systemError(TAG, e);
        }
    }

    private void cancelTransaction(boolean removeTimer){
        if(removeTimer)
            removeTimer();

        FragmentManager fragmentManager = getSupportFragmentManager();
        Fragment currentFragment = fragmentManager.findFragmentById(R.id.fragment_container);

        if (currentFragment != null) {
            if (currentFragment == preAuthFragment) {
                try {
                    getService().cancelCardTransaction(getPumpNo());
                } catch (InterruptedException e) {
                    Log.e(TAG, e);
                }
            }
            else if (currentFragment == rewardCardFragment) {
                try {
                    getService().cancelCardTransaction();
                } catch (InterruptedException e) {
                    Log.e(TAG, e);
                }
            }
            else if (currentFragment == transactionProcessFragment){
                systemError(TAG, new Exception("Transaction Timed Out"));
                return;
            }
        }

        Intent intent = new Intent(this, BlueHomeActivity.class);
        this.startActivity(intent);
        this.finish();
    }

    private void backTransaction(){
        FragmentManager fragmentManager = getSupportFragmentManager();
        Fragment currentFragment = fragmentManager.findFragmentById(R.id.fragment_container);

        if (currentFragment != null) {
            if (currentFragment == pumpSelectFragment) {
                cancelTransaction(true);
            }
            else if (currentFragment == amountFragment) {
                moveTo(pumpSelectFragment, false, true, timeOut);
            }
            else if (currentFragment == preAuthFragment) {
                moveTo(amountFragment,false, true, timeOut);
            }
            else if (currentFragment == odometerFragment) {
                if(capabilities != null && capabilities.isPromptVehicle())
                    moveTo(vehicleFragment,false, true, timeOut);
            }
        }
    }

    @Override
    public void systemError(String paramString, Throwable paramThrowable) {
        //TODO call error screen
        Log.e(paramString, paramThrowable);
    }

    @Override
    public void serviceReady() {
        runOnUiThread(() -> {
            cancelTransaction(true);
        });
    }

    @Override
    public void cardTransactionDeclined(String bankResponse, String cardMask) {
        runOnUiThread(() -> {
            transactionDeclinedFragment.setBankResponse(bankResponse);
            moveTo(transactionDeclinedFragment, true, false, transactionTimeOut);
        });
    }

    @Override
    public void cardTransactionInProgress(String pumpNo, long processAmount) {
        runOnUiThread(() ->{
            moveTo(transactionProcessFragment, true, false, transactionTimeOut);
        });
    }

    @Override
    public void pumpAuthorised(long trxNo, int pumpNo, String[] authorizedGrades) {
        runOnUiThread(() -> {
            transactionSuccessFragment.setTransactionNo(trxNo);
            transactionSuccessFragment.setPumpNo(pumpNo);
            transactionSuccessFragment.setAmount(amountSelected);
            //transactionSuccessFragment.setauthorizedGrades(authorizedGrades);//TODO show
            moveTo(transactionSuccessFragment, true, true, timeOut);
        });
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
            moveTo(rewardCardFragment, true, true, transactionTimeOut);
        });
    }

    @Override
    public void rewardCardApplied(List<RewardCardDiscount> discounts){
        runOnUiThread(() -> {
            rewardSuccessFragment.setLitres(discounts.stream().max(Comparator.comparingLong(p -> p.getCap() == null ? 0 : p.getCap())).get().getCap());
            moveTo(rewardSuccessFragment, true, false, transactionTimeOut);
        });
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

    public void showAlertDialog(String title, String message) {
        startTimer(transactionTimeOut);
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(title).setMessage(message).setCancelable(false).setPositiveButton("OK", (param1DialogInterface, param1Int) -> {});
        builder.create().show();
    }
}