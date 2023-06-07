package com.smartfuel.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.widget.TextView;

import com.smartfuel.BuildConfig;
import com.smartfuel.R;

public class SystemErrorActivity extends BaseActivity {

    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(R.layout.activity_system_error);
        TextView textView = (TextView)findViewById(R.id.errorTextView);
        if (BuildConfig.DEBUG) {
            textView.setText(getIntent().getStringExtra("ErrorMessage") + "\n" + getIntent().getStringExtra("ErrorStackTrace"));
        } else {
            textView.setText(getIntent().getStringExtra("ErrorMessage"));
        }
        textView.setText(getIntent().getStringExtra("ErrorMessage"));
        //Attempt to restart the application by navigating to the startup activity
        (new Handler()).postDelayed(new Runnable() {
            public void run() {
                Intent intent = new Intent((Context)SystemErrorActivity.this, HomeActivity.class);
                SystemErrorActivity.this.startActivity(intent);
                SystemErrorActivity.this.finish();
            }
        },15000L);
    }
}
