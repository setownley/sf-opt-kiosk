# SF-51 Specification Update Summary

## Key Change: Deferred Receipt Delivery

**Previous Flow**: Email/Print receipt immediately after pre-auth
**New Flow**: Save choice during pre-auth, execute during Completion

---

## What Changed

### 1. Pre-Auth Phase (Immediate)
- Show receipt delivery prompt (Email/Print/None)
- Show email entry screen if "Email" selected
- **SAVE** receipt delivery choice in transaction
- **SAVE** email address in transaction (if applicable)
- **Authorise pump immediately** (no waiting for print/email)
- Continue workflow to fuel pump

### 2. Completion Phase (Later)
- When Completion request is sent:
  1. Receive Completion response (contains receipt data)
  2. **SAVE Completion receipt to DmgPayment table** (customerReceiptXhtml field)
  3. Retrieve saved receipt delivery choice from transaction
  4. Execute action based on saved choice (using Completion receipt):
     - **Email**: Send **Completion receipt** to saved email address (async)
     - **Print**: Print **Completion receipt** via USB (async)
     - **None**: Do nothing
  5. Log result (success/failure)
  6. Continue transaction completion regardless of print/email outcome

---

## Database Changes

### New Transaction Fields
- `receiptDeliveryChoice` – Enum: "Email", "Print", "None"
- `receiptEmailAddress` – String (nullable, only if choice is "Email")

### Completion Receipt Storage
- **When**: Completion response received
- **Where**: `DmgPayment` table (customerReceiptXhtml field)
- **What**: Completion receipt (from Completion response)
- **Used for**: Email/print operations during Completion processing
- **Important**: This is the receipt used for email/print, NOT the pre-auth receipt

---

## Code Changes Required

### 1. BlueTransactionActivity
- Save receipt delivery choice in transaction (not execute immediately)
- Save email address in transaction (if applicable)
- Authorise pump immediately after saving

### 2. ForecourtLogic (or Completion Handler)
- During Completion processing:
  - Receive Completion response (contains receipt data)
  - **SAVE Completion receipt to DmgPayment table**
  - Retrieve saved receipt delivery choice from transaction
  - Call `OPTService.sendTransactionReceipt()` or `OPTService.printTransactionReceipt()` based on choice
  - Continue regardless of print/email result

### 3. OPTService
- `sendTransactionReceipt()` – Called during Completion (not pre-auth)
  - Retrieves Completion receipt from DmgPayment table
  - Sends Completion receipt to email address
- `printTransactionReceipt()` – New method for printing during Completion
  - Retrieves Completion receipt from DmgPayment table
  - Prints Completion receipt via USB
- Both methods: async, error handling, logging only (no UI callbacks)
- **Important**: Both methods use Completion receipt, not pre-auth receipt

### 4. Transaction Model
- Add `receiptDeliveryChoice` field
- Add `receiptEmailAddress` field

---

## Benefits

✅ Pump authorisation not delayed by print/email operations
✅ Receipt data from Completion response (more reliable)
✅ Cleaner separation of concerns (pre-auth vs completion)
✅ Better error handling (no user-facing errors during completion)
✅ Simpler UI flow (no waiting for async operations)

