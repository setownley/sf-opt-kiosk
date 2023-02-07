package com.smartfuel.ui;

import androidx.appcompat.app.AppCompatActivity;

import android.app.AlertDialog;
import android.hardware.usb.UsbDevice;
import android.os.Bundle;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.widget.TextView;

import com.smartfuel.R;
import com.smartfuel.ReceiptsManager;
import com.smartfuel.connection.usb.UsbConnection;
import com.smartfuel.connection.usb.UsbPrintersConnections;
import com.smartfuel.escposprinter.EscPosPrinter;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.service.OPTService;


import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

public class ReceiptProcessActivity extends BaseActivity implements IServiceEvents {
    private static final String ACTION_USB_PERMISSION = "com.visionpay.smartfuel.USB_PERMISSION";

    protected String cardType;

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName param1ComponentName, IBinder param1IBinder) {

            OPTService.LocalBinder localBinder = (OPTService.LocalBinder)param1IBinder;
            ReceiptProcessActivity.this.myOPTService = localBinder.getServiceInstance();
            ReceiptProcessActivity.this.myOPTService.registerClient((Activity)ReceiptProcessActivity.this);
            ReceiptProcessActivity receiptProcessActivity = ReceiptProcessActivity.this;
            receiptProcessActivity.cardType = receiptProcessActivity.getIntent().getStringExtra("cardType");


            switch (ReceiptProcessActivity.this.cardType){
                case "WHITECARD":
                    ReceiptProcessActivity.this.myOPTService.PrepareCustomerReceipt(ReceiptProcessActivity.this.getIntent().getStringExtra("QRCodeData"));
                    break;
                case "CARD":
                    break;
            }

        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {}
    };

    protected OPTService myOPTService;

    private List<String> receipts;

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            try {
                String action = intent.getAction();
                if (ReceiptProcessActivity.ACTION_USB_PERMISSION.equals(action)) {
                    synchronized (this) {
                        UsbManager usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);
                        UsbDevice usbDevice = (UsbDevice) intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                        if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                            if (usbManager != null && usbDevice != null) {
                                //"[L]<img>" + PrinterTextParserImg.bitmapToHexadecimalString(printer, context.getApplicationContext().getResources().getDrawableForDensity(R.drawable.smartfuel_logo,DisplayMetrics.DENSITY_LOW,getTheme()))+"</img>\n" +
                                EscPosPrinter printer = new EscPosPrinter(new UsbConnection(usbManager, usbDevice), 203, 80f, 45);
                                for (String data: receipts) {
                                    printer.printFormattedTextAndCut(data,500f);
                                }
                            }

                        }
                    }
                }
            }
            catch (Exception e){
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String exceptionAsString = sw.toString();
                new AlertDialog.Builder(context)
                        .setTitle("Printer Error")
                        .setMessage(exceptionAsString)
                        .show();
            }
        }
    };

    private void printUsb() {
        try {
            UsbConnection usbConnection = UsbPrintersConnections.selectElementUSBPrinter(this);
            UsbManager usbManager = (UsbManager) this.getSystemService(Context.USB_SERVICE);

            if (usbConnection == null || usbManager == null) {
                new AlertDialog.Builder(this)
                        .setTitle("Printer Error")
                        .setMessage("Unable to print receipt")
                        .show();
                return;
            }


            PendingIntent permissionIntent = PendingIntent.getBroadcast(
                    this.getApplicationContext(),
                    0,
                    new Intent(this.ACTION_USB_PERMISSION),
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0
            );
            IntentFilter filter = new IntentFilter(this.ACTION_USB_PERMISSION);
            registerReceiver(this.usbReceiver, filter);
            usbManager.requestPermission(usbConnection.getDevice(), permissionIntent);
        } catch (Exception e) {
            setContentView(R.layout.activity_receipt_process);
            TextView t = this.findViewById(R.id.receiptTextView);
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String exceptionAsString = sw.toString();
            t.setText(exceptionAsString);
        }


    }

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {
        this.receipts = ReceiptsManager.getReceiptData(paramList);
        printUsb();
        (new Handler()).postDelayed(new Runnable() {
            public void run() {
                Intent intent = new Intent((Context)ReceiptProcessActivity.this, HomeActivity.class);
                ReceiptProcessActivity.this.startActivity(intent);
            }
        },15000L);
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context)this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
        setContentView(R.layout.activity_present_payment);
    }

    public void pumpAuthorised(long paramLong, int paramInt) {
        //throw new UnsupportedOperationException("Cannot authorise a pump from this screen.");
    }

    public void serviceReady() {
        //throw new UnsupportedOperationException("Cannot manage service state from this screen.");
    }

    public void systemError(String paramString, Throwable paramThrowable) {
        StringWriter stringWriter = new StringWriter();
        paramThrowable.printStackTrace(new PrintWriter(stringWriter));
        Intent intent = new Intent((Context)this, SystemErrorActivity.class);
        intent.putExtra("ErrorMessage", paramString);
        intent.putExtra("ErrorStackTrace", stringWriter.toString());
        startActivity(intent);
        finish();
    }

    public void whiteCardUserRejected(UserResponse paramUserResponse) {
        //throw new UnsupportedOperationException("Cannot manage transactions from this screen.");
    }
}

