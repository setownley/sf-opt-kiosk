package com.visionpay.external;

import static org.junit.Assert.*;

import org.json.JSONException;
import org.junit.Test;

import java.io.IOException;

public class FC_PSS5000Test {

    @Test
    public void logon() {
        try {
            FC_PSS5000 myPSS5000 = new FC_PSS5000("192.168.1.13", 8888, "OPT62",null);
            if (myPSS5000.Open()) {

                myPSS5000.Logon("62");
            }

        } catch (JSONException jsonException) {
            System.err.println(jsonException.getMessage());
        }catch (IOException ioException) {
            System.err.println(ioException.getMessage());
        }

    }
}