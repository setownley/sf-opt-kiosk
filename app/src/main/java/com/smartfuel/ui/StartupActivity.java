package com.smartfuel.ui;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;

import com.smartfuel.R;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

public class StartupActivity extends BaseActivity implements IServiceEvents {
    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName param1ComponentName, IBinder param1IBinder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)param1IBinder;
            StartupActivity.this.myOPTService = localBinder.getServiceInstance();
            StartupActivity.this.myOPTService.registerClient(StartupActivity.this);
            StartupActivity.this.myOPTService.LogonForecourtController();
        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {}
    };

    OPTService myOPTService;

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {
        throw new UnsupportedOperationException("Cannot manage receipts from this screen.");
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        setContentView(R.layout.activity_startup);
        Intent intent = new Intent((Context)this, OPTService.class);
        startService(intent);
        bindService(intent, this.mConnection, BIND_AUTO_CREATE);
    }

    public void onPause() {
        super.onPause();
    }

    protected void onResume() {
        super.onResume();
    }

    public void pumpAuthorised(long paramLong, int paramInt) {
        throw new UnsupportedOperationException("Cannot authorise a pump from this screen.");
    }

    public void serviceReady() {
        startActivity(new Intent((Context)this, HomeActivity.class));
        finish();
    }

    public void systemError(String paramString, Throwable paramThrowable) {
        StringWriter stringWriter = new StringWriter();
        if(paramThrowable!=null) {
            paramThrowable.printStackTrace(new PrintWriter(stringWriter));
        }
        else {
            stringWriter.write("FAILED");
        }
        Intent intent = new Intent((Context)this, SystemErrorActivity.class);
        intent.putExtra("ErrorMessage", paramString);
        intent.putExtra("ErrorStackTrace", stringWriter.toString());
        startActivity(intent);
        finish();
    }

    public void whiteCardUserRejected(UserResponse paramUserResponse) {
        throw new UnsupportedOperationException("Cannot manage transactions from this screen.");
    }
}