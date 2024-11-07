package com.smartfuel.ui;


import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.StrictMode;

import androidx.appcompat.app.AlertDialog;

import com.smartfuel.R;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;
import com.smartfuel.ui.blue.BlueHomeActivity;

public class StartupActivity extends BaseActivity implements IServiceEvents {

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder) binder;
            StartupActivity.this.myOPTService = localBinder.getServiceInstance();
            new Thread(() -> {
                try {
                    StartupActivity.this.myOPTService.registerClient(StartupActivity.this);
                    StartupActivity.this.myOPTService.LogonForecourtController();
                } catch (Exception e) {
                    myOPTService.stopSelf();
                    unbindService(mConnection);
                }
            }).start();
            //TODO: What happens when the forecourt controller logon fails?
            //There needs to be error handling in place to manage the exception.
            //For the Application - it should show an Out of Service screen if the OPT Service cannot start.

        }

        public void onServiceDisconnected(ComponentName componentName) {
            systemError("Service Disconnected", null);
        }
    };

    OPTService myOPTService;

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);

        StrictMode.ThreadPolicy tp = StrictMode.ThreadPolicy.LAX;
        StrictMode.setThreadPolicy(tp);

        setContentView(R.layout.activity_startup);

        Intent intent = new Intent((Context) this, OPTService.class);
        startService(intent);
        bindService(intent, this.mConnection, BIND_AUTO_CREATE);
    }

    public void serviceReady() {
        String layoutType = myOPTService.getConfiguration("layout_type", "default");
        if(layoutType.equals("default"))
            startActivity(new Intent(this, HomeActivity.class));
        else if (layoutType.equals("blue")) {
            startActivity(new Intent(this, BlueHomeActivity.class));
        }
        finish();
    }

    public void systemError(String paramString, Throwable paramThrowable) {
        runOnUiThread(() -> {
            Handler tryAgainHandler = new Handler(Looper.myLooper());

            AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(this);
            alertDialogBuilder.setTitle(paramString);
            alertDialogBuilder.setMessage(paramThrowable.getMessage()).setCancelable(false);
            alertDialogBuilder.setPositiveButton("Try again", (dialog, which) -> {
                tryAgainHandler.removeCallbacksAndMessages(null);
                connectToService(mConnection);
            });
            AlertDialog alertDialog = alertDialogBuilder.create();
            alertDialog.show();

            Runnable tryAgain = () -> {
                alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            };
            tryAgainHandler.postDelayed(tryAgain, RESTART_COUNT_DELAY);
        });
    }
}