# Grade-Based Transaction Matching Investigation Prompt for Android Studio AI Agent

## Issue
**Kiosk stuck on "Authorising Pump" screen after payment pre-authorisation**

This is likely related to SF-56 (Grade-Based Transaction Matching Fix) implementation. The kiosk cannot find the correct transaction after pre-auth because the grade-based query is failing.

## Spec Reference
See: `sf-spec/opt/SF-56_transaction_grade_matching.md`

## Root Cause Analysis

### What Changed (SF-56)
1. **Transaction initialization** now saves the selected grade to `FuelTransaction.gradeId`
2. **Pump authorization** uses `getCurrentTransactionByGrade()` query that filters by:
   - terminalId
   - status (PUMP_AUTHORIZED)
   - pumpNumber
   - **gradeId** (NEW - this is the critical addition)

### Why It Might Be Stuck
The "Authorising Pump" screen waits for the pump authorization response. If the transaction lookup fails:
- `getCurrentTransactionByGrade()` returns null
- Pump authorization logic cannot proceed
- UI remains stuck on "Authorising Pump" screen

## Investigation Tasks

### 1. Grade Format Consistency (CRITICAL)
- [ ] **Verify grade is saved during transaction initialization**
  - Check `TransactionLogic.initialiseTransaction()` is called with gradeId parameter
  - Verify grade is formatted to 2-digit zero-padded format: "05", "95", etc.
  - Check `FuelTransaction.gradeId` is NOT null in database

- [ ] **Verify grade format matches in queries**
  - Grade from fuel delivery event must be formatted: `String.format("%1$2s", gradeId).replace(' ', '0')`
  - Query uses formatted grade: `getCurrentTransactionByGrade(..., formattedGradeId)`
  - Example: pump sends "5" → formatted to "05" → query searches for "05"

### 2. Transaction Lookup Failure
- [ ] **Check if `getCurrentTransactionByGrade()` returns null**
  - Add logging in `ForecourtLogic.FuelTransactionComplete()` line 405
  - Log: terminalId, pumpNumber, formattedGradeId, query result
  - If null, the transaction was not found - grade mismatch is likely cause

- [ ] **Verify transaction exists in database**
  - Query: `SELECT * FROM FuelTransaction WHERE pumpNumber = ? AND gradeId = ?`
  - Check if gradeId is null or has unexpected format
  - Compare with expected formatted grade

### 3. Grade Initialization Flow
- [ ] **Trace grade from UI selection to database**
  - `BlueTransactionActivity.onGradeSelected()` → calls `setSelectedGrade()`
  - `OPTService.initialiseTransaction()` → retrieves grade via `getSelectedGrade()`
  - `TransactionLogic.initialiseTransaction()` → saves grade to FuelTransaction
  - Add logging at each step

- [ ] **Check `ForecourtLogic.setSelectedGrade()` formatting**
  - Grade must be formatted to 2-digit: `if (gradeId.length() == 1) gradeId = "0" + gradeId;`
  - Verify grade is stored in `selectedGrades` map correctly

### 4. Pump Authorization Event Handling
- [ ] **Check `ForecourtLogic.FuelTransactionComplete()` execution**
  - Verify method is called when pump sends fuel delivery event
  - Log the fuel delivery event data: fuelPointId, fuelGradeId, volume
  - Log formatted grade before query: `String.format("%1$2s", ft.getFuelGradeId()).replace(' ', '0')`

- [ ] **Verify query parameters are correct**
  - terminalId: should match current terminal
  - pumpNumber: should match fuel delivery event pumpNumber
  - gradeId: should be 2-digit formatted
  - status: should be PUMP_AUTHORIZED (3)

### 5. Database State Verification
- [ ] **Check FuelTransaction table**
  - Verify gradeId column exists (it should - already in schema)
  - Check if gradeId is null for recent transactions
  - Verify pumpNumber matches fuel delivery event

- [ ] **Check Transaction table**
  - Verify transaction status is PUMP_AUTHORIZED (3)
  - Verify FuelTransactionId foreign key is set
  - Check transaction time is recent

### 6. Error Logging & Debugging
- [ ] **Add comprehensive logging in ForecourtLogic.java**
  ```
  Line 401: Log "FuelTransactionComplete called with: pumpNumber={}, gradeId={}, volume={}"
  Line 403: Log "Formatted gradeId: {}"
  Line 405: Log "Query result: {}" (null or transaction id)
  Line 406: Log "Transaction found: {}" or "Transaction NOT FOUND - grade mismatch?"
  ```

- [ ] **Add logging in TransactionLogic.initialiseTransaction()**
  ```
  Log "Initializing transaction with gradeId: {}"
  Log "Formatted gradeId before save: {}"
  Log "Saved to FuelTransaction.gradeId: {}"
  ```

- [ ] **Add logging in OPTService.initialiseTransaction()**
  ```
  Log "Retrieved selected grade: {}"
  Log "Passing grade to initialiseTransaction: {}"
  ```

### 7. Testing Scenarios
- [ ] Test with single grade (e.g., only "95")
- [ ] Test with multiple grades on same pump
- [ ] Test with grade "5" (single digit - must format to "05")
- [ ] Test with grade "95" (already 2 digits)
- [ ] Check database after each test for gradeId values

