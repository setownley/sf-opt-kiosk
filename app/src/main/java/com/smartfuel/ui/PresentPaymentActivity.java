package com.smartfuel.ui;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;

import com.smartfuel.R;
import com.smartfuel.connection.usb.ConnectionException;
import com.smartfuel.connection.usb.UsbConnection;
import com.smartfuel.connection.usb.UsbPrintersConnections;
import com.smartfuel.enums.TransactionProcessType;
import com.smartfuel.escposprinter.EscPosPrinter;
import com.smartfuel.models.kiosk.UserResponse;
import com.smartfuel.models.transaction.IM30Transaction;
import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.pax.im30.Terminal;
import com.smartfuel.service.OPTService;
import com.smartfuel.service.IServiceEvents;
import com.smartfuel.transaction.CardTransaction;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParseException;
import java.util.List;
import java.util.Locale;

public class PresentPaymentActivity extends BaseActivity implements IServiceEvents {
    protected String cardType = "CARD";
    protected Handler myHandler;
    protected OPTService myOPTService;
    protected Runnable myRunnable;
    protected long processAmount;
    protected String pumpNo;
    protected String userQRCode = "";
    private long currentTrxId;

    private ServiceConnection mConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName componentName, IBinder binder) {
            OPTService.LocalBinder localBinder = (OPTService.LocalBinder) binder;
            PresentPaymentActivity.this.myOPTService = localBinder.getServiceInstance();
            try {
                myOPTService.initialiseTransaction(pumpNo, processAmount); // service will raise an event when the IM30 Terminal responds. Event will navigate user to transaction in progress screen.
                // now monitor the card terminal for messages
                Thread monitorThread = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            myOPTService.monitorTransactionState();
                        } catch (IOException e) {
                            systemError("Service Unavailable",e);
                        } catch (ConnectionException e) {
                            systemError("Service Unavailable",e);
                        }
                    }
                });
                monitorThread.start();
            } catch (InterruptedException e) {
                systemError("Service Unavailable",e);
            }
        }

        public void onServiceDisconnected(ComponentName param1ComponentName) {
        }
    };

    private long trnAmountConversion(String stringAmount) {
        NumberFormat numberFormat = NumberFormat.getNumberInstance(Locale.US);
        long longAmount = 0L;
        if (numberFormat instanceof DecimalFormat)
            ((DecimalFormat) numberFormat).setParseBigDecimal(true);
        try {
            longAmount = numberFormat.parse(stringAmount.replaceAll("[^\\d]", "")).longValue();
        } catch (ParseException parseException) {
            startActivity(new Intent((Context) this, PumpSelectActivity.class));
            finish();
        }
        return longAmount;
    }

    public void customerReceiptDataReady(List<WhiteCardReceipt> paramList) {
    }

    protected void onCreate(Bundle paramBundle) {
        super.onCreate(paramBundle);
        bindService(new Intent((Context) this, OPTService.class), this.mConnection, BIND_AUTO_CREATE);
        setContentView(R.layout.activity_present_payment);

        Button cancelBtn = (Button) this.findViewById(R.id.cancelBtn);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    myOPTService.cancelCardTransaction(pumpNo);
                } catch (IOException e) {
                    systemError("Service Unavailable",e);
                } catch (ConnectionException e) {
                    systemError("Service Unavailable",e);
                } catch (InterruptedException e) {
                    systemError("Service Unavailable",e);
                }
                Intent intent = new Intent((Context) PresentPaymentActivity.this, HomeActivity.class);
                PresentPaymentActivity.this.startActivity(intent);
                PresentPaymentActivity.this.finish();
            }
        });

        this.pumpNo = getIntent().getStringExtra("selectedPump");
        this.processAmount = trnAmountConversion(getIntent().getStringExtra("trnAmount"));


        Button debugBtn = (Button) this.findViewById(R.id.debugBtn);
        debugBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    myOPTService.cancelCardTransaction(pumpNo);
                } catch (IOException e) {
                    systemError("Service Unavailable",e);
                } catch (ConnectionException e) {
                    systemError("Service Unavailable",e);
                } catch (InterruptedException e) {
                    systemError("Service Unavailable",e);
                }
                userQRCode = "{\"user\":\"b91aaf7d-dfc0-4866-97b7-e039d240fec7\",\"vehicleRegistration\":\"Yrf-18g\",\"vehicleOdometer\":\"555231\"}";
                Intent i = new Intent(PresentPaymentActivity.this, TransactionProcessActivity.class);
                i.putExtra("cardType", "WHITECARD");
                i.putExtra("selectedPump", pumpNo);
                i.putExtra("processAmount", processAmount);
                i.putExtra("QRCodeData", userQRCode);
                startActivity(i);
            }
        });



    }

    public boolean onKeyDown(int paramInt, KeyEvent paramKeyEvent) {
        char c = (char) paramKeyEvent.getUnicodeChar();
        if (c == '|') {
            this.myHandler.removeCallbacks(this.myRunnable);
            Intent intent = new Intent((Context) this, TransactionProcessActivity.class);
            this.cardType = "WHITECARD";
            intent.putExtra("cardType", "WHITECARD");
            intent.putExtra("selectedPump", this.pumpNo);
            intent.putExtra("processAmount", this.processAmount);
            intent.putExtra("QRCodeData", this.userQRCode);
            startActivity(intent);
            finish();
        } else if (paramInt != 59) {
            this.userQRCode += c;
        }
        return true;
    }

    public boolean onKeyUp(int paramInt, KeyEvent paramKeyEvent) {
        return true;
    }

    public void pumpAuthorised(long paramLong, int paramInt) {
    }

    public void serviceReady() {
    }

    public void systemError(String paramString, Throwable paramThrowable) {
        Log.e("TransactionActivity", "SystemError", paramThrowable);
        StringWriter stringWriter = new StringWriter();
        paramThrowable.printStackTrace(new PrintWriter(stringWriter));
        Intent intent = new Intent((Context) this, SystemErrorActivity.class);
        intent.putExtra("ErrorMessage", paramString);
        intent.putExtra("ErrorStackTrace", stringWriter.toString());
        startActivity(intent);
        finish();
    }

    public void whiteCardUserRejected(UserResponse paramUserResponse) {
    }
}
