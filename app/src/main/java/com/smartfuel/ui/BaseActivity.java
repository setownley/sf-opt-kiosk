package com.smartfuel.ui;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

public abstract class BaseActivity extends AppCompatActivity {
    private View mDecorView;

    private void hideSystemUI() {
        final int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LOW_PROFILE;

        this.mDecorView.setSystemUiVisibility(flags); //6022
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