## Key Files to Check
- `opt/sf-opt-kiosk/app/src/main/java/com/smartfuel/ui/blue/BlueTransactionActivity.java` - Grade selection
- `opt/sf-opt-service/Service/src/main/java/com/smartfuel/service/logic/ForecourtLogic.java` - Query execution (line 401-420)
- `opt/sf-opt-service/Service/src/main/java/com/smartfuel/service/logic/TransactionLogic.java` - Grade initialization
- `opt/sf-opt-service/Service/src/main/java/com/smartfuel/service/OPTService.java` - Grade retrieval
- `opt/sf-opt-service/Service/src/main/java/com/smartfuel/service/sqlite/dao/ITransaction.java` - Query definition
- Database: `FuelTransaction` table - gradeId column

## Expected Behavior
1. User selects grade (e.g., "95")
2. Grade formatted to "95" and stored in selectedGrades map
3. Transaction initialized with gradeId="95"
4. FuelTransaction.gradeId saved as "95" in database
5. Pump sends fuel delivery event with gradeId="95"
6. Grade formatted to "95" in query
7. `getCurrentTransactionByGrade()` finds transaction with matching gradeId
8. Pump authorization completes successfully
9. "Authorising Pump" screen closes

## Success Criteria
- Transaction lookup returns correct transaction (not null)
- Grade format is consistent throughout flow (always 2-digit)
- Pump authorization completes without hanging
- "Authorising Pump" screen closes and proceeds to next step
- No null pointer exceptions or query failures in logs


## Quick Debugging Checklist

### Step 1: Check Logs Immediately After Issue
```
1. Open Android Studio Logcat
2. Filter by: "ForecourtLogic" OR "TransactionLogic" OR "OPTService"
3. Look for:
   - "FuelTransactionComplete called"
   - "Formatted gradeId"
   - "Query result"
   - "Transaction NOT FOUND"
   - Any NullPointerException
```

### Step 2: Database Inspection
```sql
-- Check if gradeId was saved
SELECT id, pumpNumber, gradeId, money FROM FuelTransaction
ORDER BY id DESC LIMIT 5;

-- Check if transaction exists
SELECT t.id, t.status, ft.pumpNumber, ft.gradeId
FROM Transaction t
JOIN FuelTransaction ft ON t.FuelTransactionId = ft.id
ORDER BY t.id DESC LIMIT 5;
```

### Step 3: Verify Grade Format
- Expected format: "05", "95", "91", etc. (always 2 digits)
- NOT: "5", "95 ", " 95", null
- If gradeId is null → grade was not saved during initialization
- If gradeId is "5" → formatting failed

### Step 4: Compare Grade Values
- Grade selected by user: ?
- Grade stored in selectedGrades map: ?
- Grade saved to FuelTransaction: ?
- Grade in fuel delivery event: ?
- Grade used in query: ?
- All must match after formatting!

## Common Issues & Solutions

### Issue: gradeId is NULL in database
**Cause**: Grade not passed to `initialiseTransaction()` or not saved
**Solution**:
- Check `OPTService.initialiseTransaction()` is passing gradeId parameter
- Verify `TransactionLogic.initialiseTransaction(String pumpNo, long transactionAmount, String gradeId)` is called
- Add logging to confirm grade is not null before saving

### Issue: gradeId format mismatch
**Cause**: Grade not formatted consistently
**Solution**:
- Verify `String.format("%1$2s", gradeId).replace(' ', '0')` is applied
- Check both in initialization AND in query
- Example: "5" must become "05" in both places

### Issue: Query returns null but transaction exists
**Cause**: Grade in database doesn't match grade in query
**Solution**:
- Log both values: database gradeId vs query gradeId
- Check for whitespace, case sensitivity, encoding issues
- Verify query joins FuelTransaction correctly

### Issue: "Authorising Pump" screen hangs indefinitely
**Cause**: `getCurrentTransactionByGrade()` returns null, pump authorization cannot proceed
**Solution**:
- Check if transaction lookup is failing (see above)
- Verify pump authorization event is being received
- Check if there's an exception being silently caught

## Additional Context

### SF-56 Implementation Details
- **Query added**: `getCurrentTransactionByGrade()` in ITransaction.java
- **Grade parameter added**: `initialiseTransaction(String pumpNo, long transactionAmount, String gradeId)`
- **Methods updated**:
  - `ForecourtLogic.FuelTransactionComplete()` - uses grade-filtered query
  - `ForecourtLogic.ClearFuelTransactionBuffer()` - uses grade-filtered query
  - `OPTService.initialiseTransaction()` - passes grade to transaction logic

### Why Grade Filtering is Critical
Multiple customers on same pump with different grades:
- Customer 1: pump 1, grade 95
- Customer 2: pump 1, grade 91
- Without grade filter: query returns most recent (wrong customer!)
- With grade filter: query returns correct customer's transaction

## Contact Points for AI Agent
If investigation is stuck:
1. Check if grade is being selected in UI
2. Verify `setSelectedGrade()` is being called
3. Check if `getSelectedGrade()` returns non-null value
4. Verify transaction initialization is called with grade parameter
5. Check database directly for gradeId values

