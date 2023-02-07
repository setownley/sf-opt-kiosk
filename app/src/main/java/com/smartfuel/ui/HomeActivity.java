package com.smartfuel.ui;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;

import com.smartfuel.R;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.smartfuel.service.OPTService;


public class HomeActivity extends BaseActivity {
    FuelGradePriceViewAdapter fuelGradeListAdapter;

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName param1ComponentName, IBinder param1IBinder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)param1IBinder;
            HomeActivity.this.myOPTService = localBinder.getServiceInstance();
            HomeActivity.this.setContentView(R.layout.activity_home);
            RecyclerView recyclerView = (RecyclerView)HomeActivity.this.findViewById(R.id.fuelPriceList);
            recyclerView.setLayoutManager((RecyclerView.LayoutManager)new GridLayoutManager(HomeActivity.this.getBaseContext(), 3));
            HomeActivity.this.fuelGradeListAdapter = new FuelGradePriceViewAdapter(HomeActivity.this.getBaseContext(), HomeActivity.this.myOPTService.pss5000Service.getConfiguredGradePrices().getGradePrices());
            recyclerView.setAdapter(HomeActivity.this.fuelGradeListAdapter);
        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {}
    };

    OPTService myOPTService;

    public void onClickScreen(View paramView) {
        startActivity(new Intent((Context)this, PumpSelectActivity.class));
        finish();
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context)this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
    }

    public void onReceiptClick(View paramView) {
        startActivity(new Intent((Context)this, PresentReceiptActivity.class));
        finish();
    }

    protected void onResume() {
        super.onResume();
    }
}
