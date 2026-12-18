---
name: database-management
description: Design PostgreSQL persistence and migrations.
---
# database-management
Read AGENTS.md and relevant project docs first.
Defer persistence until required. Propose schema and retention before implementing; use versioned migrations, transactions and indexes based on access patterns. No destructive migrations without approval. Test against PostgreSQL when feasible; respect provider caching rights.
## Completion
Report changes, verification commands/results, unresolved risks and next action. Update docs/PROGRESS.md. Follow founder approval boundaries.
