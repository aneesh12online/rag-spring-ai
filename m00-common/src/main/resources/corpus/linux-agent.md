---
id: linux-agent
title: "The agent on Linux"
product: agent
version: 4
audience: public
updated: 2026-10-15
---
# The agent on Linux

The Linux agent runs as a systemd service and is controlled from the command line. Packages exist for Debian, Ubuntu, Red Hat Enterprise Linux and SUSE.

## Commands
| Command | What it does |
|---|---|
| harborline login | connects the machine to an account |
| harborline backup now | starts a backup |
| harborline status | shows the last run and the next one |
| harborline restore --at 2026-10-01 /etc | restores a folder as it was on that day |
| harborline trust add ca.pem | adds a certificate |

## Logs
Read the log with journalctl -u harborline. Add --debug to the file /etc/harborline/agent.conf for more detail.
