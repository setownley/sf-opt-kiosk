package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;

public class BlueRewardSuccessFragment extends Fragment {

    private final int tintColor;
    private final String rewardText;

    private Long litres;

    private final OnRewardSuccessListener listener;

    private Handler myHandler;
    private Runnable myRunnable;

    long timeOut = 10000L;

    public BlueRewardSuccessFragment(int tintColor, String rewardText, OnRewardSuccessListener listener) {
        this.tintColor = tintColor;
        this.rewardText = rewardText;
        this.listener = listener;
    }

    protected void removeTimer(){
        if(myHandler != null)
            myHandler.removeCallbacks(myRunnable);
    }

    protected void setupTimer(long timeOut, Runnable action){
        this.myHandler = new Handler();
        this.myRunnable = () -> {
            myHandler.removeCallbacks(null);
            action.run();
        };
        startTimer(timeOut);
    }

    protected void startTimer(long timeOut){
        removeTimer();
        if(myHandler != null)
            myHandler.postDelayed(myRunnable, timeOut);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_reward_success, container, false);

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        txtTitle.setTextColor(tintColor);
        txtTitle.setText(rewardText);

        BlueButton1 btnNext = view.findViewById(R.id.btnNext);
        btnNext.setBackgroundColor(tintColor);
        btnNext.setOnClickListener(v -> {
            removeTimer();
            listener.onNexClick();
        });

        if(litres != null && litres != 0) {
            TextView txtInfo = view.findViewById(R.id.txtInfo);
            String text = txtInfo.getText().toString();
            txtInfo.setText(text + " for up to " + litres + " litres.");
        }

        setupTimer(timeOut, () -> listener.onNexClick());

        return view;
    }

    public void setLitres(Long litres){
        this.litres = litres;
    }

    public interface OnRewardSuccessListener{
        void onNexClick();
    }
}