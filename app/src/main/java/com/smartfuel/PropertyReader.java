package com.smartfuel;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class PropertyReader {
    private Context context;

    private Properties properties;

    public PropertyReader(Context paramContext) {
        this.context = paramContext;
        this.properties = new Properties();
    }

    public Properties getMyProperties(String paramString) throws IOException {
        try {
            InputStream inputStream = this.context.getAssets().open(paramString);
            this.properties.load(inputStream);
            return this.properties;
        } catch (Exception exception) {
            throw exception;
        }
    }
}
