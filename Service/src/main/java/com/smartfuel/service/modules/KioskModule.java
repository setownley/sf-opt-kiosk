package com.smartfuel.service.modules;

import android.app.Service;
import dagger.Module;
import dagger.Provides;
import javax.inject.Singleton;

@Module
public class KioskModule {
    Service mService;

    public KioskModule(Service paramService) {
        this.mService = paramService;
    }

    @Provides
    @Singleton
    Service providesService() {
        return this.mService;
    }
}
