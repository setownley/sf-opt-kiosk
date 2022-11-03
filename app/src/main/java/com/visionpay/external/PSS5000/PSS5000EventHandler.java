package com.visionpay.external.PSS5000;

import com.visionpay.external.PSS5000.Message.JPLResponse;
import java.util.EventListener;

public interface PSS5000EventHandler extends EventListener {
    boolean OnPSS5000Response(JPLResponse Response);
    void OnPSS5000Error();
}
