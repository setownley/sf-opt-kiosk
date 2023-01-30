package com.smartfuel.ui;

import android.os.Bundle;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;
import android.widget.TextView;

import com.smartfuel.service.OPTService;
import com.smartfuel.R;

public class TransactionSucessActivity extends BaseActivity {
    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName param1ComponentName, IBinder param1IBinder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)param1IBinder;
            TransactionSucessActivity.this.myOPTService = localBinder.getServiceInstance();
        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {}
    };

    OPTService myOPTService;

    protected void onCreate(Bundle paramBundle) {
        String str3;
        super.onCreate(paramBundle);
        setContentView(R.layout.activity_transaction_sucess);
        TextView textView1 = (TextView)findViewById(R.id.textTransactionInfo);
        TextView textView2 = (TextView)findViewById(R.id.textProceedtoPump);

        textView1.setText(String.format("Transaction #\n%s", new Object[] { getIntent().getStringExtra("trnId") }));
        textView2.setText(String.format("Proceed to pump %s for fuelling.", new Object[] { getIntent().getStringExtra("fuelPointId") }));
        (new Handler()).postDelayed(new Runnable() {
            public void run() {
                Intent intent = new Intent((Context)TransactionSucessActivity.this, HomeActivity.class);
                TransactionSucessActivity.this.startActivity(intent);
                TransactionSucessActivity.this.finish();
            }
        },15000L);
    }
}

