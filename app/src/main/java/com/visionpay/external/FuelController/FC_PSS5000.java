package com.visionpay.external.FuelController;

import com.google.gson.Gson;
import com.visionpay.external.FuelController.Message.FCLogonRequest;
import com.visionpay.external.FuelController.Message.FcAuthorizeFuellingPointRequest;
import com.visionpay.external.FuelController.Message.FcCancelAuthorizeRequest;
import com.visionpay.external.FuelController.Message.FcChangeOperationModeRequest;
import com.visionpay.external.FuelController.Message.FcChangePriceSetRequest;
import com.visionpay.external.FuelController.Message.FcClearSupTransactionRequest;
import com.visionpay.external.FuelController.Message.FcCloseFpRequest;
import com.visionpay.external.FuelController.Message.FcHeartBeatRequest;
import com.visionpay.external.FuelController.Message.FcInfoRequest;
import com.visionpay.external.FuelController.Message.FcOpenFpRequest;
import com.visionpay.external.FuelController.Message.FcPreparePrepaidTransRequest;
import com.visionpay.external.FuelController.Message.FcPriceSetRequest;
import com.visionpay.external.FuelController.Message.FcStatusFpRequest;
import com.visionpay.external.FuelController.Message.FcSupTransRequest;
import com.visionpay.external.FuelController.Message.FcUnlockSupTransRequest;
import com.visionpay.external.FuelController.Message.JPLResponse;
import com.visionpay.net.TCPClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Vector;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public class FC_PSS5000 extends TCPClient implements IFC_PSS5000 {
    private final Lock JPLMessageQueueGuard;
    private final Vector<JPLResponse> JPLMessageQueue;
    private final String posId;
    protected boolean isConnected;
    protected PSS5000EventHandler UnsolicitedEventHandler;
    private String host;
    private Integer port;
    private boolean HandlerPaused;
    private boolean pingSent;


    public FC_PSS5000(String host, Integer port, String PosId, PSS5000EventHandler events) throws IOException {
        super(host, port);
        this.posId = PosId;
        this.pingSent = false;
        JPLMessageQueue = new Vector<JPLResponse>();
        JPLMessageQueueGuard = new ReentrantLock();
        UnsolicitedEventHandler = events;
    }

    @Override
    public void Close() {
        this.isConnected = false;

        try {
            super.Close();
            while (!this.Terminate.tryLock(10, TimeUnit.MILLISECONDS)) {
            }
            while ((!this.Terminated.tryLock(10, TimeUnit.MILLISECONDS))) {
            }
        } catch (InterruptedException interruptedException) {
        } catch (IllegalMonitorStateException illegalMonitorStateException) {
        } catch (IOException ioException) {
        }
    }

    public void ResumeHandler() {
        this.HandlerPaused = false;
    }

    public void PauseHandler() {
        this.HandlerPaused = true;
    }

    public boolean Logon(String terminalId) throws IOException, JSONException {
        PauseHandler();
        if (Open()) {
            Vector v = new Vector<Integer>(1);
            v.add(0, 2);
            FCLogonRequest logonRequest = new FCLogonRequest("POS,RI,APPL_ID=OPT" + terminalId + ",UNSO_TRBUFSTA_3,UNSO_INSTSTA_1,UNSO_FPSTA_3:MFDR=3", "0061", terminalId, v);
            super.Send(logonRequest.GetJson());
            JPLResponse r = WaitFor("FcLogon_resp");
            ResumeHandler();
            return (r.name.equals("FcLogon_resp"));
        } else {
            return false;
        }

    }

    public boolean HeartBeat() {
        if (!this.pingSent) {
            FcHeartBeatRequest Request = new FcHeartBeatRequest();
            try {
                super.Send(Request.GetJson());
                this.pingSent = true;
                return true;
            } catch (JSONException e) {
                e.printStackTrace();
                return false;
            }
        } else {
            return false;
        }
    }

    @Override
    public boolean ThreadLoopMethod() {
        try {
            Thread.sleep(10);
            //TODO: implement the Connection Error check and feedback event
            //if (isConnected) {
            //    if (!HeartBeat()) {
            //       ConnectionError();
            //        return false;
            //    }
            //}
            CheckForMessages();
            NotifyListener();
            return true;
        } catch (IOException ioException) {
            System.out.printf("IOException: %s", ioException.getMessage());
            return false;
        } catch (InterruptedException interruptedException) {
            System.out.printf("interruptedException: %s", interruptedException.getMessage());
            return false;
        }
    }

    private String TryReceive(Integer timeout) throws IOException, InterruptedException {
        byte[] data = new byte[1];
        String buffer = "";
        Thread.sleep(timeout);

        if (super.Read(data) > 0) {
            //while (data[0] !=2 && super.Read(data) >0) {
            if (data[0] == 2) {
                buffer = new String(data, StandardCharsets.UTF_8);
                while (data[0] != 3) {
                    if (super.Read(data) > 0) {
                        buffer += new String(data, StandardCharsets.UTF_8);
                    } else {
                        Thread.sleep(timeout);
                    }
                }
            }
            System.out.printf("%nclient received %d bytes: %s%n",
                    buffer.length(), buffer);
        }

        return buffer;

    }

    private void CheckForMessages() throws IOException, InterruptedException {
        String s = TryReceive(50);
        JPLMessageQueueGuard.lock();
        if (s.length() > 0 && (s.indexOf('\u0002') == 0) && (s.indexOf('\u0003') == s.length() - 1)) {
            try {
                s = s.substring(1, s.length() - 1);
                Gson g = new Gson();
                JPLResponse response = g.fromJson(s, JPLResponse.class);
                if (response.name.equals("heartbeat")) {
                    JPLMessageQueue.add(response);
                } else if (response.name.equals("MultiMessage_resp")) {
                    JSONArray j = new JSONObject(s).getJSONObject("data").getJSONArray("messages");
                    for (int i = 0; i < j.length(); i++) {
                        JPLMessageQueue.add(g.fromJson(j.getJSONObject(i).toString(), JPLResponse.class));
                    }
                } else {
                    if (response.name.equals("FcLogon_resp")) {
                        isConnected = true;
                    }
                    JPLMessageQueue.add(response);
                }
            } catch (Exception e) {
                System.out.printf("Exception: %s", e.getMessage());
            }
        }
    }

    public void NotifyListener() {
        if (UnsolicitedEventHandler != null) {
            int i = 0;
            while (!HandlerPaused  && i < JPLMessageQueue.size() - 1) { //&& JPLMessageQueue.firstElement() != JPLMessageQueue.lastElement()
                //System.out.printf("JPLMessageQueue Start: %s%n", JPLMessageQueue.size());
                JPLResponse r = JPLMessageQueue.get(i);
                //System.out.printf("Response: %s%n", r.name);
                //System.out.printf("Response: %s%n", r.solicited);
                if (UnsolicitedEventHandler.OnPSS5000Response(JPLMessageQueue.get(i))) {
                    JPLMessageQueue.removeElement(r);
                } else {
                    i++;
                }
                //System.out.printf("JPLMessageQueue End: %s%n", JPLMessageQueue.size());
            }
        }
    }

    public void ConnectionError() {
        if (UnsolicitedEventHandler != null) {
            UnsolicitedEventHandler.OnPSS5000Error();
        }
    }

    public JPLResponse ChangeOperationMode(Integer mode) throws JSONException {
        PauseHandler();
        FcChangeOperationModeRequest Request = new FcChangeOperationModeRequest(mode);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("change_FcOperationModeNo_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse OpenFp(String fpId, String PosId, Integer FpOperationMode) throws JSONException {
        PauseHandler();
        FcOpenFpRequest Request = new FcOpenFpRequest(fpId, PosId, FpOperationMode);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("open_Fp_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse CloseFp(String fpId) throws JSONException {
        PauseHandler();
        FcCloseFpRequest Request = new FcCloseFpRequest(fpId);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("close_Fp_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse FpStatus(String fpId) throws JSONException {
        PauseHandler();
        FcStatusFpRequest Request = new FcStatusFpRequest(fpId);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("FpStatus_resp");
        ResumeHandler();
        return r;
    }

    public JPLResponse GetPrices() throws JSONException {
        PauseHandler();
        FcPriceSetRequest priceRequest = new FcPriceSetRequest("00H");
        super.Send(priceRequest.GetJson());
        JPLResponse r = WaitFor("FcPriceSet_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse GetFpEffectivePrices(String FpId) throws JSONException {
        Vector v = new Vector<Integer>(1);
        v.add(0, "01");
        PauseHandler();
        FcInfoRequest Request = new FcInfoRequest(FpId, v);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("FpInfo_resp");
        ResumeHandler();
        return r;
    }

    public JPLResponse SetPrices(String FcPriceSetId, Vector<String> FcPriceGroupId, Vector<String> FcGradeId, Vector<Vector<String>> FcPriceGroups, String PriceSetActivationDateAndTime) throws JSONException {
        Vector v = new Vector<Integer>(1);
        v.add(0, "01");
        PauseHandler();
        FcChangePriceSetRequest Request = new FcChangePriceSetRequest(FcPriceSetId, FcPriceGroupId, FcGradeId, FcPriceGroups, PriceSetActivationDateAndTime);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("change_FcPriceSet_resp");
        ResumeHandler();
        return r;
    }

    public JPLResponse AuthorizeFp(String FpId, String PosId) throws JSONException {
        PauseHandler();
        FcAuthorizeFuellingPointRequest Request = new FcAuthorizeFuellingPointRequest(FpId, PosId);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("authorize_Fp_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse CancelFpAuthorization(String FpId, String PosId) throws JSONException {

        PauseHandler();
        FcCancelAuthorizeRequest Request = new FcCancelAuthorizeRequest(FpId, PosId);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("cancel_FpAuth_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse PreparePrepaidTransaction(Integer FpId, String PosId, String PresetGradeId, Integer PrepaidMoney) throws JSONException {
        PauseHandler();
        FcPreparePrepaidTransRequest Request = new FcPreparePrepaidTransRequest(FpId.toString(), PosId, PresetGradeId, PrepaidMoney.toString());
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("prepare_PrepaidTrans_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse UnlockSupTrans(String FpId, String TransSeqNo, String PosId) throws JSONException {
        PauseHandler();
        FcUnlockSupTransRequest Request = new FcUnlockSupTransRequest(FpId, TransSeqNo, PosId);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("unlock_FpSupTrans_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse SupTrans(String FpId, String TransSeqNo, String PosId, Vector<String> TransParId) throws JSONException {
        PauseHandler();
        FcSupTransRequest Request = new FcSupTransRequest(FpId, TransSeqNo, PosId, TransParId);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("FpSupTrans_resp");
        ResumeHandler();
        return r;
    }


    public JPLResponse ClearSupTrans(String FpId, String PosId, String TransSeqNo, String Vol_e, String Money_e) throws JSONException {
        PauseHandler();
        FcClearSupTransactionRequest Request = new FcClearSupTransactionRequest(FpId, PosId, TransSeqNo, Vol_e, Money_e);
        super.Send(Request.GetJson());
        JPLResponse r = WaitFor("clear_FpSupTrans_resp");
        ResumeHandler();
        return r;
    }


    public void DumpMessageQueue() {
        JPLMessageQueueGuard.lock();
        for (Integer i = 0; i != JPLMessageQueue.size(); i++) {
            String s = JPLMessageQueue.get(i).ToString();
            System.out.println(s);
        }
    }


    private JPLResponse WaitFor(String name) {
        Gson g = new Gson();
        JPLResponse response = g.fromJson("{ \"name\": \"JPL_Error\" , \"subCode\": \"99H\" }", JPLResponse.class);
        Integer timeout = 5000;
        Long start_ms = Instant.now().toEpochMilli();
        try {
            while ((response.name.equals("JPL_Error")) && (timeout == -1) || (Instant.now().toEpochMilli() - start_ms < timeout)) {
                Thread.sleep(50);
                //JPLMessageQueueGuard.lock();
                for (Integer i = 0; i != JPLMessageQueue.size(); i++) {
                    if (JPLMessageQueue.get(i).name.equals(name) || JPLMessageQueue.get(i).name.equals("RejectMessage_resp")) {
                        response = JPLMessageQueue.get(i);
                        JPLMessageQueue.remove(i);
                        break;
                    }
                }
            }
        } catch (InterruptedException interruptedException) {
        }
        return response;
    }

}

