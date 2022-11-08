package com.visionpay.external.FuelController;

import com.visionpay.external.FuelController.Message.JPLResponse;
import java.util.EventListener;

public interface PSS5000EventHandler extends EventListener {
    boolean OnPSS5000Response(JPLResponse Response);
    void OnPSS5000Error();
}
