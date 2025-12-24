# ✅ Investigation Prompts Ready for Android Studio AI Agent

## 📋 Issue
**Kiosk stuck on "Authorising Pump" screen after payment pre-authorisation**

Related to SF-56 (Grade-Based Transaction Matching Fix)

## 📁 Files Created (5 Investigation Prompts)

### 1. ⭐ README_INVESTIGATION_PROMPTS.md
**Main entry point** - Overview of all investigation files
- Which prompt to use for different scenarios
- Key concepts for AI agent
- Success criteria
- Common issues

### 2. ⭐ QUICK_START_INVESTIGATION.md
**Fastest way to start** - 5 simple steps
- Copy-paste ready
- Expected findings
- Time estimate: 35-65 minutes

### 3. ⭐ COPY_PASTE_AI_PROMPT.txt
**Ready to paste into AI agent** - Main investigation prompt
- Copy entire content
- Paste into Claude, ChatGPT, Android Studio AI, etc.
- Condensed version with all critical info

### 4. GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md
**Complete investigation guide** - 237 lines
- 7 investigation tasks
- Quick debugging checklist
- Common issues & solutions
- Key files to check

### 5. AI_AGENT_INVESTIGATION_READY.md
**Understanding the issue** - Overview document
- What changed in SF-56
- How to use the prompts
- Key points for AI agent

### 6. INVESTIGATION_PROMPT_SUMMARY.md
**Choosing between options** - Summary of all files
- File descriptions
- How to use each one
- Investigation checklist

## 🚀 How to Use (3 Options)

### Option 1: Fastest (Recommended)
1. Open `QUICK_START_INVESTIGATION.md`
2. Follow 5 steps
3. Copy `COPY_PASTE_AI_PROMPT.txt`
4. Paste into AI agent
5. Done!

### Option 2: Most Complete
1. Open `GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md`
2. Share with AI agent
3. Let AI follow all tasks

### Option 3: Understanding First
1. Read `README_INVESTIGATION_PROMPTS.md`
2. Understand the issue
3. Choose a prompt
4. Share with AI agent

## 🎯 What AI Agent Will Do

### Check
- [ ] Logcat for keywords: "ForecourtLogic", "TransactionLogic", "OPTService"
- [ ] Database for gradeId values
- [ ] Grade format (must be 2-digit: "05", "95", "91")
- [ ] If grade is being saved during initialization
- [ ] If query is returning correct transaction

### Investigate
- [ ] Grade Format Consistency (CRITICAL)
- [ ] Transaction Lookup Failure
- [ ] Grade Initialization Flow
- [ ] Pump Authorization Event Handling
- [ ] Database State Verification
- [ ] Error Logging & Debugging
- [ ] Testing Scenarios

### Report
- What does the Logcat show?
- What are the gradeId values in the database?
- Is the grade being saved during initialization?
- Is the query returning null?
- What is the grade format mismatch (if any)?

## 🔍 Critical Focus Areas

### Grade Format (MUST BE 2-DIGIT)
- ✅ Correct: "05", "95", "91"
- ❌ Wrong: "5", "95 ", " 95", null

### Grade Initialization
- Grade must be passed to `initialiseTransaction()` with gradeId parameter
- Grade must be saved to FuelTransaction.gradeId
- If gradeId is null in database → grade was not saved

### Transaction Lookup
- If `getCurrentTransactionByGrade()` returns null → transaction not found
- This causes the hang
- Check if grade in database matches grade in query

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

## ✅ Success Criteria
- ✅ Transaction lookup returns correct transaction (not null)
- ✅ Grade format is consistent throughout flow (always 2-digit)
- ✅ Pump authorization completes without hanging
- ✅ "Authorising Pump" screen closes and proceeds to next step
- ✅ No null pointer exceptions or query failures in logs

## 📚 Reference
- Spec: `sf-spec/opt/SF-56_transaction_grade_matching.md`
- Jira: SF-56

## 🎓 Key Files Modified in SF-56
- `ITransaction.java` - Added `getCurrentTransactionByGrade()` query
- `ITransactionRepository.java` - Added interface method
- `TransactionDataSource.java` - Added wrapper implementation
- `TransactionLogic.java` - Added overloaded `initialiseTransaction()` with grade
- `OPTService.java` - Updated to pass grade during initialization
- `ForecourtLogic.java` - Updated to use grade-filtered queries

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

---

**All investigation prompts are ready to use!**
Start with: `QUICK_START_INVESTIGATION.md` or `README_INVESTIGATION_PROMPTS.md`

