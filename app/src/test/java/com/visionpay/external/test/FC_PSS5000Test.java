package com.visionpay.external.test;

import static org.junit.Assert.*;

import com.visionpay.external.FC_PSS5000;
import com.visionpay.external.PSS5000.Message.JPLResponse;
import com.visionpay.external.PSS5000.PSS5000EventHandler;
import com.visionpay.net.TCPClient;

import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

public class FC_PSS5000Test  {
private  FC_PSS5000 myPSS;
private TCPClient myTCPClient;
private Thread t;
    @Before
    public void setUp() throws Exception {
        myPSS = new FC_PSS5000("192.168.1.13", 8888, "62", new PSS5000EventHandler() {
            @Override
            public boolean OnPSS5000Response(JPLResponse Response) {
                return true;
            }

            @Override
            public void OnPSS5000Error() {

            }
        });
    }

    @After
    public void tearDown() throws Exception {
        //myPSS.Close();
    }

    @Test
    public void logon() throws IOException, JSONException {
        boolean result = myPSS.Logon("62");
        myPSS.GetPrices();
        assert result == true;
    }



}