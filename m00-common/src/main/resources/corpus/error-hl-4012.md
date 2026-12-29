---
id: error-hl-4012
title: "Error HL-4012: vault is locked"
product: errors
version: 4
audience: public
updated: 2026-10-28
---
# Error HL-4012: vault is locked

The agent shows HL-4012 when another process holds the lock of the vault. This usually happens while the nightly clean-up runs, or after a computer was switched off in the middle of a backup.

## What to do
Wait 30 minutes and start the backup again. If the error stays, open the device page and choose Release lock. Do this only when no other backup is running, because two writers can damage the index.
