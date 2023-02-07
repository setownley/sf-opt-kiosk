package com.smartfuel.ui;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;

import com.smartfuel.R;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.IServiceEvents;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParseException;
import java.util.List;
import java.util.Locale;

public class PresentPaymentActivity extends BaseActivity implements IServiceEvents {
    protected String cardType = "CARD";

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName param1ComponentName, IBinder param1IBinder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)param1IBinder;
            PresentPaymentActivity.this.myOPTService = localBinder.getServiceInstance();
        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {}
    };

    protected Handler myHandler;

    protected OPTService myOPTService;

    protected Runnable myRunnable;

    protected long processAmount;

    protected String pumpNo;

    protected String userQRCode = "";

    private long trnAmountConversion(String paramString) {
        NumberFormat numberFormat = NumberFormat.getNumberInstance(Locale.US);
        long l = 0L;
        if (numberFormat instanceof DecimalFormat)
            ((DecimalFormat)numberFormat).setParseBigDecimal(true);
        try {
            long l1 = numberFormat.parse(paramString.replaceAll("[^\\d]", "")).longValue();
            l = l1;
        } catch (ParseException parseException) {
            startActivity(new Intent((Context)this, PumpSelectActivity.class));
            finish();
        }
        return l;
    }

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {}

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context)this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
        setContentView(R.layout.activity_present_payment);

        Button cancelBtn = (Button)this.findViewById(R.id.cancelBtn);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        this.pumpNo = getIntent().getStringExtra("selectedPump");
        this.processAmount = trnAmountConversion(getIntent().getStringExtra("trnAmount"));

        Button debugBtn = (Button)this.findViewById(R.id.debugBtn);
        debugBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v)
            {
                //userQRCode = "{\"user\":\"a14fa6ab-a054-4f0b-bae6-258b6cc38fcf\",\"vehicleRegistration\":\"OUP9452\",\"vehicleOdometer\":\"32659265\"}";
                userQRCode = "{\"user\":\"b91aaf7d-dfc0-4866-97b7-e039d240fec7\",\"vehicleRegistration\":\"Yrf-18g\",\"vehicleOdometer\":\"555231\"}";
                Intent i = new Intent(PresentPaymentActivity.this, TransactionProcessActivity.class);
                i.putExtra("cardType", "WHITECARD");
                i.putExtra("selectedPump", pumpNo);
                i.putExtra("processAmount", processAmount);
                i.putExtra("QRCodeData", userQRCode);
                startActivity(i);
            }
        });

        Handler handler = new Handler();
        this.myHandler = handler;
        Runnable runnable = new Runnable() {
            public void run() {
                Intent intent = new Intent((Context)PresentPaymentActivity.this, HomeActivity.class);
                PresentPaymentActivity.this.startActivity(intent);
                PresentPaymentActivity.this.finish();
            }
        };
        this.myRunnable = runnable;
        handler.postDelayed(runnable, 15000L);
    }

    public boolean onKeyDown(int paramInt, KeyEvent paramKeyEvent) {
        char c = (char)paramKeyEvent.getUnicodeChar();
        if (c == '|') {
            this.myHandler.removeCallbacks(this.myRunnable);
            Intent intent = new Intent((Context)this, TransactionProcessActivity.class);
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

    public void pumpAuthorised(long paramLong, int paramInt) {}

    public void serviceReady() {}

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

    public void whiteCardUserRejected(UserResponse paramUserResponse) {}
}
