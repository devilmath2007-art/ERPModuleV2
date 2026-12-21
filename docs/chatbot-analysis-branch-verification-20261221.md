# Chatbot analytical intent branch verification (2026-12-21)

## Scope of implemented wiring (feature branch only)

- Exact Korean questions for direct-department headcount **MAX/MIN**, using the current screen date or explicit ISO date.
- Exact Korean questions for department average annual contract base salary **MAX/MIN**, using the current screen date or explicit ISO date.
- Python interpretation -> Java permission-checked EMP3 workspace -> React conversation and result panel.
- Existing department count and salary comparison remain separate; no database writes, no model retraining.
- Salary basis: ANNUAL_BASE / ANNUAL / KRW / KNOWN; descendant teams attributed once to their department.
- Headcount basis: direct primary assignment only, not descendant totals.
- Unsupported top-N, difference, thresholds, performance and contribution questions remain blocked. Pure Java salary/top-N helpers are not wired for these questions.

## Verification status

**NOT EXECUTED:** Python full unit tests; Java Gradle unit tests; React unit tests/build; live Oracle checks; actual browser, permissions and audit regression; WAR packaging and stop/start. Do not claim these PASS or merge to main.

## Required local checks (read-only against data)

1. Python: run `tests/test_erp_interpret.py` and existing dialogue/NLU regression suite. Check date and unsupported guards.
2. Java: run `Emp3ChatbotAggregateTest`, `Emp3SalaryComparisonTest`, `EmpCountChatbotTest` and security regression tests.
3. Front: run existing conversation tests and production build; confirm React renders both result types without stale results.
4. Live authorized synthetic dataset: compare direct department counts and salary averages with existing EMP3 screens at 2025-12-31.
5. Security: operator grant present, revoked, historical date denied, unauthorized department and salary scope, session reset, audit failures; verify no unauthorized rank result.
6. Verify no modifications to Oracle, main branches or V1. Merge only after recorded PASS and user approval.

## Open issues / limitations

- Results select one department deterministically by ID when tied; UI does not yet disclose tied departments. Treat this as a functional limitation before production use.
- Exact phrasing only; natural-language paraphrases are not supported.
- Feature branch code has not been executed against the real runtime.
- No PR, main merge, local deployment, or production release performed.
