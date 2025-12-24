# AI Testing Prompt: Receipt Delivery on Completion Failure

## Objective
Test that receipt emails are sent when Completion fails (for both DMG and Fake payment terminals), and verify receipt data is captured and sent correctly.

## Prerequisites
- Android Studio with OPT Kiosk project open
- Logcat window visible and filtering for relevant logs
- Test email configured in the system
- Both DMG and Fake payment terminals available for testing

## Manual Steps for Tester

### Setup Phase
1. Open Android Studio and run the OPT Kiosk app on emulator/device
2. Navigate to fuel pump selection screen
3. Select a pump and fuel grade
4. Proceed to pre-authorization

### Pre-Auth Phase
5. When receipt delivery prompt appears, select **"Email receipt"**
6. Enter a test email address (e.g., test@example.com)
7. Confirm the email entry
8. Proceed to fuel pump (pump should be authorized)

### Completion Phase - Simulate Failure
9. **For DMG Terminal**: Simulate Completion failure by:
   - Disconnecting payment terminal or
   - Triggering a network error or
   - Using DMG test mode to force failure response
10. **For Fake Terminal**: Simulate capture failure by:
    - Triggering capture failure in Fake terminal or
    - Using test mode to force 3 retry attempts then fail

### AI Agent Testing Instructions

**After manual steps are complete, AI Agent should:**

1. **Capture Logcat Output**
   - Run: `adb logcat | grep -E "(ExecuteReceiptDelivery|sendTransactionReceipt|CardTransactionCaptureFailed|onDmgCaptureFailed|FakePaymentReceipt|Email sent)" > receipt_test_logs.txt`
   - Wait 30 seconds for logs to accumulate
   - Stop capture (Ctrl+C)

2. **Verify DMG Terminal Failure Flow**
   - Search logs for: `onDmgCaptureFailed`
   - Confirm: `ExecuteReceiptDelivery` appears after failure
   - Confirm: `sendTransactionReceipt` is called
   - Confirm: Email is sent (look for "Email sent successfully" or API call logs)
   - Confirm: Transaction status is `CARD_CAPTURE_REJECTED`

3. **Verify Fake Terminal Failure Flow**
   - Search logs for: `CardTransactionCaptureFailed`
   - Confirm: Retry attempts appear (up to 3 times)
   - Confirm: `FakePaymentReceipt` logs appear after retries exhausted
   - Confirm: `ExecuteReceiptDelivery` appears after receipt storage
   - Confirm: `sendTransactionReceipt` is called
   - Confirm: Email is sent

4. **Verify Receipt Data Capture**
   - Search logs for: `DmgPayment` or `customerReceiptXhtml`
   - Confirm: Receipt data is stored in database
   - Confirm: Receipt contains transaction details (amount, date, etc.)
   - Confirm: Receipt is not null/empty

5. **Verify Email Sending**
   - Search logs for: `Email sent successfully` or `POST /api/transaction/receipt/email`
   - Confirm: Email address matches entered address
   - Confirm: No email errors in logs
   - Confirm: Email sending doesn't block transaction completion

6. **Generate Test Report**
   - Create file: `receipt_delivery_test_report.txt`
   - Document:
     - Test date/time
     - Terminal type tested (DMG/Fake)
     - All log entries found
     - Pass/Fail status for each verification step
     - Any errors or warnings encountered

## Expected Log Messages

### DMG Terminal Success Path
```
onDmgCaptureComplete: Completion successful
ExecuteReceiptDelivery: Processing receipt delivery for transaction: [ID], choice: Email
sendTransactionReceipt: Sending receipt to [email]
Email sent successfully to [email]
```

### DMG Terminal Failure Path
```
onDmgCaptureFailed: Completion failed, reason: [reason]
ExecuteReceiptDelivery: Processing receipt delivery for transaction: [ID], choice: Email
sendTransactionReceipt: Sending receipt to [email]
Email sent successfully to [email]
```

### Fake Terminal Success Path
```
CardTransactionCaptureComplete: Capture successful
FakePaymentReceipt: Starting to store fake payment receipt
ExecuteReceiptDelivery: Processing receipt delivery for transaction: [ID], choice: Email
sendTransactionReceipt: Sending receipt to [email]
Email sent successfully to [email]
```

### Fake Terminal Failure Path
```
CardTransactionCaptureFailed: Capture failed, retrying (attempt 1/3)
CardTransactionCaptureFailed: Capture failed, retrying (attempt 2/3)
CardTransactionCaptureFailed: Capture failed, retrying (attempt 3/3)
CardTransactionCaptureFailed: Max retries exhausted, marking as CARD_CAPTURE_REJECTED
FakePaymentReceipt: Starting to store fake payment receipt
ExecuteReceiptDelivery: Processing receipt delivery for transaction: [ID], choice: Email
sendTransactionReceipt: Sending receipt to [email]
Email sent successfully to [email]
```

## Success Criteria

✅ **All of the following must be true:**
- [ ] Receipt delivery is triggered on both success and failure
- [ ] Email is sent even when payment fails
- [ ] Receipt data is captured and stored
- [ ] Email address is correct
- [ ] No errors block the transaction completion
- [ ] Logs show complete flow from failure to email sent
- [ ] Works for both DMG and Fake terminals

## Troubleshooting

If logs are missing:
1. Check if app is running: `adb shell ps | grep smartfuel`
2. Clear logcat: `adb logcat -c`
3. Restart app and repeat test
4. Check if logging is enabled in OPTService.java

If email is not sent:
1. Verify email address was entered correctly
2. Check OPT API logs for email sending errors
3. Verify SMTP configuration in OPT API
4. Check if receipt data exists in DmgPayment table

