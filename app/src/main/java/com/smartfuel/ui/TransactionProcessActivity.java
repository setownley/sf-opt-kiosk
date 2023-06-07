package com.smartfuel.ui;

import android.os.Bundle;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;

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
}
