package com.smartfuel.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;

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
        String str = ((GradePrice)this.mData.get(paramInt)).getId();
        switch (str.hashCode()) {
            default:
                paramInt = -1;
                break;
            case 1545:
                if (str.equals("09")) {
                    paramInt = 7;
                    break;
                }
            case 1544:
                if (str.equals("08")) {
                    paramInt = 6;
                    break;
                }
            case 1543:
                if (str.equals("07")) {
                    paramInt = 5;
                    break;
                }
            case 1542:
                if (str.equals("06")) {
                    paramInt = 4;
                    break;
                }
            case 1541:
                if (str.equals("05")) {
                    paramInt = 3;
                    break;
                }
            case 1540:
                if (str.equals("04")) {
                    paramInt = 2;
                    break;
                }
            case 1539:
                if (str.equals("03")) {
                    paramInt = 1;
                    break;
                }
            case 1538:
                if (str.equals("02")) {
                    paramInt = 0;
                    break;
                }
        }
        switch (paramInt) {
            default:
                return;
            case 7:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(119, 157, 255));
            case 6:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(17, 49, 133));
            case 5:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(165, 42, 42));
            case 4:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(71, 75, 86));
            case 3:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(231, 73, 61));
            case 2:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(90, 131, 97));
            case 1:
                paramViewHolder.fuelName.setBackgroundColor(Color.rgb(172, 132, 43));
            case 0:
                break;
        }
        paramViewHolder.fuelName.setBackgroundColor(Color.rgb(234, 194, 69));
    }

    public ViewHolder onCreateViewHolder(ViewGroup paramViewGroup, int paramInt) {
        return new ViewHolder(this.mInflater.inflate(2131492973, paramViewGroup, false));
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        TextView fuelName;

        TextView fuelPrice;

        ViewHolder(View param1View) {
            super(param1View);
            this.fuelName = (TextView)param1View.findViewById(2131296474);
            this.fuelPrice = (TextView)param1View.findViewById(2131296475);
        }
    }
}
