package com.smartfuel.connection.usb;

import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;

public class UsbDeviceHelper {
    public static UsbEndpoint findEndpointIn(UsbInterface paramUsbInterface) {
        if (paramUsbInterface != null) {
            int i = paramUsbInterface.getEndpointCount();
            for (byte b = 0; b < i; b++) {
                UsbEndpoint usbEndpoint = paramUsbInterface.getEndpoint(b);
                if (usbEndpoint.getType() == 2 && usbEndpoint.getDirection() == 0)
                    return usbEndpoint;
            }
        }
        return null;
    }

    public static UsbInterface findPrinterInterface(UsbDevice paramUsbDevice) {
        if (paramUsbDevice == null)
            return null;
        int i = paramUsbDevice.getInterfaceCount();
        for (byte b = 0; b < i; b++) {
            UsbInterface usbInterface = paramUsbDevice.getInterface(b);
            if (usbInterface.getInterfaceClass() == 7)
                return usbInterface;
        }
        return null;
    }
}

