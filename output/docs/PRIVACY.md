# PROJECT TITAN — Privacy & Security Summary

- **No tracking, no accounts, no hardcoded API keys.**
- **Local-first storage**: Conversations, memory, tasks, routines, research history, and audit ledger stay on your device.
- **Hardware-backed encryption**: API keys and PC pairing tokens are encrypted with Android Keystore (`AES/GCM/NoPadding`).
- **Backup exclusions**: `backup_rules.xml` and `data_extraction_rules.xml` exclude encrypted secrets, local DB, and taught routines from cloud backups.
- **TITAN GUARD**: Every tool action goes through a 3-level gate (`LEVEL_1_LOW`, `LEVEL_2_CONFIRM`, `LEVEL_3_HIGH_IMPACT`). External content (web pages, notifications, documents) is treated as untrusted data and can never authorize side effects.
- **Tamper-evident ledger**: Audit history uses SHA-256 hash chaining verifiable from the Activity Audit Ledger screen.
- **Allowlisted research**: Zero automatic HTTP redirects; only curated HTTPS hosts are queried.
- **PC Companion**: Private Tailscale (`100.x.x.x`) or HTTPS with bearer token only. Never exposes an unauthenticated server.
