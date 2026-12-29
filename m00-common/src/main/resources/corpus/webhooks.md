---
id: webhooks
title: "Webhooks"
product: api
version: 4
audience: public
updated: 2026-11-11
---
# Webhooks

A webhook calls your server when something happens, for example backup.failed, backup.completed or device.added.

Every call carries the header Harborline-Signature with an HMAC-SHA256 of the body. Check it before you trust the content. Your server has ten seconds to answer. Failed calls are repeated for 24 hours with growing pauses.
