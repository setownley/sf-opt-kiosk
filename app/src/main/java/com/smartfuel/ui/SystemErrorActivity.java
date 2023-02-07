package com.smartfuel.ui;

import android.os.Bundle;
import android.os.Handler;
import android.widget.TextView;

import com.smartfuel.BuildConfig;
import com.smartfuel.R;

public class SystemErrorActivity extends BaseActivity {
    protected Handler myHandler;

    protected Runnable myRunnable;

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        setContentView(R.layout.activity_system_error);
        TextView textView = (TextView)findViewById(R.id.errorTextView);
        if (BuildConfig.DEBUG) {
            textView.setText(getIntent().getStringExtra("ErrorMessage") + "\n" + getIntent().getStringExtra("ErrorStackTrace"));
        } else {
            textView.setText(getIntent().getStringExtra("ErrorMessage"));
        }
    }
}
