package com.smartfuel.escposprinter.textparser;

import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.escposprinter.EscPosPrinterCommands;
import com.smartfuel.escposprinter.exceptions.EscPosEncodingException;

public interface IPrinterTextParserElement {
    int length() throws EscPosEncodingException;

    IPrinterTextParserElement print(EscPosPrinterCommands paramEscPosPrinterCommands) throws EscPosEncodingException, ConnectionException;
}
