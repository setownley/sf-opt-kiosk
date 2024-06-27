package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;
import com.smartfuel.ui.utils.ImageDownloader;

public class BlueRewardCardFragment extends Fragment {

    private final int tintColor;
    private final String rewardText;
    private final boolean enableQr;
    private final String qrUrl;
    private final String cardUrl;
    private OnNextCLickListener listener;

    private ImageDownloader imageDownloader;

    public BlueRewardCardFragment(int tintColor, String rewardText, boolean enableQr, String qrUrl, String cardUrl, OnNextCLickListener listener) {
        this.tintColor = tintColor;
        this.rewardText = rewardText;
        this.enableQr = enableQr;
        this.qrUrl = qrUrl;
        this.cardUrl = cardUrl;
        this.listener = listener;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_reward_card, container, false);

        imageDownloader = new ImageDownloader(getContext());

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        txtTitle.setTextColor(tintColor);
        txtTitle.setText(rewardText);

        ((CardView)view.findViewById(R.id.scanCard)).setCardBackgroundColor(tintColor);
        ((CardView)view.findViewById(R.id.swipeCard)).setCardBackgroundColor(tintColor);

        TextView txtScanInfo = view.findViewById(R.id.txtScanInfo);
        String text = txtScanInfo.getText().toString();
        txtScanInfo.setText(text + " " + rewardText);

        TextView txtSwipeInfo = view.findViewById(R.id.txtSwipeInfo);
        if(enableQr)
            text = "Swipe or scan your plastic " + rewardText;
        else
            text = "Swipe your plastic " + rewardText;
        txtSwipeInfo.setText(text);

        if(!qrUrl.isEmpty()) {
            imageDownloader.loadImage(qrUrl, bitmap -> {
                if (bitmap != null) {
                    ((ImageView)view.findViewById(R.id.imgQrCode)).setImageBitmap(bitmap);
                }
            });
        }

        if(!cardUrl.isEmpty()) {
            imageDownloader.loadImage(cardUrl, bitmap -> {
                if (bitmap != null) {
                    ((ImageView)view.findViewById(R.id.imgCard)).setImageBitmap(bitmap);
                }
            });
        }

        if(!enableQr)
            view.findViewById(R.id.layQr).setVisibility(View.GONE);

        BlueButton1 btnNext = view.findViewById(R.id.btnNext);
        btnNext.setBackgroundColor(tintColor);
        btnNext.setOnClickListener(v -> {
            if(listener != null){
                listener.onNextClick();
            }
        });


        return view;
    }

    public interface OnNextCLickListener {
        void onNextClick();
    }
}