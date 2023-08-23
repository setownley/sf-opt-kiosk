package com.smartfuel;

import android.app.Application;
import android.app.smdt.SmdtManager;
import android.os.StrictMode;

import com.smartfuel.service.logger.Log;

public class AppContext extends Application {
    private SmdtManager smdt;

    public AppContext() {
        if (BuildConfig.DEBUG)
            StrictMode.enableDefaults();
        /*Use the SMDT library to full disable the gesture and status bar on our application*/
        try {
            smdt = SmdtManager.create(this);
            if(smdt!=null){
                smdt.setGestureBar(false);
                smdt.smdtSetStatusBar(this, false);
            }

       }
        catch (Exception exception){
            // no action required - simply couldn't initialise OSTools component
          Log.d("ApplicationStartup",exception.getMessage());
        }
    }

    public void onCreate() {
        super.onCreate();
    }
}
