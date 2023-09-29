package com.smartfuel;

import android.app.Application;
import android.os.StrictMode;
import android.app.smdt.SmdtManager;
import android.view.View;
import android.widget.Button;

import com.google.firebase.crashlytics.CustomKeysAndValues;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.smartfuel.service.PropertyReader;
import com.smartfuel.service.logger.Log;
import com.smartfuel.service.logger.LoggerService;
import com.smartfuel.service.property.IProperties;

public class AppContext extends Application {

    private SmdtManager smdt;
    public AppContext() {
        if (BuildConfig.DEBUG)
            StrictMode.enableDefaults();
    }

    public void onCreate() {
        super.onCreate();
        try {
            smdt = SmdtManager.create(this);
            if (smdt != null) {
                smdt.setGestureBar(false);
                smdt.smdtSetStatusBar(this, false);
            }
            /*Setup the User for Analytics reporting*/
            com.smartfuel.service.PropertyReader propertyReader = new PropertyReader(getBaseContext());
            IProperties properties = propertyReader.getMyProperties();
            FirebaseCrashlytics.getInstance().setUserId(properties.getAndroidId(this));

            CustomKeysAndValues keysAndValues = new CustomKeysAndValues.Builder()
                    .putString("DeviceId", properties.getAndroidId(this))
                    .putString("VersionId", BuildConfig.VERSION_NAME)
                    .build();

            FirebaseCrashlytics.getInstance().setCustomKeys(keysAndValues);

            LoggerService.setAppVersion(BuildConfig.VERSION_NAME);
        }
        catch (Exception e){
            Log.d("AppStartup",e.getMessage());
        }

    }
}
