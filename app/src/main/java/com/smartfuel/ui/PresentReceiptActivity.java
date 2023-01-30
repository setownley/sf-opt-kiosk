package com.smartfuel.ui;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;

import com.smartfuel.R;

public class PresentReceiptActivity extends BaseActivity {
    protected String cardType = "CARD";

    protected Handler myHandler;

    protected Runnable myRunnable;

    String userQRCode = "";

    public void onCancelClick(View paramView) {
        startActivity(new Intent((Context)this, HomeActivity.class));
        finish();
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        setContentView(R.layout.activity_present_receipt);
        Handler handler = new Handler();
        this.myHandler = handler;
        Runnable runnable = new Runnable() {
            public void run() {
                Intent intent = new Intent((Context)PresentReceiptActivity.this, HomeActivity.class);
                PresentReceiptActivity.this.startActivity(intent);
                PresentReceiptActivity.this.finish();
            }
        };
        this.myRunnable = runnable;
        handler.postDelayed(runnable, 15000L);
    }

    public void onDebugClick(View paramView) {
        this.userQRCode = "{\"user\":\"b91aaf7d-dfc0-4866-97b7-e039d240fec7\",\"vehicleRegistration\":\"Yrf-18g\",\"vehicleOdometer\":\"555231\"}";
        Intent intent = new Intent((Context)this, ReceiptProcessActivity.class);
        this.cardType = "WHITECARD";
        intent.putExtra("QRCodeData", this.userQRCode);
        intent.putExtra("cardType", this.cardType);
        startActivity(intent);
        finish();
    }

    public boolean onKeyDown(int paramInt, KeyEvent paramKeyEvent) {
        char c = (char)paramKeyEvent.getUnicodeChar();
        if (c == '|') {
            this.myHandler.removeCallbacks(this.myRunnable);
            Intent intent = new Intent((Context)this, ReceiptProcessActivity.class);
            this.cardType = "WHITECARD";
            intent.putExtra("QRCodeData", this.userQRCode);
            intent.putExtra("cardType", this.cardType);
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
}
