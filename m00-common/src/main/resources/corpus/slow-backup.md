---
id: slow-backup
title: "Why is my backup slow?"
product: agent
version: 4
audience: public
updated: 2026-08-30
---
# Why is my backup slow?

Speed depends on your line, your disk and the number of small files.

## Check the limit
The agent uses at most 80 percent of the upload bandwidth. You can change this under Settings, Network, Bandwidth. A schedule can allow full speed at night.

## Check the files
Millions of small files take longer than a few large ones, because each file has to be opened. Exclude caches, temporary folders and node_modules.

## Check the antivirus
Some antivirus programs scan every file that the agent reads. Add the agent folder to the exceptions.
