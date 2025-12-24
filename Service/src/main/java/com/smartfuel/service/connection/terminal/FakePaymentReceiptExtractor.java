package com.smartfuel.service.connection.terminal;

import android.util.Log;
import com.smartfuel.service.sqlite.models.DmgPayment;

/**
 * Extracts receipt data from FakeServiceConnection responses
 * and stores them in the DmgPayment table for testing.
 */
public class FakePaymentReceiptExtractor {
    
    private static final String TAG = "FakeReceiptExtractor";
    
    /**
     * Extract receipt XHTML from ReceiveMessage2 and store in DmgPayment record
     * 
     * @param receiveMessage2 The response object from FakeServiceConnection
     * @param dmgPayment The DmgPayment record to populate with receipt data
     */
    public static void extractAndStoreFakeReceipts(
            Object receiveMessage2, 
            DmgPayment dmgPayment) {
        
        if (receiveMessage2 == null || dmgPayment == null) {
            Log.w(TAG, "receiveMessage2 or dmgPayment is null");
            return;
        }
        
        try {
            Class<?> clazz = receiveMessage2.getClass();

            // Extract receipt fields via reflection
            // Use getDeclaredField() instead of getField() because ReceiveMessage2 is a private inner class
            java.lang.reflect.Field xhtmlField = clazz.getDeclaredField("paymentReceiptXhtml");
            xhtmlField.setAccessible(true);
            String xhtmlBase64 = (String) xhtmlField.get(receiveMessage2);

            java.lang.reflect.Field docQualifierField = clazz.getDeclaredField("receiptDocumentQualifier");
            docQualifierField.setAccessible(true);
            String docQualifier = (String) docQualifierField.get(receiveMessage2);

            java.lang.reflect.Field reqSigField = clazz.getDeclaredField("receiptRequiresSignature");
            reqSigField.setAccessible(true);
            Boolean reqSig = (Boolean) reqSigField.get(receiveMessage2);

            Log.i(TAG, "Extracted receipt fields - xhtmlBase64: " + (xhtmlBase64 != null ? "present" : "null") +
                ", docQualifier: " + docQualifier + ", reqSig: " + reqSig);

            if (xhtmlBase64 != null && !xhtmlBase64.isEmpty()) {
                // Decode Base64 XHTML
                String decoded = FakePaymentReceiptGenerator.decodeFromBase64(xhtmlBase64);
                Log.i(TAG, "Decoded receipt XHTML: " + (decoded != null ? decoded.length() + " chars" : "null"));

                if ("SaleReceipt".equals(docQualifier)) {
                    dmgPayment.setCustomerReceiptXhtml(decoded);
                    Log.i(TAG, "Stored SaleReceipt for transaction: " + dmgPayment.getTransactionId());
                } else if ("CashierReceipt".equals(docQualifier)) {
                    dmgPayment.setMerchantReceiptXhtml(decoded);
                    if (reqSig != null) {
                        dmgPayment.setRequiresSignature(reqSig);
                    }
                    Log.i(TAG, "Stored CashierReceipt for transaction: " + dmgPayment.getTransactionId());
                } else {
                    Log.w(TAG, "Unknown receipt document qualifier: " + docQualifier);
                }
            } else {
                Log.w(TAG, "No receipt XHTML found in response (xhtmlBase64 is " + (xhtmlBase64 == null ? "null" : "empty") + ")");
            }
        } catch (NoSuchFieldException e) {
            Log.w(TAG, "Receipt field not found in ReceiveMessage2 - this is likely because ReceiveMessage2 is a private inner class", e);
        } catch (IllegalAccessException e) {
            Log.w(TAG, "Cannot access receipt field in ReceiveMessage2", e);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to extract receipt", t);
        }
    }
}

