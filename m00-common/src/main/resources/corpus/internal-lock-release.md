---
id: internal-lock-release
title: "Forced release of a vault lock"
product: internal
version: 4
audience: internal
updated: 2026-11-02
---
# Forced release of a vault lock

For support staff only. When a customer reports HL-4012 and Release lock in the web console does not help, use the admin tool: vaultctl unlock --force with the vault number.

Check first that no backup is running, with vaultctl sessions. A forced release during a running backup damages the index and needs a rebuild that takes about one hour per terabyte.
