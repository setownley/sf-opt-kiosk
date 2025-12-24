# Investigation Prompt Summary - Grade-Based Transaction Matching Issue

## Problem
**Kiosk stuck on "Authorising Pump" screen after payment pre-authorisation**

## Root Cause
The SF-56 implementation added grade-based transaction matching. If the grade is not properly formatted or saved, the query `getCurrentTransactionByGrade()` returns null, causing the pump authorization to fail and the UI to hang.

## Files Created for Investigation

### 1. Main Investigation Prompt
📄 **`GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`** (237 lines)
- Complete investigation guide with 7 investigation tasks
- Quick debugging checklist
- Common issues & solutions
- Key files to check
- Expected behavior

### 2. Copy-Paste Ready Prompt
📄 **`COPY_PASTE_AI_PROMPT.txt`** (150 lines)
- Ready to copy and paste into AI agent
- Condensed version of main prompt
- Includes all critical information
- Easy to share with AI tools

### 3. Quick Reference
📄 **`AI_AGENT_INVESTIGATION_READY.md`** (150 lines)
- Overview of what's in the investigation prompt
- How to use the prompt
- Key points for AI agent to focus on
- Expected behavior for comparison

## How to Use

### Option 1: Use the Main Prompt
1. Open `GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`
2. Share with Android Studio AI Agent or your preferred AI tool
3. Let AI agent follow the investigation tasks

### Option 2: Use Copy-Paste Prompt
1. Open `COPY_PASTE_AI_PROMPT.txt`
2. Copy entire content
3. Paste into AI agent (Claude, ChatGPT, Android Studio AI, etc.)
4. Add context: "I'm running the OPT Kiosk app and it's stuck on 'Authorising Pump' screen"

### Option 3: Use Quick Reference
1. Read `AI_AGENT_INVESTIGATION_READY.md` first
2. Understand the issue and what to look for
3. Then use one of the above prompts

## What AI Agent Should Focus On

### CRITICAL: Grade Format
- Must be 2-digit zero-padded: "05", "95", "91"
- NOT: "5", "95 ", " 95", null
- Check in: selectedGrades map, database, query

### CRITICAL: Transaction Lookup
- If `getCurrentTransactionByGrade()` returns null → transaction not found
- This causes the hang
- Check if grade in database matches grade in query

### CRITICAL: Grade Initialization
- Grade must be passed to `initialiseTransaction()` with gradeId parameter
- Grade must be saved to FuelTransaction.gradeId
- If gradeId is null in database → grade was not saved

## Investigation Checklist

- [ ] Check Logcat for keywords: "ForecourtLogic", "TransactionLogic", "OPTService"
- [ ] Run database queries to check gradeId values
- [ ] Verify grade format (2-digit zero-padded)
- [ ] Check if grade is being saved during initialization
- [ ] Verify query is returning correct transaction (not null)
- [ ] Add logging to trace the issue
- [ ] Run testing scenarios with different grades

## Key Files Modified in SF-56
- `ITransaction.java` - Added `getCurrentTransactionByGrade()` query
- `ITransactionRepository.java` - Added interface method
- `TransactionDataSource.java` - Added wrapper implementation
- `TransactionLogic.java` - Added overloaded `initialiseTransaction()` with grade
- `OPTService.java` - Updated to pass grade during initialization
- `ForecourtLogic.java` - Updated to use grade-filtered queries

## Spec Reference
📄 `sf-spec/opt/SF-56_transaction_grade_matching.md`

## Next Steps
1. Choose which prompt to use (main, copy-paste, or quick reference)
2. Share with AI agent
3. Let AI agent investigate logs and database
4. Have AI agent add logging if needed
5. Run testing scenarios
6. Report findings back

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

## Questions for AI Agent to Answer
1. What does the Logcat show?
2. What are the gradeId values in the database?
3. Is the grade being saved during initialization?
4. Is the query returning null?
5. What is the grade format mismatch (if any)?
6. Is the grade being passed to initialiseTransaction()?
7. Is setSelectedGrade() being called?
8. Is getSelectedGrade() returning non-null value?

