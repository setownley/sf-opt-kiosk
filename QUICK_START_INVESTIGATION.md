# Quick Start: Investigation Guide

## Problem
Kiosk stuck on "Authorising Pump" screen after payment pre-authorisation.

## Solution: Use AI Agent to Investigate

### Step 1: Get the Prompt
📄 Open: `opt/sf-opt-kiosk/COPY_PASTE_AI_PROMPT.txt`

### Step 2: Copy & Paste
1. Select all text in `COPY_PASTE_AI_PROMPT.txt`
2. Copy to clipboard
3. Open your AI agent (Android Studio AI, Claude, ChatGPT, etc.)
4. Paste the entire prompt

### Step 3: Add Context
Tell the AI agent:
```
"I'm running the OPT Kiosk app and it's stuck on 'Authorising Pump' screen 
after payment pre-authorisation. Please investigate using the prompt above."
```

### Step 4: Let AI Investigate
The AI agent will:
- [ ] Check Logcat for keywords
- [ ] Inspect database for gradeId values
- [ ] Verify grade format (must be 2-digit: "05", "95", etc.)
- [ ] Check if grade is being saved during initialization
- [ ] Verify query is returning correct transaction
- [ ] Add logging if needed
- [ ] Run testing scenarios

### Step 5: Report Findings
Ask AI agent to report:
1. What does the Logcat show?
2. What are the gradeId values in the database?
3. Is the grade being saved during initialization?
4. Is the query returning null?
5. What is the grade format mismatch (if any)?

## Alternative: Use Full Investigation Guide
If you need more details, use: `GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`

## Key Things AI Agent Should Check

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

## Files to Share with AI Agent
- `COPY_PASTE_AI_PROMPT.txt` - Main investigation prompt
- `sf-spec/opt/SF-56_transaction_grade_matching.md` - Spec reference
- Source code files (AI agent will ask for these)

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

## If AI Agent Gets Stuck
Ask it to:
1. Check if grade is being selected in UI
2. Verify `setSelectedGrade()` is being called
3. Check if `getSelectedGrade()` returns non-null value
4. Verify transaction initialization is called with grade parameter
5. Check database directly for gradeId values

## Success Criteria
- ✅ Transaction lookup returns correct transaction (not null)
- ✅ Grade format is consistent throughout flow (always 2-digit)
- ✅ Pump authorization completes without hanging
- ✅ "Authorising Pump" screen closes and proceeds to next step
- ✅ No null pointer exceptions or query failures in logs

## Time Estimate
- Investigation: 15-30 minutes
- Logging addition: 10-15 minutes
- Testing: 10-20 minutes
- Total: 35-65 minutes

## Next Steps After Investigation
1. AI agent identifies the root cause
2. Fix the issue (likely grade formatting or initialization)
3. Add logging to prevent future issues
4. Run tests to verify fix
5. Update SF-56 ticket with findings

