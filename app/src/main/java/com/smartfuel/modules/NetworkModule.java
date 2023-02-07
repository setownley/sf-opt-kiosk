package com.smartfuel.modules;

import com.smartfuel.BuildConfig;
import com.smartfuel.network.TCPMessenger;
import com.smartfuel.service.IKioskApiService;
import com.smartfuel.service.OPTService;
import dagger.Module;
import dagger.Provides;
import retrofit2.Converter;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

@Module
public class NetworkModule {
    private OPTService myOptService;

    public NetworkModule(OPTService paramOPTService) {
        this.myOptService = paramOPTService;
    }

    @Provides
    TCPMessenger provideForecourtControllerService() {
        return TCPMessenger.getDefaultInstance();
    }

    @Provides
    IKioskApiService provideKioskApiService() {
        return (IKioskApiService)(new Retrofit
                .Builder())
                .baseUrl(BuildConfig.kiosk_api)
                .addConverterFactory((Converter.Factory)GsonConverterFactory.create())
                .build()
                .create(IKioskApiService.class);
    }
}
