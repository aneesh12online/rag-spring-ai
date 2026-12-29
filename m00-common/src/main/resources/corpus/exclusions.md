---
id: exclusions
title: "Excluding files and folders"
product: agent
version: 4
audience: public
updated: 2026-08-30
---
# Excluding files and folders

Exclusion rules keep files out of the backup. Add them under Policies, Exclusions or, for one device, in the agent.

Rules follow the syntax of .gitignore. The rule *.iso skips disk images everywhere, and /home/*/Downloads/ skips the download folder of all users. A rule that starts with an exclamation mark brings something back.

Files that were backed up before a rule existed stay in the vault until the retention period ends.
