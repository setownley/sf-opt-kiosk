package com.visionpay.opt;

import android.app.ActivityManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.preference.PreferenceManager;
import android.util.Log;

import com.visionpay.external.FC_PSS5000;
import com.visionpay.external.PSS5000.Message.JPLResponse;
import com.visionpay.external.PSS5000.PSS5000EventHandler;
import com.visionpay.net.TCPClient;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class OPTService extends Service implements PSS5000EventHandler {

    private static final long INTERVAL = TimeUnit.SECONDS.toMillis(2); // periodic interval to check in seconds -> 2 seconds
    private static final String TAG = OPTService.class.getSimpleName();
    private static final String PREF_KIOSK_MODE = "pref_kiosk_mode";
    private FC_PSS5000 pss5000;
    private Thread t = null;
    private Context ctx = null;
    private boolean running = false;

    @Override
    public void onDestroy() {
        Log.i(TAG, "Stopping service 'OPTService'");
        running =false;
        pss5000.Close();
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "Starting service 'OPTService'");
        running = true;
        ctx = this;

        // start a thread that periodically checks if your app is in the foreground
        t = new Thread(new Runnable() {
            @Override
            public void run() {
                //do {
                    handleKioskMode();
                    handleFuelControllerConnection();
                    //try {
                    //    Thread.sleep(INTERVAL);
                    //} catch (InterruptedException e) {
                    //    Log.i(TAG, "Thread interrupted: 'OPTService'");
                    //}
                //}while(running);
                //stopSelf();
            }
        });

        t.start();

        return Service.START_NOT_STICKY;
    }
private void handleFuelControllerConnection(){

    try {
        pss5000 = new FC_PSS5000("192.168.1.13",8888,"OPT62", this);
        if (pss5000.Logon("62")) {
            pss5000.GetPrices();
        }
    }
    catch (IOException ioException){
        System.err.printf("IO EXCEPTION: %s%n", ioException.getMessage());
    }
    catch (JSONException jsonException)
    {
        System.err.printf("JSON EXCEPTION: %s%n", jsonException.getMessage());
    }
}
    private void handleKioskMode() {
        // is Kiosk Mode active?
        if(isKioskModeActive(ctx)) {
            // is App in background?
            if(isInBackground()) {
                restoreApp(); // restore!
            }
        }
    }

    private boolean isInBackground() {
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);

        List<ActivityManager.RunningTaskInfo> taskInfo = am.getRunningTasks(1);
        ComponentName componentInfo = taskInfo.get(0).topActivity;
        return (!ctx.getApplicationContext().getPackageName().equals(componentInfo.getPackageName()));
    }

    private void restoreApp() {
        // Restart activity
        Intent i = new Intent(ctx, FullscreenActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    public boolean isKioskModeActive(final Context context) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        return sp.getBoolean(PREF_KIOSK_MODE, true);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public boolean OnPSS5000Response(JPLResponse Response) {
        System.out.printf("Service Events for PSS5000 %s%n", Response.name);

        return true;
    }

    @Override
    public void OnPSS5000Error() {
        System.out.println("Service Events for PSS5000 failed");
    }
}