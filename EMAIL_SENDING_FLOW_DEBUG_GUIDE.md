# Email Sending Flow - Debug Guide

## Overview
Email sending happens **during Completion processing**, not during pre-auth. The flow involves the Kiosk Service calling the OPT API, which then sends the email via SMTP.

## Complete Email Flow

### DMG Terminal Flow

```
Completion Response Received
  ↓
Save Completion receipt to DmgPayment table
  ↓
If Success: onDmgCaptureComplete(transactionId)
If Failure: onDmgCaptureFailed(transactionId, reason)
  ↓
Both paths call: executeReceiptDelivery(transactionId, transaction)
```

### Fake Terminal Flow

```
Capture Attempt
  ↓
If Success: CardTransactionCaptureComplete() → storeFakePaymentReceipt() → executeReceiptDelivery()
If Failure: CardTransactionCaptureFailed() → retry up to 3 times
  ↓
After 3 retries fail: storeFakePaymentReceipt() → executeReceiptDelivery()
```

**Important**: Receipt delivery is executed **regardless of payment success/failure**, as long as receipt data is available. Works for both DMG and Fake terminals.

### 2. **Execute Receipt Delivery** (OPTService.java:1478-1515)
```
executeReceiptDelivery() checks transaction.receiptDeliveryChoice
  ↓
If choice == "Email":
  - Retrieve email from transaction.receiptEmailAddress
  - Call sendTransactionReceipt(transactionId, email)
```

### 3. **Send Transaction Receipt** (OPTService.java:675-833)
**Key Steps:**
1. Validate email address (not empty)
2. Fetch transaction from database
3. Fetch fuel transaction details
4. **Retrieve Completion receipt XHTML** from DmgPayment table
5. Convert XHTML to printable text via `xhtmlToPrintable()`
6. Create CardReceipt object with all transaction details
7. **Call OPT API**: `kioskApiService.sendTransactionReceipt(receipt, email)`
8. Handle ApiException and log errors

### 4. **OPT API Endpoint** (IKioskApiService.java:54-56)
```java
@POST("/api/transaction/receipt/email/{email}")
Call<BaseResponse> sendTransactionReceipt(
    @Body CardReceipt cardReceipt, 
    @Path("email") String email
);
```

### 5. **OPT API Processing** (TransactionController.cs:117-123)
```csharp
[HttpPost("receipt/email/{email}")]
public async Task<ResponseViewModel> SendTransactionReceipt(
    CardReceiptViewModel cardReceipt, 
    string email)
{
    await _appService.SendTransactionReceipt(cardReceipt, email);
    return ResponseViewModel.Ok("Receipt has been sent successfully.");
}
```

### 6. **OPT API App Service** (TransactionAppService.cs:145-155)
```csharp
public async Task SendTransactionReceipt(
    CardReceiptViewModel cardReceipt, 
    string email)
{
    var html = HtmlTemplateHelper.GetTransactionReceiptTemplate(cardReceipt);
    var att = new AttachmentModel(
        "Receipt_" + cardReceipt.TerminalTransactionId + ".pdf",
        PDFHelper.HtmlToPDF(html),
        "application",
        "pdf"
    );
    await _service.SendEmail(email, "SmartFuel Transaction Receipt", html, att);
}
```

### 7. **SMTP Email Sending** (EmailSender.cs)
- Uses FluentEmail + SMTP
- Configuration from appsettings.json:
  - Email:Host (smtp.office365.com)
  - Email:Port (587)
  - Email:Username
  - Email:Password
  - Email:FromAddress
  - Email:FromName

## Email Sending on Completion Failure

**Important**: Email is sent **even if Completion fails**, as long as receipt data is available in the response.

### Failure Scenario Flow
```
Completion Request Sent
  ↓
Completion Response Received (FAILED but contains receipt data)
  ↓
Save Completion receipt to DmgPayment table
  ↓
onDmgCaptureFailed(transactionId, reason) called
  ↓
executeReceiptDelivery(transactionId, transaction) called
  ↓
If choice == "Email": sendTransactionReceipt() called
  ↓
Email sent to customer (regardless of payment failure)
  ↓
User notified of payment failure
```

