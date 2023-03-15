package com.smartfuel.transaction;

import static androidx.core.content.ContextCompat.registerReceiver;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.util.Log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.connection.usb.UsbConnection;
import com.smartfuel.connection.usb.UsbPrintersConnections;
import com.smartfuel.enums.TransactionProcessType;
import com.smartfuel.models.sqlite.Transaction;
import com.smartfuel.models.transaction.IM30Transaction;
import com.smartfuel.models.transaction.IM30TransactionBroadcast;
import com.smartfuel.pax.im30.Terminal;

import java.io.IOException;


public class CardTransactionService implements ITransaction {

    private static final String ACTION_USB_PERMISSION = "com.smartfuel.USB_PERMISSION";

    private UsbConnection usbConnection;
    private UsbManager myUsbManager;
    private UsbDevice myUsbDevice;
    private Context myServiceContext;
    private Terminal im30Terminal;


    public CardTransactionService(Object usbService, Context serviceContext) throws ConnectionException {
        myServiceContext = serviceContext;
        usbConnection = UsbPrintersConnections.selectPAXIM30USB(serviceContext);
        myUsbManager = (UsbManager) usbService;// this.getSystemService(Context.USB_SERVICE);
        myUsbDevice = usbConnection.getDevice();
        im30Terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));

    }

    @Override
    public void Initialise(IM30Transaction transactionData) throws ConnectionException, IOException {
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }

        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                im30Terminal.sendTerminalCommand(transactionData);
                //im30Terminal.disconnectTerminal();
            }

        }
    }


    @Override
    public void Capture(Transaction transactionData) throws IOException, ConnectionException {
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }


        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                Terminal terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));
                IM30Transaction trx = new IM30Transaction(transactionData.getAuthorisationId(),String.valueOf(transactionData.getId()),transactionData.getFinalAmount(),36, TransactionProcessType.CAPTURE);
                terminal.sendTerminalCommand(trx);
            }

        }
    }

    @Override
    public void Cancel(IM30Transaction transactionData) throws IOException, ConnectionException {
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }


        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                Terminal terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));
                terminal.sendTerminalCommand(transactionData);
            }

        }
    }

    @Override
    public void Reversal(Transaction transactionData) throws IOException, ConnectionException {
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }


        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                Terminal terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));
                IM30Transaction trx = new IM30Transaction(transactionData.getAuthorisationId(),String.valueOf(transactionData.getId()),transactionData.getFinalAmount(),36, TransactionProcessType.REVERSAL);
                terminal.sendTerminalCommand(trx);
            }

        }
    }

    @Override
    public void Monitor(final ITransactionCallbackManager callBack) throws ConnectionException, IOException {

        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );

        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }

        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                im30Terminal.readTerminalMessages();
                ObjectMapper transactionMessageMapping = new ObjectMapper();
                String messageBody = im30Terminal.terminalCommands.Data;

                if(!messageBody.isEmpty()){
                    IM30TransactionBroadcast transactionBroadcast = transactionMessageMapping.getFactory().createParser(messageBody).readValueAs(IM30TransactionBroadcast.class);
                    // handle any response messages here and raise the relevant events on the OPT service
                    // map the response JSON to the IM30TransactionBroadcast object and evaluate
                    switch (transactionBroadcast.getState()) {
                        case 0: //Rejected by Terminal Reader
                           // events.systemError("Card Terminal Failed",new RuntimeException("Card Terminal Refused Transaction"));
                            break;
                        case 1: //Accepted by Terminal Reader
                            // No action required. The IM30State will manage the transaction lifecycle and process flow
                            break;
                    }
                    // A transaction will progress through various states as it is processed by the terminal
                    switch (transactionBroadcast.getIm30State()) {
                        // update fuel transaction status
                        case 0:  // - Awaiting Card Read
                            break;
                        case 3:  // - Sending Online
                        case 4:  // - Sending Online Complete
                        case 7:  // – Sending Capture
                        case 10: // – Sending Reversal
                        case 11: // – Sending Reversal Complete
                            Log.i("CardTransaction","RAISE: CardTransactionUpdate");
                            callBack.CardTransactionUpdate(transactionBroadcast);
                            break;
                        case 1: // - Card Read Success
                            Log.i("CardTransaction","RAISE: CardTransactionReadComplete");
                            // raise event which will move to the transaction processing activity UI
                            callBack.CardTransactionReadComplete(transactionBroadcast);
                            break;
                        case 2: // - Card Read Failed
                        case 5: // - Sending Online Failed
                            Log.i("CardTransaction","RAISE: CardTransactionTerminalFailed");
                            // raise an error event which will cancel the transaction and show error UI
                            callBack.CardTransactionTerminalFailed(transactionBroadcast);
                            break;
                        case 6: // - Pre-Authorization Complete
                            // evaluate the transaction status
                            switch (transactionBroadcast.getTransactionStatus()){
                                case 0:     //None
                                    Log.i("CardTransaction","RAISE: NOACTION REQUIRED");
                                    break; // NO ACTION REQUIRED
                                case 1:     //Approved
                                    // success - raise event which will complete a pump authorisation
                                    Log.i("CardTransaction","RAISE: CardTransactionAuthorised");
                                    callBack.CardTransactionAuthorised(transactionBroadcast);
                                    break;
                                case 2:     //Declined
                                    // failed - raise event which will cancel fuel transaction
                                    Log.i("CardTransaction","RAISE: CardTransactionDeclined");
                                    callBack.CardTransactionDeclined(transactionBroadcast);
                                    break;
                                case 99:    //Failed
                                    Log.i("CardTransaction","RAISE: CardTransactionTerminalFailed");
                                    callBack.CardTransactionTerminalFailed(transactionBroadcast);
                                    break;
                            }
                            break;
                        case 8: // – Sending Capture Complete
                            Log.i("CardTransaction","RAISE: CardTransactionCaptureComplete");
                            // raise event which will complete the fuel transaction
                            callBack.CardTransactionCaptureComplete(transactionBroadcast);
                            break;
                        case 9: // – Sending Capture Failed
                            Log.i("CardTransaction","RAISE: CardTransactionCaptureFailed");
                            // raise event which will re-try the transaction capture
                            callBack.CardTransactionCaptureFailed(transactionBroadcast);
                            break;
                        case 12: // – Sending Reversal Failed
                            Log.i("CardTransaction","RAISE: CardTransactionReversalFailed");
                            //raise event which will re-try the transaction reversal
                            callBack.CardTransactionReversalFailed(transactionBroadcast);
                            break;
                        case 98: // - Cancelled
                            Log.i("CardTransaction","RAISE: CardTransactionCancelled");
                            callBack.CardTransactionCancelled(transactionBroadcast);
                            break;
                        case 99: // - Timeout
                            Log.i("CardTransaction","RAISE: CardTransactionTimeout");
                            callBack.CardTransactionTimeout(transactionBroadcast);
                            break;

                    }
                    Log.i("CardTransaction", im30Terminal.terminalCommands.Data);
                }

            }

        }
    }
}
