package com.smartfuel.service.connection.terminal;

import android.util.Base64;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Generates realistic fake receipt XHTML for testing purposes.
 * Used by FakeServiceConnection to simulate DMG terminal receipts.
 */
public class FakePaymentReceiptGenerator {
    
    private static final SimpleDateFormat dateFormat = 
        new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US);
    
    /**
     * Generate a customer-facing sale receipt (SaleReceipt)
     */
    public static String generateSaleReceipt(String cardSignature, long amountCents, String terminalId) {
        String amount = String.format("%.2f", amountCents / 100.0);
        String timestamp = dateFormat.format(new Date());
        
        String html = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<html>" +
            "<head><title>Sale Receipt</title></head>" +
            "<body style=\"font-family:monospace; font-size:12px; margin:10px;\">" +
            "<div style=\"text-align:center;\">" +
            "<h2>FUEL RECEIPT</h2>" +
            "<hr style=\"border:1px solid #000;\"/>" +
            "</div>" +
            "<p><b>Terminal ID:</b> " + escapeHtml(terminalId) + "</p>" +
            "<p><b>Card:</b> " + escapeHtml(cardSignature) + "</p>" +
            "<p><b>Amount:</b> $" + amount + "</p>" +
            "<p><b>Status:</b> APPROVED</p>" +
            "<p><b>Receipt Type:</b> Sale Receipt</p>" +
            "<p><b>Date/Time:</b> " + timestamp + "</p>" +
            "<hr style=\"border:1px solid #000;\"/>" +
            "<div style=\"text-align:center;\">" +
            "<p>Thank you for your purchase</p>" +
            "<p style=\"font-size:10px;\">Fake Terminal - Testing Only</p>" +
            "</div>" +
            "</body>" +
            "</html>";
        
        return html;
    }
    
    /**
     * Generate a merchant-facing cashier receipt (CashierReceipt)
     */
    public static String generateCashierReceipt(String cardSignature, long amountCents, String terminalId) {
        String amount = String.format("%.2f", amountCents / 100.0);
        String timestamp = dateFormat.format(new Date());
        
        String html = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<html>" +
            "<head><title>Cashier Receipt</title></head>" +
            "<body style=\"font-family:monospace; font-size:12px; margin:10px;\">" +
            "<div style=\"text-align:center;\">" +
            "<h2>MERCHANT RECEIPT</h2>" +
            "<hr style=\"border:1px solid #000;\"/>" +
            "</div>" +
            "<p><b>Terminal ID:</b> " + escapeHtml(terminalId) + "</p>" +
            "<p><b>Card:</b> " + escapeHtml(cardSignature) + "</p>" +
            "<p><b>Amount:</b> $" + amount + "</p>" +
            "<p><b>Status:</b> APPROVED</p>" +
            "<p><b>Receipt Type:</b> Cashier Receipt</p>" +
            "<p><b>Signature Required:</b> Yes</p>" +
            "<p><b>Date/Time:</b> " + timestamp + "</p>" +
            "<hr style=\"border:1px solid #000;\"/>" +
            "<div style=\"text-align:center;\">" +
            "<p>Merchant Copy</p>" +
            "<p style=\"font-size:10px;\">Fake Terminal - Testing Only</p>" +
            "</div>" +
            "</body>" +
            "</html>";
        
        return html;
    }
    
    /**
     * Encode XHTML as Base64 for transmission
     */
    public static String encodeAsBase64(String xhtml) {
        if (xhtml == null) return null;
        return Base64.encodeToString(xhtml.getBytes(), Base64.DEFAULT);
    }
    
    /**
     * Decode Base64-encoded XHTML
     */
    public static String decodeFromBase64(String encoded) {
        if (encoded == null) return null;
        try {
            return new String(Base64.decode(encoded, Base64.DEFAULT));
        } catch (Throwable t) {
            return encoded; // Return as-is if decode fails
        }
    }
    
    /**
     * Escape HTML special characters
     */
    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&#39;");
    }
}

