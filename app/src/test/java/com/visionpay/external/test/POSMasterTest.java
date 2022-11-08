package com.visionpay.external.test;

import com.visionpay.external.POSMaster.POSMaster;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Vector;

public class POSMasterTest {
private POSMaster myPosMaster;
    @Before
    public void setUp() throws Exception {
        myPosMaster = new POSMaster("staging.posmaster.com.au","fdca8463-4f9f-431d-9400-f108c2d06e60","POSMasterHTTP","%pfYW.Y)^9-$1*u>");
    }

    @After
    public void tearDown() throws Exception {

    }
    @Test
    public void HeartBeat(){
        Vector<String> files = myPosMaster.HeartBeat();
        for (String x : files){
            System.out.println(x);
        }
    }
}
