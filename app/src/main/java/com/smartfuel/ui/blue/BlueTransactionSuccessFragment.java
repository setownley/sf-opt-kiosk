package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.smartfuel.R;
import com.smartfuel.ui.blue.components.BlueButton1;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public class BlueTransactionSuccessFragment extends Fragment {

    private final int tintColor;

    private int pumpNo;
    private long amount;
    private long transactionNo;

    private final SuccessListener listener;

    public BlueTransactionSuccessFragment(int tintColor, SuccessListener listener) {
        this.tintColor = tintColor;
        this.listener = listener;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_transaction_success, container, false);

        ((TextView)view.findViewById(R.id.txtTitle)).setTextColor(tintColor);

        TextView txtPumpNo = view.findViewById(R.id.txtPumpNo);
        String text = txtPumpNo.getText().toString();
        txtPumpNo.setText(text + " " + pumpNo);

        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(',');
        symbols.setDecimalSeparator('.');
        symbols.setCurrencySymbol("$");
        DecimalFormat decimalFormat = new DecimalFormat("¤ #,##0.00", symbols);

        TextView txtAmount = view.findViewById(R.id.txtAmount);
        text = txtAmount.getText().toString();
        txtAmount.setText(decimalFormat.format(amount) + " " + text);

        TextView txtTrxNumber = view.findViewById(R.id.txtTrxNumber);
        text = txtTrxNumber.getText().toString();
        txtTrxNumber.setText(text + transactionNo);

        BlueButton1 btnClose = view.findViewById(R.id.btnClose);
        btnClose.setBackgroundColor(tintColor);
        btnClose.setOnClickListener(v -> {
            listener.onFinish();
        });

        return view;
    }

    public void setPumpNo(int pumpNo){
        this.pumpNo = pumpNo;
    }
    public void setAmount(long amount){
        this.amount = amount;
    }
    public void setTransactionNo(long transactionNo){
        this.transactionNo = transactionNo;
    }

    public interface SuccessListener{
        void onFinish();
    }

    //TODO Show
    /*private void showAuthorizedGrades() {
        runOnUiThread(() -> {
            String[] authorizedGrades = getIntent().getStringArrayExtra("authorizedGrades");
            if (authorizedGrades != null) {
                ArrayList<GradePrice> configuredGradePrices = null;
                ArrayList<GradePrice> authorizedGradePrices = new ArrayList<>();
                try {
                    //forecourt refactor
                    configuredGradePrices = TransactionSucessActivity.this.myOPTService.getConfiguredGradePrices().getGradePrices();

                    if (configuredGradePrices == null || configuredGradePrices.size() == 0) {
                        //throw new Exception("No Fuel Grades & Prices configured");
                    } else {
                        for (GradePrice gp : configuredGradePrices) {
                            if (Arrays.stream(authorizedGrades).anyMatch(gp.getId()::equals)) {
                                authorizedGradePrices.add(gp);
                            }
                        }
                        if (authorizedGradePrices.size() > 0) {
                            View txtAuthorizedGrades = findViewById(R.id.txtAuthorizedGrades);
                            txtAuthorizedGrades.setVisibility(View.VISIBLE);
                            RecyclerView recyclerView = findViewById(R.id.fuelPriceList);
                            recyclerView.setVisibility(View.VISIBLE);
                            recyclerView.setLayoutManager((RecyclerView.LayoutManager) new GridLayoutManager(getBaseContext(), 3));
                            FuelGradePriceViewAdapter fuelGradeListAdapter = new FuelGradePriceViewAdapter(getBaseContext(), authorizedGradePrices);
                            recyclerView.setAdapter(fuelGradeListAdapter);
                        }
                    }
                } catch (Exception e) {
                }
            }
        });
    }*/
}