### Expected Logs on Failure
```
onDmgCaptureFailed: Processing transaction [ID]
ExecuteReceiptDelivery: Processing receipt delivery for transaction: [ID], choice: Email
ExecuteReceiptDelivery: Sending receipt via email to: [EMAIL]
SendTransactionReceipt: Starting email send for transaction: [ID] to: [EMAIL]
SendTransactionReceipt: Email sent successfully to: [EMAIL]
cardTransactionDeclined: Payment failed - [reason]
```

## Debug Checklist

### ✅ Kiosk Side (Java/Android) - Success Scenario
- [ ] Check logs for "ExecuteReceiptDelivery" - should appear after Completion
- [ ] Verify `transaction.receiptDeliveryChoice` is "Email"
- [ ] Verify `transaction.receiptEmailAddress` is not null/empty
- [ ] Check logs for "SendTransactionReceipt" - should show email address
- [ ] Verify DmgPayment table has `customerReceiptXhtml` populated
- [ ] Check logs for "Email sent successfully" or API error

### ✅ Kiosk Side (Java/Android) - DMG Failure Scenario
- [ ] Check logs for "onDmgCaptureFailed" - indicates Completion failed
- [ ] Verify "ExecuteReceiptDelivery" still appears after failure
- [ ] Verify email is still sent despite payment failure
- [ ] Check logs for "Email sent successfully" even on payment failure
- [ ] Verify user sees payment failure message

### ✅ Kiosk Side (Java/Android) - Fake Terminal Success Scenario
- [ ] Check logs for "CardTransactionCaptureComplete" - indicates capture succeeded
- [ ] Verify "FakePaymentReceipt" logs appear - receipt stored
- [ ] Verify "ExecuteReceiptDelivery" appears after receipt storage
- [ ] Verify email is sent if customer requested it
- [ ] Check logs for "Email sent successfully"

### ✅ Kiosk Side (Java/Android) - Fake Terminal Failure Scenario
- [ ] Check logs for "CardTransactionCaptureFailed" - indicates capture failed
- [ ] Verify retry attempts appear in logs (up to 3 times)
- [ ] After 3 retries, verify "FakePaymentReceipt" logs appear
- [ ] Verify "ExecuteReceiptDelivery" appears after receipt storage
- [ ] Verify email is still sent despite payment failure
- [ ] Check logs for "Email sent successfully" even on payment failure

### ✅ OPT API Side (C#)
- [ ] Check OPT API logs for POST `/api/transaction/receipt/email/{email}`
- [ ] Verify CardReceiptViewModel is populated correctly
- [ ] Check SMTP configuration in appsettings.json
- [ ] Verify email credentials are correct
- [ ] Check for SMTP connection errors in logs

### ✅ Database
- [ ] Verify Transaction table has `receiptDeliveryChoice` = "Email"
- [ ] Verify Transaction table has `receiptEmailAddress` populated
- [ ] Verify DmgPayment table has `customerReceiptXhtml` with XHTML content

## Expected Log Messages

**Kiosk Service:**
```
ExecuteReceiptDelivery: Processing receipt delivery for transaction: [ID], choice: Email
ExecuteReceiptDelivery: Sending receipt via email to: [EMAIL]
SendTransactionReceipt: Starting email send for transaction: [ID] to: [EMAIL]
SendTransactionReceipt: Found transaction, terminalTransactionId: [TTID]
SendTransactionReceipt: fetchDmgReceiptData returned [N] receipts
SendTransactionReceipt: Email sent successfully to: [EMAIL]
```

## Common Issues

| Issue | Cause | Solution |
|-------|-------|----------|
| No email logs | executeReceiptDelivery not called | Check onDmgCaptureComplete is triggered |
| receiptDeliveryChoice is null | Not saved during pre-auth | Check saveReceiptDeliveryChoice is called |
| receiptEmailAddress is null | Email entry screen not completed | Check onEmailSubmitted is called |
| No receipt data found | DmgPayment not populated | Check DmgPreauthManager saves receipt |
| API error 401/407 | Kiosk not authenticated | Check kiosk authentication before Completion |
| SMTP error | Email config incorrect | Verify appsettings.json Email settings |

