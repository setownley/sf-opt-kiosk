package com.smartfuel.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.smartfuel.R;
import com.smartfuel.models.forecourt.PSS5000.views.GradePrice;

import java.util.ArrayList;

public class FuelGradePriceViewAdapter extends RecyclerView.Adapter<FuelGradePriceViewAdapter.ViewHolder> {
    private ArrayList<GradePrice> mData;

    private LayoutInflater mInflater;

    FuelGradePriceViewAdapter(Context paramContext, ArrayList<GradePrice> paramArrayList) {
        this.mInflater = LayoutInflater.from(paramContext);
        this.mData = paramArrayList;
    }

    public int getItemCount() {
        return this.mData.size();
    }

    public void onBindViewHolder(ViewHolder paramViewHolder, int paramInt) {
        paramViewHolder.fuelName.setText(((GradePrice)this.mData.get(paramInt)).getName());
        paramViewHolder.fuelPrice.setText(((GradePrice)this.mData.get(paramInt)).getPrice() + " c/L");
        String gradeId = ((GradePrice)this.mData.get(paramInt)).getId();
        switch (gradeId){
            case "02":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(234, 194, 69));
                break;
            case "03":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(172, 132, 43));
                break;
            case "04":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(90, 131, 97));
                break;
            case "05":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(231, 73, 61));
                break;
            case "06":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(71, 75, 86));
                break;
            case "07":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(165, 42, 42));
                break;
            case "08":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(17, 49, 133));
                break;
            case "09":
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(119, 157, 255));
                break;

        }
    }

    public ViewHolder onCreateViewHolder(ViewGroup paramViewGroup, int paramInt) {
        return new ViewHolder(this.mInflater.inflate(R.layout.recyclerview_fuel_price, paramViewGroup, false));
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        TextView fuelName;

        TextView fuelPrice;

        ViewHolder(View param1View) {
            super(param1View);
            this.fuelName = (TextView)param1View.findViewById(R.id.fuelName);
            this.fuelPrice = (TextView)param1View.findViewById(R.id.fuelPrice);
        }
    }
}
