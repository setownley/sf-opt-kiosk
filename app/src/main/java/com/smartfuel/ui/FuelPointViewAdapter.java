package com.smartfuel.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;

import com.smartfuel.R;
import com.smartfuel.models.forecourt.PSS5000.views.FuelPoint;
import java.util.ArrayList;

public class FuelPointViewAdapter extends RecyclerView.Adapter<FuelPointViewAdapter.ViewHolder> {
    private ItemClickListener mClickListener;

    private ArrayList<FuelPoint> mData;

    private LayoutInflater mInflater;

    FuelPointViewAdapter(Context paramContext, ArrayList<FuelPoint> paramArrayList) {
        this.mInflater = LayoutInflater.from(paramContext);
        this.mData = paramArrayList;
    }

    String getItem(int paramInt) {
        return String.valueOf(Integer.parseInt(((FuelPoint)this.mData.get(paramInt)).getId()));
    }

    public int getItemCount() {
        return this.mData.size();
    }

    public void onBindViewHolder(ViewHolder paramViewHolder, int paramInt) {
        String str = ((FuelPoint)this.mData.get(paramInt)).getState();
        paramInt = Integer.parseInt(((FuelPoint)this.mData.get(paramInt)).getId());
        if (str.equals("02H")) {
            paramViewHolder.myTextView.setBackgroundColor(Color.rgb(0, 234, 0));
        } else {
            paramViewHolder.myTextView.setBackgroundColor(Color.rgb(234, 0, 0));
        }
        paramViewHolder.myTextView.setText(String.valueOf(paramInt));
    }

    public ViewHolder onCreateViewHolder(ViewGroup paramViewGroup, int paramInt) {
        return new ViewHolder(this.mInflater.inflate(R.layout.recyclerview_item, paramViewGroup, false));
    }

    void setClickListener(ItemClickListener paramItemClickListener) {
        this.mClickListener = paramItemClickListener;
    }

    public static interface ItemClickListener {
        void onItemClick(View param1View, int param1Int);
    }

    public class ViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {
        TextView myTextView;

        ViewHolder(View param1View) {
            super(param1View);
            this.myTextView = (TextView)param1View.findViewById(R.id.info_text);
            param1View.setOnClickListener(this);
        }

        public void onClick(View param1View) {
            if (FuelPointViewAdapter.this.mClickListener != null)
                FuelPointViewAdapter.this.mClickListener.onItemClick(param1View, getAdapterPosition());
        }
    }
}
