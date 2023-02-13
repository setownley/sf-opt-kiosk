package com.smartfuel.ui;

import android.os.Bundle;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.widget.TextView;

import com.smartfuel.service.OPTService;
import com.smartfuel.R;

public class TransactionSucessActivity extends BaseActivity {
    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)binder;
            TransactionSucessActivity.this.myOPTService = localBinder.getServiceInstance();
        }

        public void onServiceDisconnected(ComponentName componentName) {}
    };

    OPTService myOPTService;

    protected void onCreate(Bundle paramBundle) {
        String str3;
        super.onCreate(paramBundle);
        setContentView(R.layout.activity_transaction_sucess);
        TextView transactionInfoView = findViewById(R.id.textTransactionInfo);
        TextView proceedPumpView = findViewById(R.id.textProceedtoPump);

        transactionInfoView.setText(String.format("Transaction #\n%s", new Object[] { getIntent().getStringExtra("trnId") }));
        proceedPumpView.setText(String.format("Proceed to pump %s for fuelling.", new Object[] { getIntent().getStringExtra("fuelPointId") }));
        (new Handler()).postDelayed(new Runnable() {
            public void run() {
                Intent intent = new Intent((Context)TransactionSucessActivity.this, HomeActivity.class);
                TransactionSucessActivity.this.startActivity(intent);
                TransactionSucessActivity.this.finish();
            }
        },15000L);
    }
}

