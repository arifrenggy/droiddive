# Direct Chat auto-reply (webhook + presence)

Goal: any authenticated external agent connected over MCP can make Direct Chat
replies automatic, with no manual polling and no internal model.

Design:
1. Webhook push: new MCP tools direct_webhook_set(url, secret?) and
   direct_webhook_clear; direct_status reports webhook + presence. On a new
   inbox entry the app POSTs JSON {id,kind,text,conversation_id,created_at}
   to the registered HTTPS endpoint, HMAC-SHA256 signature header when a
   secret is set, short timeout, limited retry with backoff, MCP token never
   sent. Registration persists on-device; Connect AI shows status + remove.
   Security: authenticated clients only (same gate as all Direct tools),
   HTTPS only, private/loopback/link-local hosts rejected (SSRF guard),
   redirects not followed.
2. Long-poll loop: direct_wait description + Connect AI instructions tell the
   agent to keep a direct_wait -> direct_reply loop. Presence indicator in
   chat + Connect AI while a direct_wait is active or a webhook is registered.
3. README documents both paths generically.
4. versionCode 3, versionName 0.0.1, arm64 CI build, no feature removal.

Honest limit: the app cannot wake an offline agent; the agent must either
expose an HTTPS endpoint or keep the direct_wait loop running.
