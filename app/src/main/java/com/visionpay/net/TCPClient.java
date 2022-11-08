package com.visionpay.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

import javax.net.SocketFactory;

public class TCPClient extends BaseTCPClient implements ITCPClient, Runnable {

    private Socket mySocket;

    public TCPClient(String host, Integer port) {
        super(host, port);
    }
    @Override
    public boolean Open() {
        boolean result;
        try {
            mySocket = SocketFactory.getDefault().createSocket(super.host, super.port);
            Thread thread = new Thread(this);
            thread.setDaemon(true);
            thread.start();
            result = true;
        } catch (IOException ioException) {
            result = false;
        }
        return result;
    }

    @Override
    public void Close() throws IOException {
        mySocket.shutdownInput();
        mySocket.shutdownOutput();
        mySocket.close();
    }

    @Override
    public boolean Send(String message) {
        try {
            message = "\u0002" + message + "\u0003";
            OutputStream os = new BufferedOutputStream(mySocket.getOutputStream());
            os.write(message.getBytes());
            os.flush();
            //os.close();
            System.out.printf("client sent %d bytes: %s%n", message.getBytes().length, new String(message.getBytes(), 0, message.getBytes().length));
            return true;
        } catch (IOException ioException) {
            System.out.printf("%nSend IOException: %s%n", ioException.getMessage());
            //log the fact that we could not write to the socket stream and return false to caller
            return false;
        }
    }

    @Override
    public int Read(byte[] data) throws IOException {
        InputStream is = new BufferedInputStream(mySocket.getInputStream(), 1);
        int len = is.read(data);
        return len;
    }

    @Override
    public void run() {
        ThreadMethod();
    }
}
//@Override
//public void Connect() throws IOException {
//Socket socket = (Socket) SocketFactory.getDefault()
//        .createSocket(_host, _port);
//socket.setEnabledProtocols(protocols);
//socket.setEnabledCipherSuites(cipher_suites);
//mySocket = socket;
//}
//private static final String[] protocols = new String[] {"TLSv1.2"};
//private static final String[] cipher_suites = new String[] {"TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256"};