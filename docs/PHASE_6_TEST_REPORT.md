# RITAM — Phase 6 Test Report

| Test Suite | Command | Result | Scope |
|---|---|---|---|
| **Spring Boot Phase 6 & E2E Suite** | `cd backend-java && mvn -B test` | **23 passed, 0 failures, 0 errors, 0 skipped (30.137s)** | Weighted risk formula & category thresholds (`LOW`/`MODERATE`/`HIGH`/`CRITICAL`), Scenarios A–F (vegetation decline linked to obligation, plantation 60% fulfilment & 75% survival, insufficient evidence, overdue alert, alert deduplication, authority-only approval, tenant isolation, Qwen fallback) |
| **Frontend Build** | `cd frontend && npm run build` | **PASSED (733ms, 2174 modules)** | `RiskIntelligenceView.jsx` & `client.js` |
