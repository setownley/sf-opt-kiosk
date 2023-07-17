package com.smartfuel;

import android.app.Application;
import android.app.smdt.SmdtManager;
import android.os.StrictMode;

public class AppContext extends Application {
    private SmdtManager smdt;

    public AppContext() {
        if (BuildConfig.DEBUG)
            StrictMode.enableDefaults();
        /*Use the SMDT library to full disable the gesture and status bar on our application*/
        smdt = SmdtManager.create(this);
        smdt.setGestureBar(false);
        smdt.smdtSetStatusBar(this,false);
    }

    public void onCreate() {
        super.onCreate();
    }
}
