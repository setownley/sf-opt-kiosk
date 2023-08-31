package com.smartfuel.ui;

import android.content.DialogInterface;
import android.os.Bundle;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;
import android.view.View;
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
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

public class TransactionProcessActivity extends BaseActivity implements IServiceEvents {
    protected String cardType;
    private long currentTrxId;
    private String im30Reference;
    protected long processAmount;
    protected String pumpNo;

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            try {
                TransactionProcessActivity myTransactionProcessActivity = TransactionProcessActivity.this;

                OPTService.LocalBinder localBinder = (OPTService.LocalBinder) binder;

                myTransactionProcessActivity.myOPTService = localBinder.getServiceInstance();
                myTransactionProcessActivity.myOPTService.registerClient(TransactionProcessActivity.this);
                myTransactionProcessActivity.cardType = myTransactionProcessActivity.getIntent().getStringExtra("cardType");

                switch (myTransactionProcessActivity.cardType) {
                    case "WHITECARD":
                        myTransactionProcessActivity.selectedFuelPoint = myTransactionProcessActivity.getIntent().getStringExtra("selectedPump");
                        myTransactionProcessActivity.processingAmount = myTransactionProcessActivity.getIntent().getLongExtra("processAmount", 0L);
                        myTransactionProcessActivity.myOPTService
                                .AuthoriseWhiteCardTransaction(
                                        myTransactionProcessActivity.getIntent().getStringExtra("QRCodeData"),
                                        myTransactionProcessActivity.selectedFuelPoint,
                                        myTransactionProcessActivity.processingAmount);
                        break;
                    case "CARD":
                        break;
                }
            } catch (Exception e) {
                systemError("Transaction Failed", e);
            }


        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {
        }
    };

    OPTService myOPTService;

    protected long processingAmount;

    protected String selectedFuelPoint;

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {

    }

    @Override
    public void customerCardReceiptDataReady(List<CardReceipt> cardReceipts) {

    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context) this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
        setContentView(R.layout.activity_transaction_process);

        Button cancelBtn = (Button) this.findViewById(R.id.cancelBtn);
        Button whitecardDone = (Button) this.findViewById(R.id.doneBtn);
        EditText wcRegoTxt = this.findViewById(R.id.Txt_vehicleRegistration);
        EditText wcOdoTxt = this.findViewById(R.id.Txt_vehicleOdometer);

        whitecardDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String regoTxt = wcRegoTxt.getText().toString().trim();
                String odoTxt = wcOdoTxt.getText().toString().trim();
                //validate the input to ensure not null or empty - alert if left blank
                if(!regoTxt.equals("")){
                    showInstructionLayout();
                    //myOPTService.initialiseWhiteCardTransaction(pumpNo, processAmount,regoTxt ,odoTxt);
                    TransactionProcessActivity.this.myOPTService.validateTransaction(currentTrxId, im30Reference, regoTxt, odoTxt);
                }
                else {
                    showAlertMessage();
                }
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
                Intent intent = new Intent((Context) TransactionProcessActivity.this, HomeActivity.class);
                TransactionProcessActivity.this.startActivity(intent);
                TransactionProcessActivity.this.finish();
            }
        });

        this.pumpNo = getIntent().getStringExtra("selectedPump");
        this.processAmount = getIntent().getLongExtra("trnAmount", 0);
    }

    public void pumpAuthorised(long paramLong, int paramInt) {
        Log.i("pumpAuthorised", "TransactionId: " + String.valueOf(paramLong));
        Log.i("pumpAuthorised", "FuelPointId:" + String.valueOf(paramInt));
        Intent intent = new Intent((Context) this, TransactionSucessActivity.class);
        intent.putExtra("trnId", String.valueOf(paramLong));
        intent.putExtra("fuelPointId", String.valueOf(paramInt));
        startActivity(intent);
        finish();
    }

    public void serviceReady() {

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
        intent.putExtra("CardType",getIntent().getStringExtra("cardType"));
        startActivity(intent);
        finish();
    }

    @Override
    public void cardTransactionInProgress(String pumpNo, long processAmount) {

    }

    @Override
    public void getWhiteCardUserInformation(long externalReference, String im30Reference){
        this.currentTrxId = externalReference;
        this.im30Reference = im30Reference;
        runOnUiThread(() -> {
            showWhitecardLayout();
        });
    }

    private void showAlertMessage(){
        AlertDialog.Builder builder = new AlertDialog.Builder((Context)this);
        builder.setTitle("Vehicle Details").setMessage("Please enter vehicle Registration details").setCancelable(false).setPositiveButton("OK", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface param1DialogInterface, int param1Int) {}
        });
        builder.create().show();
    }

    private void showInstructionLayout(){
        TextView receiptTextView = this.findViewById(R.id.receiptTextView);
        Button doneBtn = this.findViewById(R.id.doneBtn);
        Button cancelBtn = (Button) this.findViewById(R.id.cancelBtn);
        LinearLayout wcRego = this.findViewById(R.id.wc_vehicleRegistration);
        LinearLayout wcOdo = this.findViewById(R.id.wc_vehicleOdometer);
        ImageView logoImageView = this.findViewById(R.id.logoImageView);

        receiptTextView.setText(R.string.qrDescription);
        receiptTextView.setVisibility(View.VISIBLE);
        logoImageView.setVisibility(View.VISIBLE);
        wcRego.setVisibility(View.GONE);
        wcOdo.setVisibility(View.GONE);
        doneBtn.setVisibility(View.GONE);
        cancelBtn.setVisibility(View.GONE);
    }

    private void showWhitecardLayout() {
        LinearLayout wcRego = this.findViewById(R.id.wc_vehicleRegistration);
        LinearLayout wcOdo = this.findViewById(R.id.wc_vehicleOdometer);
        EditText wcRegoTxt = this.findViewById(R.id.Txt_vehicleRegistration);
        ImageView logoImageView = this.findViewById(R.id.logoImageView);

        TextView receiptTextView = this.findViewById(R.id.receiptTextView);
        Button doneBtn = this.findViewById(R.id.doneBtn);
        Button cancelBtn = (Button) this.findViewById(R.id.cancelBtn);

        wcRegoTxt.setShowSoftInputOnFocus(true);
        wcRegoTxt.setFocusable(true);
        wcRegoTxt.setFocusableInTouchMode(true);
        wcRegoTxt.requestFocus();

        receiptTextView.setVisibility(View.GONE);
        logoImageView.setVisibility(View.GONE);

        wcRego.setVisibility(View.VISIBLE);
        wcOdo.setVisibility(View.VISIBLE);
        doneBtn.setVisibility(View.VISIBLE);
        cancelBtn.setVisibility(View.VISIBLE);
    }
}
