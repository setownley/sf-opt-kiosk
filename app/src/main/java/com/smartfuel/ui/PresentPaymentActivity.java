package com.smartfuel.ui;

import android.content.DialogInterface;
import android.os.Bundle;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.smartfuel.R;
import com.smartfuel.service.models.kiosk.response.UserResponse;
import com.smartfuel.service.models.transaction.CardReceipt;
import com.smartfuel.service.models.transaction.WhiteCardReceipt;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.IServiceEvents;

import org.apache.commons.validator.routines.EmailValidator;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParseException;
import java.util.List;
import java.util.Locale;

public class PresentPaymentActivity extends BaseActivity implements IServiceEvents {
    protected String cardType = "CARD";
    protected Handler myHandler;
    protected OPTService myOPTService;
    protected Runnable myRunnable;
    protected long processAmount;
    protected String pumpNo;
    protected String userQRCode = "";
    private long currentTrxId;
    private String whitecardStatus;
    private ServiceConnection mConnection = new ServiceConnection() {

        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder) binder;
            PresentPaymentActivity.this.myOPTService = localBinder.getServiceInstance();

            try {
                PresentPaymentActivity.this.myOPTService.registerClient(PresentPaymentActivity.this);

                // service will raise an event when the IM30 Terminal responds. Event will navigate user to transaction in progress screen.
                if (myOPTService.getWhitecardStatus().equals("disabled")) // only send the default card message to the IM30 if whitecards are not supported
                    myOPTService.initialiseTransaction(pumpNo, processAmount);

                /*
                 *If whitecards are enabled - ask user to select card payment type: Bank Card or Whitecard
                 * Are you paying using a Fleet card? Yes/No buttons
                 * No Button - Initialise the IM30 for standard bank card transaction : Normal process
                 * Yes Button - Show the Rego and Odometer fields for capture and send WhiteCard IM30 Message
                 * */
                if (myOPTService.getWhitecardStatus().equals("enabled")) {
                    showWhitecardInputs();
                }
            } catch (Exception e) {
                systemError("Service Unavailable", e);
            }
        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {
        }
    };

    private long trnAmountConversion(String stringAmount) {
        NumberFormat numberFormat = NumberFormat.getNumberInstance(Locale.US);
        long longAmount = 0L;
        if (numberFormat instanceof DecimalFormat)
            ((DecimalFormat) numberFormat).setParseBigDecimal(true);
        try {
            longAmount = numberFormat.parse(stringAmount.replaceAll("[^\\d]", "")).longValue();
        } catch (ParseException parseException) {
            startActivity(new Intent((Context) this, PumpSelectActivity.class));
            finish();
        }
        return longAmount;
    }

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {
    }

    @Override
    public void customerCardReceiptDataReady(List<CardReceipt> cardReceipts) {

    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context) this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
        setContentView(R.layout.activity_present_payment);

        Button cancelBtn = (Button) this.findViewById(R.id.cancelBtn);
        Button whitecardNo = (Button) this.findViewById(R.id.wc_no);
        Button whitecardYes = (Button) this.findViewById(R.id.wc_yes);
        Button whitecardDone = (Button) this.findViewById(R.id.doneBtn);
        EditText wcRegoTxt = this.findViewById(R.id.Txt_vehicleRegistration);
        EditText wcOdoTxt = this.findViewById(R.id.Txt_vehicleOdometer);

        whitecardDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                    String regoTxt = wcRegoTxt.getText().toString().trim();
                    String odoTxt = wcOdoTxt.getText().toString().trim();
                    //validate the input to ensure not null or empty - alert if left blank
                    if(!regoTxt.equals("") && !odoTxt.equals("")){
                        showInstructionLayout();
                        myOPTService.initialiseWhiteCardTransaction(pumpNo, processAmount,regoTxt ,odoTxt);
                    }
                    else {
                        showAlertMessage();
                    }

                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }
        });
        whitecardNo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                    hideWhitecardInputs();
                    myOPTService.initialiseTransaction(pumpNo, processAmount);
                } catch (InterruptedException e) {
                    systemError("Service Unavailable", e);
                }
            }
        });

        whitecardYes.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // show the input fields for vehicle registration and odometer
                showWhitecardLayout();


            }
        });
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    myOPTService.cancelCardTransaction(pumpNo);
                } catch (InterruptedException e) {
                    systemError("Service Unavailable", e);
                }
                Intent intent = new Intent((Context) PresentPaymentActivity.this, HomeActivity.class);
                PresentPaymentActivity.this.startActivity(intent);
                PresentPaymentActivity.this.finish();
            }
        });

        this.pumpNo = getIntent().getStringExtra("selectedPump");
        this.processAmount = trnAmountConversion(getIntent().getStringExtra("trnAmount"));

    }
