package com.visionpay.net;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public abstract class BaseTCPClient implements IBaseTCPClient {
    protected Lock Terminate, Terminated;
    protected String host;
    protected int port;
    protected Thread TCPThread;
    protected boolean Connected;

    BaseTCPClient(String Host, int Port) {
        this.host = Host;
        this.port = Port;
        Terminate = new ReentrantLock();
        Terminated = new ReentrantLock();
    }

    protected void ThreadMethod() {
        this.Terminated.lock();
        boolean alive = true;
        while (alive && this.Terminate.tryLock()) {
            alive = ThreadLoopMethod();
            this.Terminate.unlock();
            try {
                Thread.sleep(10);
            } catch (InterruptedException ie) {
                System.out.printf("InterruptedException: %s", ie.getMessage());
            } // at this point a non-critical exception : we can add to logging
        }
        //this.Terminate.unlock();
        this.Terminated.unlock();
    }

    protected boolean ThreadLoopMethod() {
        return true;
    }


}
