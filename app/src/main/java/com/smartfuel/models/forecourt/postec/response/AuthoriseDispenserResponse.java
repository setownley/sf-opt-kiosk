package com.smartfuel.models.forecourt.postec.response;

import com.smartfuel.enums.NetworkMessageType;

/*TODO: Check for the below scenario.
 * If ResponseCode = rcSavedTransaction, the fields following
 * Dispenser are returned for a previous transaction which has
 * been shifted into the PCC transaction memory stack as a result
 * of the authorization.
 */
public class AuthoriseDispenserResponse extends BaseResponse {
    private int dispenser;
    private int hoseNumber;
    private int gradeNumber;
    private long money;
    private long volume;
    private long unitPrice;

    public AuthoriseDispenserResponse(String response)  throws RuntimeException {
        super(response, NetworkMessageType.TCP);
        super.read();
    }
}
