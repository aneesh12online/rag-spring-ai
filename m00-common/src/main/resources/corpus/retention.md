---
id: retention
title: "How long backups are kept"
product: storage
version: 4
audience: public
updated: 2026-11-05
---
# How long backups are kept

Retention decides how long an old version of a file stays in the vault.

## Default periods
| Plan | Versions kept for | Deleted files kept for |
|---|---|---|
| Personal | 30 days | 30 days |
| Business | 180 days | 90 days |
| Enterprise | up to 7 years | up to 7 years |

## Changing the period
Business and Enterprise administrators can set a shorter or longer period for each policy, up to the limit of the plan. A shorter period takes effect at the next nightly clean-up, and the removed versions cannot be brought back.

## Legal hold
On the Enterprise plan, a legal hold stops the clean-up for selected users until the hold is lifted.
