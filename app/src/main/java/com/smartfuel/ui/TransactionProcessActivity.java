package com.smartfuel.ui;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;

import com.smartfuel.R;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

public class TransactionProcessActivity extends BaseActivity implements IServiceEvents {
    protected String cardType;

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName param1ComponentName, IBinder param1IBinder) {
            TransactionProcessActivity transactionProcessActivity1;
            byte b;
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)param1IBinder;
            TransactionProcessActivity.this.myOPTService = localBinder.getServiceInstance();
            TransactionProcessActivity.this.myOPTService.registerClient((Activity)TransactionProcessActivity.this);
            TransactionProcessActivity transactionProcessActivity2 = TransactionProcessActivity.this;
            transactionProcessActivity2.cardType = transactionProcessActivity2.getIntent().getStringExtra("cardType");

            switch (TransactionProcessActivity.this.cardType)
            {
                case "WHITECARD":
                    transactionProcessActivity1 = TransactionProcessActivity.this;
                    transactionProcessActivity1.selectedFuelPoint = transactionProcessActivity1.getIntent().getStringExtra("selectedPump");
                    transactionProcessActivity1 = TransactionProcessActivity.this;
                    transactionProcessActivity1.processingAmount = transactionProcessActivity1.getIntent().getLongExtra("processAmount", 0L);
                    TransactionProcessActivity.this.myOPTService.AuthoriseWhiteCardTransaction(TransactionProcessActivity.this.getIntent().getStringExtra("QRCodeData"), TransactionProcessActivity.this.selectedFuelPoint, TransactionProcessActivity.this.processingAmount);
                    break;
                case "CARD":
                    break;
            }

        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {}
    };

    OPTService myOPTService;

    protected long processingAmount;

    protected String selectedFuelPoint;

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {
        throw new UnsupportedOperationException("Cannot manage receipts from this screen.");
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context)this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
        setContentView(R.layout.activity_transaction_process);
    }

    public void pumpAuthorised(long paramLong, int paramInt) {
        Log.i("pumpAuthorised", "TransactionId: " + String.valueOf(paramLong));
        Log.i("pumpAuthorised", "FuelPointId:" + String.valueOf(paramInt));
        Intent intent = new Intent((Context)this, TransactionSucessActivity.class);
        intent.putExtra("trnId", String.valueOf(paramLong));
        intent.putExtra("fuelPointId", String.valueOf(paramInt));
        startActivity(intent);
        finish();
    }

    public void serviceReady() {
        throw new UnsupportedOperationException("Cannot manage service state from this screen.");
    }

    public void systemError(String paramString, Throwable paramThrowable) {
        Log.e("TransactionActivity", "SystemError", paramThrowable);
        StringWriter stringWriter = new StringWriter();
        paramThrowable.printStackTrace(new PrintWriter(stringWriter));
        Intent intent = new Intent((Context)this, SystemErrorActivity.class);
        intent.putExtra("ErrorMessage", paramString);
        intent.putExtra("ErrorStackTrace", stringWriter.toString());
        startActivity(intent);
        finish();
    }

    public void whiteCardUserRejected(UserResponse paramUserResponse) {
        Log.e("whiteCardUserRejected", "{FirstName} {LastName} your transaction for {AccountName} has not been authorised.");
    }
}
