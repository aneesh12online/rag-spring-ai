---
id: error-hl-4021
title: "Error HL-4021: certificate rejected"
product: errors
version: 4
audience: public
updated: 2026-10-28
---
# Error HL-4021: certificate rejected

HL-4021 means that the agent did not accept the certificate of the server. The most common cause is a company proxy that opens encrypted traffic.

## What to do
Ask your network team to exclude *.harborline.example from inspection, or import the certificate of the proxy into the agent with harborline trust add proxy-ca.pem. Also check the clock of the computer, because a wrong date has the same effect.
