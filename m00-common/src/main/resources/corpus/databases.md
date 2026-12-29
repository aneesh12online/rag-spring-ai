---
id: databases
title: "Backing up databases"
product: agent
version: 4
audience: public
updated: 2026-09-25
---
# Backing up databases

Copying the files of a running database gives a damaged backup. Use the database hooks instead.

## PostgreSQL and MySQL
Add a hook that runs pg_dump or mysqldump before the backup, and point the agent to the folder with the dump. A sample script is part of the Linux agent in /usr/share/harborline/hooks.

## Microsoft SQL Server
The Windows agent uses the Volume Shadow Copy Service, so SQL Server databases are consistent without a hook.

## Point-in-time recovery
Harborline does not replay transaction logs. The smallest possible data loss is the interval between two backups.
