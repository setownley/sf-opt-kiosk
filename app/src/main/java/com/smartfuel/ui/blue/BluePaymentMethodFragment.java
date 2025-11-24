package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;

public class BluePaymentMethodFragment extends Fragment {

    private final int tintColor;
    private final String title;
    private final OnClickListener listener;

    public BluePaymentMethodFragment(int tintColor, String title, OnClickListener listener) {
        this.tintColor = tintColor;
        this.title = title;
        this.listener = listener;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_payment_method, container, false);

        TextView txtTitle = view.findViewById(R.id.txtTitle);
        if (txtTitle != null) {
            txtTitle.setText(title);
        }

        BlueButton1 btnBank = view.findViewById(R.id.btnBankCard);
        if (btnBank != null) {
            btnBank.setBackgroundColor(tintColor);
            btnBank.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onBankCard();
                }
            });
        }

        BlueButton1 btnAccount = view.findViewById(R.id.btnAccountCard);
        if (btnAccount != null) {
            btnAccount.setBackgroundColor(tintColor);
            btnAccount.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onAccountCard();
                }
            });
        }

        return view;
    }

    public interface OnClickListener {
        void onBankCard();
        void onAccountCard();
    }
}

