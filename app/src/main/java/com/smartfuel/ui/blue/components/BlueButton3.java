package com.smartfuel.ui.blue.components;

import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.smartfuel.R;

public class BlueButton3 extends BaseBlueButton {

    @Override
    protected int getButtonBackgroundColor() {
        return Color.TRANSPARENT;
    }

    @Override
    protected int getButtonBorderColor() {
        return ContextCompat.getColor(getContext(), R.color.blue_black_text);
    }

    @Override
    protected int getButtonTextColor() {
        return ContextCompat.getColor(getContext(), R.color.blue_black_text);
    }

    @Override
    protected float getCornerRadius(){
        return 0f;
    }

    public BlueButton3(@NonNull Context context) {
        super(context);
    }

    public BlueButton3(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public BlueButton3(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }
}
