# Investigation Prompt Ready for Android Studio AI Agent

## Issue Summary
**Kiosk stuck on "Authorising Pump" screen after payment pre-authorisation**

This is related to SF-56 (Grade-Based Transaction Matching Fix) implementation.

## Investigation Prompt Location
📄 **File**: `opt/sf-opt-kiosk/GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`

## What the Prompt Contains

### 1. Context & Root Cause Analysis
- Explains what changed in SF-56
- Why the kiosk might be stuck
- Links to spec: `sf-spec/opt/SF-56_transaction_grade_matching.md`

### 2. Investigation Tasks (7 sections)
- [ ] Grade Format Consistency (CRITICAL)
- [ ] Transaction Lookup Failure
- [ ] Grade Initialization Flow
- [ ] Pump Authorization Event Handling
- [ ] Database State Verification
- [ ] Error Logging & Debugging
- [ ] Testing Scenarios

### 3. Key Files to Check
- `BlueTransactionActivity.java` - Grade selection
- `ForecourtLogic.java` - Query execution (line 401-420)
- `TransactionLogic.java` - Grade initialization
- `OPTService.java` - Grade retrieval
- `ITransaction.java` - Query definition
- Database: `FuelTransaction` table

### 4. Quick Debugging Checklist
- Step 1: Check Logcat for specific keywords
- Step 2: Database inspection SQL queries
- Step 3: Verify grade format (must be 2-digit: "05", "95", etc.)
- Step 4: Compare grade values across the flow

### 5. Common Issues & Solutions
- gradeId is NULL in database
- gradeId format mismatch
- Query returns null but transaction exists
- "Authorising Pump" screen hangs indefinitely

### 6. Additional Context
- SF-56 implementation details
- Why grade filtering is critical
- Contact points if investigation is stuck

## How to Use This Prompt

1. **Copy the entire content** from `GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`
2. **Paste into Android Studio AI Agent** (or your preferred AI tool)
3. **Add context**: "I'm running the OPT Kiosk app and it's stuck on 'Authorising Pump' screen after pre-auth"
4. **Ask AI Agent to**:
   - Check the logs for the keywords mentioned
   - Inspect the database for gradeId values
   - Verify grade format consistency
   - Add logging to trace the issue
   - Run the testing scenarios

## Key Points for AI Agent to Focus On

### CRITICAL: Grade Format Consistency
- Grade must be formatted to 2-digit zero-padded format: "05", "95", "91"
- NOT: "5", "95 ", " 95", null
- Must be consistent in:
  1. selectedGrades map (ForecourtLogic)
  2. FuelTransaction.gradeId (database)
  3. Query parameter (ForecourtLogic.FuelTransactionComplete)

### CRITICAL: Transaction Lookup
- If `getCurrentTransactionByGrade()` returns null → transaction not found
- This causes "Authorising Pump" screen to hang
- Check if grade in database matches grade in query

### CRITICAL: Grade Initialization
- Grade must be passed to `initialiseTransaction()` with gradeId parameter
- Grade must be saved to FuelTransaction.gradeId
- If gradeId is null in database → grade was not saved

## Expected Behavior (for comparison)
1. User selects grade (e.g., "95")
2. Grade formatted to "95" and stored in selectedGrades map
3. Transaction initialized with gradeId="95"
4. FuelTransaction.gradeId saved as "95" in database
5. Pump sends fuel delivery event with gradeId="95"
6. Grade formatted to "95" in query
7. `getCurrentTransactionByGrade()` finds transaction with matching gradeId
8. Pump authorization completes successfully
9. "Authorising Pump" screen closes

## Files Modified in SF-56
- `ITransaction.java` - Added `getCurrentTransactionByGrade()` query
- `ITransactionRepository.java` - Added interface method
- `TransactionDataSource.java` - Added wrapper implementation
- `TransactionLogic.java` - Added overloaded `initialiseTransaction()` with grade
- `OPTService.java` - Updated to pass grade during initialization
- `ForecourtLogic.java` - Updated to use grade-filtered queries

## Next Steps
1. Share the investigation prompt with AI Agent
2. Let AI Agent check logs and database
3. Have AI Agent add logging if needed
4. Run testing scenarios
5. Report findings back

