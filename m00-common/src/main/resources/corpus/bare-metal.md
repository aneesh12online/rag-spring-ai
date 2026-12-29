---
id: bare-metal
title: "Restoring a complete server"
product: restore
version: 4
audience: public
updated: 2026-08-11
---
# Restoring a complete server

A bare-metal restore rebuilds a server, including the operating system, on empty hardware or on a new virtual machine.

## Before you start
You need the Harborline recovery image, a USB stick of at least 4 GB or a virtual CD drive, and the recovery key of the vault. Bare-metal restore works for Windows Server 2019 or newer and for Linux servers with a 5.x kernel or newer.

## Steps
Boot the machine from the recovery image, enter the recovery key and choose the server and the point in time. Assign the disks and start. The target disk must be at least as large as the used space on the original disk.

## After the restore
The server starts with its old name and address. Disconnect the original machine first if it is still running. The first backup after a bare-metal restore is a full one.
