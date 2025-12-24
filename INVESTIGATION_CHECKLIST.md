# Investigation Checklist - Grade-Based Transaction Matching

## 📋 Pre-Investigation
- [ ] Read `INVESTIGATION_COMPLETE.md` (this summary)
- [ ] Understand the issue: Kiosk stuck on "Authorising Pump" screen
- [ ] Know the root cause: SF-56 grade-based transaction matching
- [ ] Have AI agent ready (Android Studio AI, Claude, ChatGPT, etc.)

## 🚀 Investigation Setup
- [ ] Open `QUICK_START_INVESTIGATION.md`
- [ ] Open `COPY_PASTE_AI_PROMPT.txt`
- [ ] Copy entire content from `COPY_PASTE_AI_PROMPT.txt`
- [ ] Paste into AI agent
- [ ] Add context: "I'm running the OPT Kiosk app and it's stuck on 'Authorising Pump' screen"

## 🔍 AI Agent Investigation Tasks

### Phase 1: Log Analysis
- [ ] Check Logcat for keywords: "ForecourtLogic", "TransactionLogic", "OPTService"
- [ ] Look for: "FuelTransactionComplete called"
- [ ] Look for: "Formatted gradeId"
- [ ] Look for: "Query result"
- [ ] Look for: "Transaction NOT FOUND"
- [ ] Look for: Any NullPointerException
- [ ] Report findings to user

### Phase 2: Database Inspection
- [ ] Run: `SELECT id, pumpNumber, gradeId, money FROM FuelTransaction ORDER BY id DESC LIMIT 5;`
- [ ] Check if gradeId is null
- [ ] Check if gradeId format is correct (2-digit: "05", "95", etc.)
- [ ] Run: `SELECT t.id, t.status, ft.pumpNumber, ft.gradeId FROM Transaction t JOIN FuelTransaction ft ON t.FuelTransactionId = ft.id ORDER BY t.id DESC LIMIT 5;`
- [ ] Verify transaction exists with matching gradeId
- [ ] Report findings to user

### Phase 3: Grade Format Verification
- [ ] Verify grade format is 2-digit zero-padded: "05", "95", "91"
- [ ] Check for incorrect formats: "5", "95 ", " 95", null
- [ ] If gradeId is null → grade was not saved during initialization
- [ ] If gradeId is "5" → formatting failed
- [ ] Report findings to user

### Phase 4: Grade Initialization Flow
- [ ] Check if grade is being selected in UI
- [ ] Verify `setSelectedGrade()` is being called
- [ ] Check if `getSelectedGrade()` returns non-null value
- [ ] Verify transaction initialization is called with grade parameter
- [ ] Check if grade is saved to FuelTransaction.gradeId
- [ ] Report findings to user

### Phase 5: Transaction Lookup
- [ ] Check if `getCurrentTransactionByGrade()` is being called
- [ ] Verify query parameters are correct:
  - [ ] terminalId: matches current terminal
  - [ ] pumpNumber: matches fuel delivery event pumpNumber
  - [ ] gradeId: is 2-digit formatted
  - [ ] status: is PUMP_AUTHORIZED (3)
- [ ] If query returns null → transaction not found
- [ ] Report findings to user

### Phase 6: Add Logging (if needed)
- [ ] Add logging in `ForecourtLogic.FuelTransactionComplete()` line 405
- [ ] Log: terminalId, pumpNumber, formattedGradeId, query result
- [ ] Add logging in `TransactionLogic.initialiseTransaction()`
- [ ] Log: gradeId before and after formatting
- [ ] Add logging in `OPTService.initialiseTransaction()`
- [ ] Log: retrieved selected grade
- [ ] Rebuild and test

### Phase 7: Testing Scenarios
- [ ] Test with single grade (e.g., only "95")
- [ ] Test with multiple grades on same pump
- [ ] Test with grade "5" (single digit - must format to "05")
- [ ] Test with grade "95" (already 2 digits)
- [ ] Check database after each test for gradeId values
- [ ] Report findings to user

## 📊 Expected Findings

### If Working Correctly
- ✅ gradeId is NOT null in database
- ✅ gradeId is 2-digit format: "05", "95", "91"
- ✅ Query returns correct transaction (not null)
- ✅ Pump authorization completes successfully
- ✅ "Authorising Pump" screen closes

### If Not Working
- ❌ gradeId is null in database → grade not saved
- ❌ gradeId is "5" instead of "05" → formatting failed
- ❌ Query returns null → grade mismatch
- ❌ Pump authorization hangs → transaction lookup failed

## 🎯 Critical Questions for AI Agent

1. What does the Logcat show?
2. What are the gradeId values in the database?
3. Is the grade being saved during initialization?
4. Is the query returning null?
5. What is the grade format mismatch (if any)?
6. Is the grade being passed to initialiseTransaction()?
7. Is setSelectedGrade() being called?
8. Is getSelectedGrade() returning non-null value?

## 📝 Investigation Report Template

### Issue Summary
- Kiosk stuck on "Authorising Pump" screen
- Related to SF-56 (Grade-Based Transaction Matching Fix)

### Findings
- [ ] Logcat shows: _______________
- [ ] Database gradeId values: _______________
- [ ] Grade format: _______________
- [ ] Query result: _______________
- [ ] Root cause: _______________

### Solution
- [ ] Grade not saved → Fix initialization
- [ ] Grade format mismatch → Fix formatting
- [ ] Query returns null → Fix query or data
- [ ] Other: _______________

### Next Steps
- [ ] Fix the issue
- [ ] Add logging to prevent future issues
- [ ] Run tests to verify fix
- [ ] Update SF-56 ticket with findings

## ✅ Success Criteria
- ✅ Transaction lookup returns correct transaction (not null)
- ✅ Grade format is consistent throughout flow (always 2-digit)
- ✅ Pump authorization completes without hanging
- ✅ "Authorising Pump" screen closes and proceeds to next step
- ✅ No null pointer exceptions or query failures in logs

## 📚 Reference Documents
- Spec: `sf-spec/opt/SF-56_transaction_grade_matching.md`
- Jira: SF-56
- Investigation Prompt: `COPY_PASTE_AI_PROMPT.txt`
- Quick Start: `QUICK_START_INVESTIGATION.md`

## 🎓 Key Concepts
- **Grade Format**: Must be 2-digit zero-padded (e.g., "05", "95")
- **Transaction Matching**: Filter by terminalId, status, pumpNumber, AND gradeId
- **Why It Hangs**: If query returns null, pump authorization cannot proceed
- **Root Cause**: Grade not saved, format mismatch, or query failure

---

**Investigation Status**: Ready to start
**Time Estimate**: 35-65 minutes
**Next Action**: Open QUICK_START_INVESTIGATION.md

