package com.smartfuel.ui;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

public abstract class BaseActivity extends AppCompatActivity {
    private View mDecorView;

    private void hideSystemUI() {
        this.mDecorView.setSystemUiVisibility(6022);
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        this.mDecorView = getWindow().getDecorView();
        hideSystemUI();
    }

    protected void onResume() {
        super.onResume();
        hideSystemUI();
    }
}
