package com.visionpay.net;

import java.io.IOException;

public interface ITCPClient {
    boolean Open() throws IOException;
    boolean Send(String message) throws IOException;
    int Read(byte[] data) throws IOException;
    void Close() throws IOException;
}
