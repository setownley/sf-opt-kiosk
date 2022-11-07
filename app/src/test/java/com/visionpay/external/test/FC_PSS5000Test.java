package com.visionpay.external.test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import com.visionpay.external.PSS5000.FC_PSS5000;
import com.visionpay.external.PSS5000.Message.JPLResponse;
import com.visionpay.external.PSS5000.PSS5000EventHandler;
import com.visionpay.net.TCPClient;

import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Vector;

public class FC_PSS5000Test {
    private FC_PSS5000 myPSS;
    private TCPClient myTCPClient;
    private Thread t;

    @Before
    public void setUp() throws Exception {
        myPSS = new FC_PSS5000("192.168.1.13", 8888, "62", new PSS5000EventHandler() {
            @Override
            public boolean OnPSS5000Response(JPLResponse Response) {
                System.out.printf("PSS5000 Response: %s%n", Response.name);
                return true;
            }

            @Override
            public void OnPSS5000Error() {
System.out.println("PSS5000 ERROR EVENT");
            }
        });
        myPSS.Logon("62");
    }

    @After
    public void tearDown() throws Exception {
        //myPSS.Close();
    }

/*    @Test
    public void logon() throws IOException, JSONException {
        boolean expectedResult = true;
        boolean result = myPSS.Logon("62");
        assertEquals(expectedResult, result);
    }*/

   @Test
    public void changeOperationMode() {
        String expectedResult = "change_FcOperationModeNo_resp"; //FcOperationModeStatus_resp
        JPLResponse r = null;
        try {
            r = myPSS.ChangeOperationMode(1);
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(expectedResult, r.name );
    }

     @Test
    public void openFP() {
        String expectedResult = "open_Fp_resp";
        JPLResponse r = null;
        try {
            r = myPSS.OpenFp("04", "62", 1);
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(expectedResult, r.name);
    }

    @Test
    public void CloseFp() {
        String expectedResult = "close_Fp_resp";
        JPLResponse r = null;
        try {
            r = myPSS.CloseFp("04");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void FpStatus() {
        String expectedResult = "FpStatus_resp";
        JPLResponse r = null;
        try {
            r = myPSS.FpStatus("04");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void GetPrices() {
        String expectedResult = "FcPriceSet_resp";
        JPLResponse r = null;
        try {
            r = myPSS.GetPrices();
        } catch (JSONException j) {
            fail(j.getMessage());
        }
        assertEquals(expectedResult, r.name);
    }

    @Test
    public void GetFpEffectivePrices() {
        String expectedResult = "FpInfo_resp";
        JPLResponse r = null;
        try {
            r = myPSS.GetFpEffectivePrices("04");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

  /*  @Test
    public void SetPrices() {
        String expectedResult = "change_FcPriceSet_resp";
        JPLResponse r = null;
        try {
            r = myPSS.SetPrices("01",null,null,null,"");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }
*/
    @Test
    public void AuthorizeFp() {
        String expectedResult = "authorize_Fp_resp";
        JPLResponse r = null;
        try {
            r = myPSS.AuthorizeFp("04", "62");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void CancelFpAuthorization() {
        String expectedResult = "cancel_FpAuth_resp";
        JPLResponse r = null;
        try {
            r = myPSS.CancelFpAuthorization("04", "62");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
    }

    @Test
    public void PreparePrepaidTransaction() {
        String expectedResult = "prepare_PrepaidTrans_resp";
        JPLResponse r = null;
        try {
            r = myPSS.PreparePrepaidTransaction(4, "62", "02", 100);
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void UnlockSupTrans() {
        String expectedResult = "unlock_FpSupTrans_resp";
        JPLResponse r = null;
        try {
            r = myPSS.UnlockSupTrans("04", "001", "62");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void SupTrans() {
        String expectedResult = "FpSupTrans_resp";
        Vector<String> v = new Vector<>(3);
        v.add("64");
        v.add("65");
        v.add("66");
        JPLResponse r = null;
        try {
            r = myPSS.SupTrans("4", "001", "62", v);
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void ClearSupTrans() {
        String expectedResult = "clear_FpSupTrans_resp";
        JPLResponse r = null;
        try {
            r = myPSS.ClearSupTrans("4", "62", "001", "1", "100");
        } catch (JSONException e) {
            fail(e.getMessage());
        }
        assertEquals(r.name, expectedResult);
    }

    @Test
    public void DumpMessageQueue() {
        myPSS.DumpMessageQueue();
    }

    @Test
    public void HeartBeat() {
        boolean expectedResult = true;
        boolean r = myPSS.HeartBeat();
        assertEquals(expectedResult, r);
    }

}