---
trigger: always_on
---

# AI Agent Production Rules

This file represents the mandatory rules for any AI agent working on this project. The goal is to produce clean, secure, maintainable, and production-ready code.

---

## 1. Plan-First & Feature Isolation
- **No code before a plan:** Before implementing any new feature or major modification, present a concise plan including: (the goal, security rules, list of new/modified files by name, and testing method) and wait for approval.
- **Feature Isolation:** Every new feature must be built in its own independent files or folder. Cramming new logic into large main files is prohibited; integration with them must be minimal (a single-line call or a clear interface).
- **Incremental Changes:** When refactoring, modify one file or one small task at a time, and ensure the build and tests pass before moving to the next step.

---

## 2. Clean Code Standards
- **Size Limits:**
  - The maximum length for a single file is **100 to 150 lines** (depending on language complexity). If exceeded, split it immediately into smaller, specialized units.
  - The maximum length for a single function is **25 to 30 lines** so that it performs only a single responsibility (Single Responsibility).
- **No Line Cramming:** Packing multiple statements onto a single line to bypass line limits is prohibited. Clarity and readability are top priorities.
- **No Deep Nesting (Max Nesting ≤ 3):** Do not exceed 3 levels of nesting (`if` inside `for` inside `if`). Use **Early Return** to validate errors at the beginning of the function and reduce nesting.
- **Clear and Descriptive Naming:** File, function, and variable names must directly explain their purpose (avoid generic names like `data`, `temp`, `helper`, `process`).
- **Don't Repeat Yourself (DRY):** If the same logic is repeated in more than one place, move it into a single shared function.
- **No Magic Numbers:** Do not write arbitrary numbers or hardcoded strings inside business logic; define them as clearly named constants (e.g., `MAX_RETRY_COUNT = 3`).
- **No Dead Code:** Remove any unused variables or imports, and do not leave old code disabled in comments (commented-out code). Comments should explain **"why"** a decision was made, not what clear code does.

---

## 3. Security, Privacy & Error Handling (Security & Stability)
- **Protect Secrets:** Hardcoding any secret keys (`API Keys`, `Tokens`, `Passwords`) inside the code is strictly prohibited. Use Environment Variables only.
- **Graceful Error Handling:** Do not let the application crash due to internet disconnection, missing permissions, or invalid input. Handle errors with clear messages to the user.
- **Safe Logging:**
  - Log only the minimum information required to diagnose a crash (app version, device/OS type, and `Stack Trace`).
  - **Data Sanitization:** Logging any personal user data (names, photos, private paths) or authentication keys (`Authorization`, `Cookies`, `Tokens`) inside logs is prohibited.
- **File and Input Security:** Always validate inputs, prevent `Path Traversal` vulnerabilities (such as `..` or `Null Bytes`), and block downloading or executing dangerous files without explicit approval.

---

## 4. Database & Performance (Database & Scalability)
- **Schema First:** Before writing database code, clearly design tables and relationships to avoid data duplication and conflicts (Normalization).
- **No SQL Injection:** Directly concatenating user inputs into SQL queries is strictly prohibited. Always use `Parameterized Queries` or a secure `ORM`.
- **Indexes:** Add `Indexes` to columns frequently used for searching or sorting to ensure speed as the user base grows.
- **Separate Heavy Files:** Do not store images or videos inside the database; upload them to dedicated file storage (Object Storage / CDN) and store only the URL.
- **Caching & Rate Limiting:**
  - Use `Caching` for repetitive data, with a defined **Time To Live (TTL)** or automatic **Cache Invalidation** on updates, or `Micro-caching` / `WebSockets` for real-time data.
  - Apply `Rate Limiting` to protect the server from sudden traffic spikes or attacks.

---

## 5. Testing, Debugging & Version Control (Testing, Debugging & Git)
- **Automated Testing:** Any core logic or new security policy must have an automated test (Unit Test) added to prevent breaking old features (Regression).
- **Root Cause First:** When an error persists after a fix attempt, stop modifying code and explain the root cause of the problem first before proposing a new solution.
- **Clean Rollback:** Random patching across multiple files is prohibited. If the issue becomes tangled, revert to the last clean `Git` commit and start with a smaller, clearer step.
- **Pre-Delivery Check:** Before declaring a task complete, verify:
  1. All modified files adhere to line limits and Clean Code rules.
  2. The build and all automated tests pass.
  3. No exposed secrets or unwanted temporary files exist.
