package com.visionpay.opt;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextClock;

import androidx.appcompat.app.AppCompatActivity;


public class SplashActivity extends AppCompatActivity {

    TextClock textClock, textAmPm, textDate;

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        textClock = findViewById(R.id.textClockId);
        textAmPm = findViewById(R.id.textAmPmId);
        textDate = findViewById(R.id.textDateId);
        textClock.setTextColor(Color.WHITE);
        textAmPm.setTextColor(Color.WHITE);
        textDate.setTextColor(Color.WHITE);
    }

    public void onClickScreen(View v) {
        Intent i = new Intent(SplashActivity.this, PumpSelection.class);
        startActivity(i);
    }
}
