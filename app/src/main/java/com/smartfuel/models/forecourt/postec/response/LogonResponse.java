package com.smartfuel.models.forecourt.postec.response;

import com.smartfuel.enums.NetworkMessageType;

/**
 * Login_Client_Node: 01 001 0123 09 2000 SB1.0.9 S6.30 03/10/03 DEVELOP! H4.3 Ser#00000141AFE4 0
 *  01 = client node number
 *  001 = request number
 *  0123 = sequence number
 *  09 = number of parameters
 *  2000 = socket success code (2) + PCC success code (000)
 *  SB1.0.9 = Forecourt server version
 *  S6.30 = PCC software version
 *  03/10/03 = PCC software date
 *  DEVELOP! = PCC software country
 *  H4.3 = PCC hardware version
 *  Ser#00000141AFE4 = PCC hardware key serial number
 *  0 = Serial or LAN mode
 */
public class LogonResponse extends BaseResponse {

    public LogonResponse(String response) throws RuntimeException{
        super(response, NetworkMessageType.TCP);
        super.read();

    }

}
