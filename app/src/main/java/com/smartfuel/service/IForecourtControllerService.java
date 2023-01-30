package com.smartfuel.service;

import com.smartfuel.models.forecourt.PSS5000.AuthorizeFuellingPointRequest;
import com.smartfuel.models.forecourt.PSS5000.CancelFuellingPointAuthorizeRequest;
import com.smartfuel.models.forecourt.PSS5000.ClearSupTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.HeartbeatRequest;
import com.smartfuel.models.forecourt.PSS5000.LogonRequest;
import com.smartfuel.models.forecourt.PSS5000.PreparePrepaidTransactionRequest;
import com.smartfuel.models.forecourt.PSS5000.PriceSetRequest;
import com.smartfuel.models.forecourt.PSS5000.SupTransactionRequest;

public interface IForecourtControllerService {
    void AuthorizeFuellingPoint(AuthorizeFuellingPointRequest paramAuthorizeFuellingPointRequest);

    void CancelFuellingPointAuthorize(CancelFuellingPointAuthorizeRequest paramCancelFuellingPointAuthorizeRequest);

    void CompleteFuelTransaction(ClearSupTransactionRequest paramClearSupTransactionRequest);

    void FetchFuelTransaction(SupTransactionRequest paramSupTransactionRequest);

    void GetFuelPriceData(PriceSetRequest paramPriceSetRequest);

    void Heartbeat(HeartbeatRequest paramHeartbeatRequest);

    void Logon(LogonRequest paramLogonRequest);

    void PreparePrepaidTransaction(PreparePrepaidTransactionRequest paramPreparePrepaidTransactionRequest);
}
