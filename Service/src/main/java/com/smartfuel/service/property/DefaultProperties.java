package com.smartfuel.service.property;

import android.content.Context;
import android.provider.Settings;

import java.util.Properties;

public class DefaultProperties extends Properties implements IProperties {

    public DefaultProperties() {
        super();
    }

    @Override
    public String getAndroidId(Context context) {
        return Settings.Secure.getString(context.getContentResolver(), "android_id");
    }
}
