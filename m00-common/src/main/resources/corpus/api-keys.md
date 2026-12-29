---
id: api-keys
title: "API keys and limits"
product: api
version: 4
audience: public
updated: 2026-11-11
---
# API keys and limits

The REST API lets you list devices, start backups and read reports. Create a key under Account, API keys. A key is shown once and belongs to the user who created it.

## Limits
Each key may send 600 requests per minute. Above the limit the API answers with status 429 and a Retry-After header. The Enterprise plan allows 3000 requests per minute.

## Expiry
Keys expire after 12 months. The owner receives an email 30 days and 7 days before.
