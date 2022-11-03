package com.visionpay.net;

import java.io.IOException;

public interface IBaseTCPClient {
    boolean Open();
    void Close() throws IOException;
    boolean Send(String msg) throws IOException;
}
