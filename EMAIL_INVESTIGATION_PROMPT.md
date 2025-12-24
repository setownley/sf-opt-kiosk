# Email Sending Issue Investigation Prompt for Android Studio AI Agent

## Context
The OPT Kiosk application has an email receipt delivery feature (SF-51) that sends transaction receipts to customer email addresses. When email sending fails, the app should:
1. Log the error with details
2. Show error message to user on the keyboard screen
3. Allow user to retry or select another option
4. Continue with pump authorisation regardless

## Current Implementation
- **Email sending**: `OPTService.sendTransactionReceipt(long transactionNo, String email)`
- **SMTP Configuration**: Office365 (smtp.office365.com:587) via FluentEmail library
- **Receipt source**: DMG receipt XHTML from DmgPayment table (customerReceiptXhtml field)
- **Error handling**: Exceptions caught and logged, user notified via `BlueEmailEntryFragment.onEmailSendingFailed()`

## Investigation Tasks

### 1. Email Service Configuration
- [ ] Verify SMTP credentials are correctly configured in OPT API appsettings
- [ ] Check if Office365 SMTP server is accessible from kiosk network
- [ ] Verify TLS/SSL certificate validation is not blocking connection
- [ ] Check if firewall/proxy is blocking SMTP port 587
- [ ] Verify email sender address is configured and valid

### 2. Receipt Data Validation
- [ ] Verify transaction receipt exists in DmgPayment table
- [ ] Check if customerReceiptXhtml field contains valid XHTML content
- [ ] Verify receipt is not empty or corrupted
- [ ] Check if Base64 encoding/decoding is working correctly
- [ ] Validate email address format before sending

### 3. FluentEmail Library Issues
- [ ] Check FluentEmail version compatibility
- [ ] Verify FluentEmail is correctly initialized with Office365 settings
- [ ] Check if email attachments or embedded images are causing issues
- [ ] Verify email body encoding (UTF-8, HTML vs Plain text)
- [ ] Check if email size exceeds limits

### 4. Network & Connectivity
- [ ] Verify network connectivity from kiosk to SMTP server
- [ ] Check DNS resolution for smtp.office365.com
- [ ] Verify no network timeouts occurring
- [ ] Check if VPN/proxy authentication is required
- [ ] Monitor network logs for connection failures

### 5. Error Logging & Debugging
- [ ] Enable verbose logging in OPTService.sendTransactionReceipt()
- [ ] Log full exception stack trace with cause
- [ ] Log SMTP connection details (host, port, TLS status)
- [ ] Log email recipient, subject, body size
- [ ] Add timing logs to identify where delay/failure occurs

### 6. Testing Scenarios
- [ ] Test with valid email address
- [ ] Test with invalid email format
- [ ] Test with non-existent email domain
- [ ] Test with network disconnected
- [ ] Test with SMTP server unavailable
- [ ] Test with invalid credentials
- [ ] Test with large receipt content
- [ ] Test with special characters in email

## Key Files to Investigate
- `OPTService.java` - Email sending implementation
- `ForecourtLogic.java` - Transaction receipt retrieval
- `BlueTransactionActivity.java` - Error notification flow
- `BlueEmailEntryFragment.java` - User error display
- `appsettings.json` - SMTP configuration
- `DmgPayment` table - Receipt storage

## Expected Behavior on Failure
1. Exception caught in sendTransactionReceipt()
2. Error logged with full stack trace
3. notifyEmailSendingFailed() called with error message
4. UI thread updates BlueEmailEntryFragment
5. User sees error message on keyboard screen
6. User can retry or select another option
7. Pump authorisation continues regardless

## Success Criteria
- Email sent successfully to valid address
- Error message displayed for invalid scenarios
- User can retry without app crash
- Pump authorisation not blocked by email failure
- All errors logged with sufficient detail for debugging

