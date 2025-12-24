# Investigation Prompts for Grade-Based Transaction Matching Issue

## 📋 Overview
Complete investigation prompts prepared for Android Studio AI Agent to debug the "Authorising Pump" screen hang issue related to SF-56 (Grade-Based Transaction Matching Fix).

## 🚀 Quick Start
**Start here**: `QUICK_START_INVESTIGATION.md`
- 5 simple steps to get AI agent investigating
- Copy-paste ready prompt
- Expected findings

## 📄 Investigation Files

### 1. QUICK_START_INVESTIGATION.md ⭐ START HERE
- **Purpose**: Quick 5-step guide to start investigation
- **Length**: ~150 lines
- **Best for**: Getting started quickly
- **Contains**: Steps, critical focus areas, success criteria

### 2. COPY_PASTE_AI_PROMPT.txt ⭐ MAIN PROMPT
- **Purpose**: Ready-to-paste prompt for AI agent
- **Length**: ~150 lines
- **Best for**: Pasting directly into AI tools
- **Contains**: Issue, root cause, investigation tasks, common issues

### 3. GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md
- **Purpose**: Complete investigation guide
- **Length**: 237 lines
- **Best for**: Detailed investigation with all context
- **Contains**: 7 investigation tasks, debugging checklist, common issues, additional context

### 4. AI_AGENT_INVESTIGATION_READY.md
- **Purpose**: Overview of what's in the investigation prompt
- **Length**: ~150 lines
- **Best for**: Understanding what to expect
- **Contains**: Summary of tasks, key files, how to use

### 5. INVESTIGATION_PROMPT_SUMMARY.md
- **Purpose**: Summary of all investigation files
- **Length**: ~150 lines
- **Best for**: Choosing which prompt to use
- **Contains**: File descriptions, how to use, checklist

## 🎯 Which Prompt to Use?

### If you want to get started immediately
→ Use: `QUICK_START_INVESTIGATION.md`

### If you want to copy-paste into AI agent
→ Use: `COPY_PASTE_AI_PROMPT.txt`

### If you want complete investigation guide
→ Use: `GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`

### If you want to understand the issue first
→ Use: `AI_AGENT_INVESTIGATION_READY.md`

### If you want to choose between options
→ Use: `INVESTIGATION_PROMPT_SUMMARY.md`

## 🔍 What AI Agent Will Investigate

### Critical Focus Areas
1. **Grade Format Consistency**
   - Must be 2-digit zero-padded: "05", "95", "91"
   - Check in: selectedGrades map, database, query

2. **Grade Initialization**
   - Grade must be passed to `initialiseTransaction()` with gradeId parameter
   - Grade must be saved to FuelTransaction.gradeId
   - If gradeId is null in database → grade was not saved

3. **Transaction Lookup**
   - If `getCurrentTransactionByGrade()` returns null → transaction not found
   - This causes the hang
   - Check if grade in database matches grade in query

### Investigation Tasks
- [ ] Check Logs for keywords
- [ ] Database Inspection
- [ ] Grade Format Verification
- [ ] Transaction Lookup Failure
- [ ] Grade Initialization Flow
- [ ] Pump Authorization Event Handling
- [ ] Database State Verification
- [ ] Error Logging & Debugging
- [ ] Testing Scenarios

## 📚 Reference Documents

### Spec Reference
📄 `sf-spec/opt/SF-56_transaction_grade_matching.md`
- Complete specification of the fix
- Problem description
- Solution details
- Files modified

### Code Files Modified in SF-56
- `ITransaction.java` - Added `getCurrentTransactionByGrade()` query
- `ITransactionRepository.java` - Added interface method
- `TransactionDataSource.java` - Added wrapper implementation
- `TransactionLogic.java` - Added overloaded `initialiseTransaction()` with grade
- `OPTService.java` - Updated to pass grade during initialization
- `ForecourtLogic.java` - Updated to use grade-filtered queries

## 🛠️ How to Use These Prompts

### Option 1: Quick Start (Recommended)
1. Open `QUICK_START_INVESTIGATION.md`
2. Follow 5 steps
3. Copy `COPY_PASTE_AI_PROMPT.txt`
4. Paste into AI agent
5. Let AI investigate

### Option 2: Full Investigation
1. Open `GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`
2. Share with AI agent
3. Let AI follow all investigation tasks

### Option 3: Manual Investigation
1. Read `AI_AGENT_INVESTIGATION_READY.md`
2. Understand the issue
3. Manually check logs and database
4. Add logging as needed

## ✅ Success Criteria
- ✅ Transaction lookup returns correct transaction (not null)
- ✅ Grade format is consistent throughout flow (always 2-digit)
- ✅ Pump authorization completes without hanging
- ✅ "Authorising Pump" screen closes and proceeds to next step
- ✅ No null pointer exceptions or query failures in logs

## 📊 Expected Behavior
1. User selects grade (e.g., "95")
2. Grade formatted to "95" and stored in selectedGrades map
3. Transaction initialized with gradeId="95"
4. FuelTransaction.gradeId saved as "95" in database
5. Pump sends fuel delivery event with gradeId="95"
6. Grade formatted to "95" in query
7. `getCurrentTransactionByGrade()` finds transaction with matching gradeId
8. Pump authorization completes successfully
9. "Authorising Pump" screen closes

## 🎓 Key Concepts for AI Agent

### Grade Formatting
- Input: "5" or "95"
- Output: "05" or "95" (always 2 digits)
- Method: `String.format("%1$2s", gradeId).replace(' ', '0')`

### Transaction Matching
- Old way: Filter by terminalId, status, pumpNumber only
- New way: Filter by terminalId, status, pumpNumber, AND gradeId
- Why: Multiple customers on same pump with different grades

### Why It Hangs
- If query returns null → transaction not found
- Pump authorization logic cannot proceed
- UI remains stuck on "Authorising Pump" screen

## 📞 Questions for AI Agent
1. What does the Logcat show?
2. What are the gradeId values in the database?
3. Is the grade being saved during initialization?
4. Is the query returning null?
5. What is the grade format mismatch (if any)?
6. Is the grade being passed to initialiseTransaction()?
7. Is setSelectedGrade() being called?
8. Is getSelectedGrade() returning non-null value?

## 🚨 Common Issues
- gradeId is NULL in database
- gradeId format mismatch ("5" instead of "05")
- Query returns null but transaction exists
- "Authorising Pump" screen hangs indefinitely

## 📝 Next Steps
1. Choose a prompt from above
2. Share with AI agent
3. Let AI investigate
4. Report findings
5. Fix the issue
6. Update SF-56 ticket

