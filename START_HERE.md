# 🚀 START HERE - Investigation Prompts Ready

## 🔴 Issue
**Kiosk stuck on "Authorising Pump" screen after payment pre-authorisation**

Related to SF-56 (Grade-Based Transaction Matching Fix)

## ⚡ Quick Start (3 Steps)

### Step 1: Open This File
📄 `opt/sf-opt-kiosk/COPY_PASTE_AI_PROMPT.txt`

### Step 2: Copy & Paste
- Select all text
- Copy to clipboard
- Open your AI agent (Android Studio AI, Claude, ChatGPT, etc.)
- Paste the entire prompt

### Step 3: Let AI Investigate
Tell AI agent: "I'm running the OPT Kiosk app and it's stuck on 'Authorising Pump' screen after payment pre-authorisation. Please investigate using the prompt above."

**Done!** AI agent will now investigate the issue.

---

## 📁 All Investigation Files (8 Documents)

### ⭐ Essential Files
1. **COPY_PASTE_AI_PROMPT.txt** - Main prompt (copy & paste this)
2. **QUICK_START_INVESTIGATION.md** - 5-step guide
3. **INVESTIGATION_CHECKLIST.md** - Detailed checklist

### 📚 Reference Files
4. **README_INVESTIGATION_PROMPTS.md** - Overview of all files
5. **GRADE_TRANSACTION_MATCHING_INVESTIGATION_PROMPT.md** - Complete guide (237 lines)
6. **AI_AGENT_INVESTIGATION_READY.md** - Understanding the issue
7. **INVESTIGATION_PROMPT_SUMMARY.md** - Choosing between options
8. **INVESTIGATION_COMPLETE.md** - Summary

---

## 🎯 What AI Agent Will Do

### Check
- ✅ Logcat for keywords
- ✅ Database for gradeId values
- ✅ Grade format (must be 2-digit: "05", "95", "91")
- ✅ If grade is being saved
- ✅ If query is returning correct transaction

### Investigate
- ✅ Grade Format Consistency (CRITICAL)
- ✅ Transaction Lookup Failure
- ✅ Grade Initialization Flow
- ✅ Pump Authorization Event Handling
- ✅ Database State Verification
- ✅ Error Logging & Debugging
- ✅ Testing Scenarios

### Report
- What does the Logcat show?
- What are the gradeId values in the database?
- Is the grade being saved during initialization?
- Is the query returning null?
- What is the grade format mismatch (if any)?

---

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

---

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

---

## ✅ Success Criteria
- ✅ Transaction lookup returns correct transaction (not null)
- ✅ Grade format is consistent throughout flow (always 2-digit)
- ✅ Pump authorization completes without hanging
- ✅ "Authorising Pump" screen closes and proceeds to next step
- ✅ No null pointer exceptions or query failures in logs

---

## 📚 Reference
- **Spec**: `sf-spec/opt/SF-56_transaction_grade_matching.md`
- **Jira**: SF-56
- **Main Prompt**: `COPY_PASTE_AI_PROMPT.txt`
- **Quick Start**: `QUICK_START_INVESTIGATION.md`
- **Checklist**: `INVESTIGATION_CHECKLIST.md`

---

## 🎓 Key Concepts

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

---

## 🚨 Common Issues
- gradeId is NULL in database
- gradeId format mismatch ("5" instead of "05")
- Query returns null but transaction exists
- "Authorising Pump" screen hangs indefinitely

---

## 📝 Next Steps

### Immediate
1. Open `COPY_PASTE_AI_PROMPT.txt`
2. Copy entire content
3. Paste into AI agent
4. Let AI investigate

### After Investigation
1. AI agent reports findings
2. Fix the issue
3. Add logging to prevent future issues
4. Run tests to verify fix
5. Update SF-56 ticket with findings

---

## ⏱️ Time Estimate
- Investigation: 15-30 minutes
- Logging addition: 10-15 minutes
- Testing: 10-20 minutes
- **Total: 35-65 minutes**

---

**All investigation prompts are ready!**

👉 **Next Action**: Open `COPY_PASTE_AI_PROMPT.txt` and copy it to your AI agent

