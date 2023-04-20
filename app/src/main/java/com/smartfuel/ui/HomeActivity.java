package com.smartfuel.ui;

import android.os.Bundle;

import com.smartfuel.R;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.view.View;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.smartfuel.service.models.forecourt.GradePrice;
import com.smartfuel.service.OPTService;


import java.util.ArrayList;


public class HomeActivity extends BaseActivity {
    FuelGradePriceViewAdapter fuelGradeListAdapter;

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder) binder;
            HomeActivity.this.myOPTService = localBinder.getServiceInstance();
            HomeActivity.this.setContentView(R.layout.activity_home);

            ArrayList<GradePrice> configuredGradePrices = null;
            try {
                //forecourt refactor
                //configuredGradePrices = myOPTService.pss5000Service.getConfiguredGradePrices().getGradePrices();
                configuredGradePrices = myOPTService.forecourtController.getConfiguredGradePrices().getGradePrices();

                if (configuredGradePrices == null || configuredGradePrices.size() == 0) {
                    throw new Exception("No Fuel Grades & Prices configured");
                } else {
                    RecyclerView recyclerView = (RecyclerView) HomeActivity.this.findViewById(R.id.fuelPriceList);
                    recyclerView.setLayoutManager((RecyclerView.LayoutManager) new GridLayoutManager(HomeActivity.this.getBaseContext(), 3));
                    HomeActivity.this.fuelGradeListAdapter = new FuelGradePriceViewAdapter(HomeActivity.this.getBaseContext(), configuredGradePrices);
                    recyclerView.setAdapter(HomeActivity.this.fuelGradeListAdapter);
                }
            } catch (Exception e) {
                myOPTService.Error(e);
            }
        }

        public void onServiceDisconnected(ComponentName componentName) {
            startActivity(new Intent(HomeActivity.this,StartupActivity.class));
        }
    };

    OPTService myOPTService;

    public void onClickScreen(View paramView) {
        startActivity(new Intent((Context) this, PumpSelectActivity.class));
        finish();
    }

    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        bindService(new Intent((Context) this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
    }

    public void onReceiptClick(View view) {
        startActivity(new Intent((Context) this, PresentReceiptActivity.class));
        finish();
    }

    protected void onResume() {
        super.onResume();
    }
}