private void showAlertMessage(){
    AlertDialog.Builder builder = new AlertDialog.Builder((Context)this);
    builder.setTitle("Vehicle Details").setMessage("Please enter both Registration and Odometer details").setCancelable(false).setPositiveButton("OK", new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface param1DialogInterface, int param1Int) {}
    });
    builder.create().show();
}
    private void showWhitecardInputs() {

        ImageView fleetcardImg = this.findViewById(R.id.fleetCard);
        TextView paymentInstruction = this.findViewById(R.id.paymentInstruction);
        LinearLayout wcGroup = this.findViewById(R.id.wcQuestionGroup);

        // make the Fleetcard image visible
        fleetcardImg.setVisibility(View.VISIBLE);
        // show the fleetcard yes/no question
        paymentInstruction.setText(R.string.wc_instruction);
        //show the fleetcard yes/no buttons
        wcGroup.setVisibility(View.VISIBLE);


    }
    private void showInstructionLayout(){
        TextView paymentInstruction = this.findViewById(R.id.paymentInstruction);
        Button doneBtn = this.findViewById(R.id.doneBtn);
        LinearLayout wcRego = this.findViewById(R.id.wc_vehicleRegistration);
        LinearLayout wcOdo = this.findViewById(R.id.wc_vehicleOdometer);

        paymentInstruction.setText(R.string.qrDescription);
        paymentInstruction.setVisibility(View.VISIBLE);
        wcRego.setVisibility(View.GONE);
        wcOdo.setVisibility(View.GONE);
        doneBtn.setVisibility(View.GONE);
    }
    private void showWhitecardLayout() {
        LinearLayout wcRego = this.findViewById(R.id.wc_vehicleRegistration);
        LinearLayout wcOdo = this.findViewById(R.id.wc_vehicleOdometer);
        EditText wcRegoTxt = this.findViewById(R.id.Txt_vehicleRegistration);

        ImageView fleetcardImg = this.findViewById(R.id.fleetCard);
        ImageView bankcardImg = this.findViewById(R.id.bankCard);
        TextView paymentInstruction = this.findViewById(R.id.paymentInstruction);
        LinearLayout wcGroup = this.findViewById(R.id.wcQuestionGroup);
        Button doneBtn = this.findViewById(R.id.doneBtn);


        wcRegoTxt.setShowSoftInputOnFocus(true);
        wcRegoTxt.setFocusable(true);
        wcRegoTxt.setFocusableInTouchMode(true);
        wcRegoTxt.requestFocus();

        bankcardImg.setVisibility(View.GONE);
        paymentInstruction.setVisibility(View.GONE);
        wcGroup.setVisibility(View.GONE);

        fleetcardImg.setVisibility(View.VISIBLE);
        wcRego.setVisibility(View.VISIBLE);
        wcOdo.setVisibility(View.VISIBLE);
        doneBtn.setVisibility(View.VISIBLE);


    }

    private void hideWhitecardInputs() {

        ImageView fleetcardImg = this.findViewById(R.id.fleetCard);
        TextView paymentInstruction = this.findViewById(R.id.paymentInstruction);
        LinearLayout wcGroup = this.findViewById(R.id.wcQuestionGroup);

        // make the Fleetcard image visible
        fleetcardImg.setVisibility(View.GONE);
        // show the fleetcard yes/no question
        paymentInstruction.setText(R.string.qrDescription);
        //show the fleetcard yes/no buttons
        wcGroup.setVisibility(View.GONE);


    }

    public boolean onKeyDown(int paramInt, KeyEvent paramKeyEvent) {
        char c = (char) paramKeyEvent.getUnicodeChar();
        if (c == '|') {
            //this.myHandler.removeCallbacks(this.myRunnable);
            try {
                myOPTService.cancelCardTransaction(this.pumpNo);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            Intent intent = new Intent((Context) this, TransactionProcessActivity.class);
            this.cardType = "WHITECARD";
            intent.putExtra("cardType", "WHITECARD");
            intent.putExtra("selectedPump", this.pumpNo);
            intent.putExtra("processAmount", this.processAmount);
            intent.putExtra("QRCodeData", this.userQRCode);
            startActivity(intent);
            finish();
        } else if (paramInt != 59) {
            this.userQRCode += c;
        }
        return true;
    }

    public boolean onKeyUp(int paramInt, KeyEvent paramKeyEvent) {
        return true;
    }

    public void pumpAuthorised(long paramLong, int paramInt) {
    }

    public void serviceReady() {
        Intent intent = new Intent((Context) this, HomeActivity.class);
        startActivity(intent);
        finish();
    }

    public void systemError(String paramString, Throwable paramThrowable) {
        Log.e("TransactionActivity", "SystemError", paramThrowable);
        StringWriter stringWriter = new StringWriter();
        paramThrowable.printStackTrace(new PrintWriter(stringWriter));
        Intent intent = new Intent((Context) this, SystemErrorActivity.class);
        intent.putExtra("ErrorMessage", paramString);
        intent.putExtra("ErrorStackTrace", stringWriter.toString());
        startActivity(intent);
        finish();
    }

    public void whiteCardUserRejected(UserResponse paramUserResponseResponse) {
    }

    @Override
    public void cardTransactionDeclined(String bankResponse, String cardMask) {
        Intent intent = new Intent((Context) this, TransactionDeclinedActivity.class);
        intent.putExtra("CardSignature", cardMask);
        intent.putExtra("BankResponse", bankResponse);
        startActivity(intent);
        finish();

    }

    @Override
    public void cardTransactionInProgress(String pumpNo, long processAmount) {
        Intent intent = new Intent((Context) this, TransactionProcessActivity.class);
        intent.putExtra("cardType", "CARD");
        intent.putExtra("selectedPump", this.pumpNo);
        intent.putExtra("processAmount", this.processAmount);
        startActivity(intent);
        finish();
    }
}
