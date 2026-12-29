---
id: encryption
title: "How your data is encrypted"
product: security
version: 4
audience: public
updated: 2026-10-10
---
# How your data is encrypted

Files are encrypted on your device before they leave it. The agent uses AES-256 with a key that is different for each vault. Transfers use TLS 1.3 in addition.

## Who holds the key
With standard encryption, Harborline stores the vault key in a hardware security module and can help you when you forget your password.

## Private key mode
In private key mode only you hold the key. Harborline cannot read your data and cannot reset the key. If you lose the recovery key, the data is lost. Private key mode must be chosen when the vault is created and cannot be switched on later.
