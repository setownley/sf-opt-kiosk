package com.smartfuel.transaction;

import static androidx.core.content.ContextCompat.registerReceiver;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.util.Log;

import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.connection.usb.UsbConnection;
import com.smartfuel.connection.usb.UsbPrintersConnections;
import com.smartfuel.models.transaction.IM30Transaction;
import com.smartfuel.pax.im30.Terminal;
import com.smartfuel.ui.PresentPaymentActivity;

import java.io.IOException;


public class CardTransaction implements ITransaction {

    private static final String ACTION_USB_PERMISSION = "com.smartfuel.USB_PERMISSION";

    private UsbConnection usbConnection;
    private UsbManager myUsbManager;
    private UsbDevice myUsbDevice;
    private Context myServiceContext;
    private Terminal im30Terminal;



    public CardTransaction(Object usbService, Context serviceContext) throws ConnectionException {
        myServiceContext = serviceContext;
        usbConnection = UsbPrintersConnections.selectPAXIM30USB(serviceContext);
        myUsbManager = (UsbManager) usbService;// this.getSystemService(Context.USB_SERVICE);
        myUsbDevice = usbConnection.getDevice();
        im30Terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));

    }

    @Override
    public void Authorise(IM30Transaction transactionData) throws ConnectionException, IOException {
        // use an abstract method to implement locating the IM30 device (card terminal)
        // write the transactionData as JSON to that device (refer to printing USB devices)
        //TODO: activate the IM30 Device to start a card transaction
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        IntentFilter filter = new IntentFilter(this.ACTION_USB_PERMISSION);
        //myServiceContext.registerReceiver(this.usbReceiver, filter);
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }

            synchronized (this) {
                    if (myUsbManager != null && myUsbDevice != null) {
                        im30Terminal.sendTerminalCommand(transactionData);
                        // now read from the terminal messages and respond accordingly
                        //wait for the first command to come back
                        while(im30Terminal.terminalCommands.Data.isEmpty())
                        {
                            im30Terminal.readTerminalMessages();
                            //parse this message and read further messages until transaction authorisation has been completed- need to bear in mind that there could be other messages coming in on the queue.
                            // Needs to be a  generic message handler.
                            Log.i("CARD TRANSACTION:RESPONSE",im30Terminal.terminalCommands.Data);
                        }

                        //terminal.disconnectTerminal();
                    }

            }

        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

    }


    @Override
    public void Capture(IM30Transaction transactionData) {

    }

    @Override
    public void Cancel(IM30Transaction transactionData) throws IOException, ConnectionException {
// use an abstract method to implement locating the IM30 device (card terminal)
        // write the transactionData as JSON to that device (refer to printing USB devices)
        //TODO: activate the IM30 Device to start a card transaction
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        IntentFilter filter = new IntentFilter(this.ACTION_USB_PERMISSION);
        //myServiceContext.registerReceiver(this.usbReceiver, filter);
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }

        // String action = myIntent.getAction();
        //if (this.ACTION_USB_PERMISSION.equals(action)) {
        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                Terminal terminal = new Terminal(new UsbConnection(myUsbManager, myUsbDevice));
                terminal.sendTerminalCommand(transactionData);
                //terminal.readTerminalMessages();
                //terminal.disconnectTerminal();
            }

        }
        //}
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);
    }

    @Override
    public void Reversal(IM30Transaction transactionData) {

    }

    @Override
    public void Monitor() throws ConnectionException, IOException {
        // use an abstract method to implement locating the IM30 device (card terminal)
        // write the transactionData as JSON to that device (refer to printing USB devices)
        //TODO: activate the IM30 Device to start a card transaction
        PendingIntent permissionIntent = PendingIntent.getBroadcast(
                myServiceContext,
                0,
                new Intent(this.ACTION_USB_PERMISSION),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
        );
        IntentFilter filter = new IntentFilter(this.ACTION_USB_PERMISSION);
        //myServiceContext.registerReceiver(this.usbReceiver, filter);
        myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);

        if (usbConnection == null || myUsbManager == null) {
            //Raise an exception here since USB is not available
            IOException error = new IOException(new Throwable("Terminal not ready"));
            throw error;
        }

        synchronized (this) {
            if (myUsbManager != null && myUsbDevice != null) {
                //terminal.sendTerminalCommand(transactionData);
                // now read from the terminal messages and respond accordingly
                im30Terminal.readTerminalMessages();
                //terminal.disconnectTerminal();
            }

        }

        //myUsbManager.requestPermission(usbConnection.getDevice(), permissionIntent);
    }
}
