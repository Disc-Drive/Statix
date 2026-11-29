---
name: GitHub publishing access
description: Attached GitHub connections can withhold sandbox credentials; use verified browser access rather than requesting tokens.
---

An attached GitHub connection does not guarantee that credentials are available to the execution sandbox. An empty connection list is not proof the account is disconnected.

**Why:** GitHub authorization and attachment succeeded during publishing, but the sandbox returned no connection for the verified provider slug. Signing into GitHub through a browser takeover provided working repository access without exposing credentials.

**How to apply:** Resolve the current integration status and provider slug first; do not assume this limitation persists in every session. If credentials remain withheld, report it and use an authorized browser sign-in fallback. Verify the signed-in account and repository write controls before publishing. Do not request tokens in chat or extract browser credentials.

## Browser authority changes

Start a fresh browser worker if continuing an earlier one is rejected for different connector authority.

**Why:** A browser worker created under earlier connector authority could not be continued after the authority changed. The fresh worker did not inherit its signed-in GitHub session.

**How to apply:** Do not retry the rejected worker or assume its login survives. Check the new browser's actual sign-in state and use a sign-in takeover only if necessary, then verify repository write access before making the authorized changes.

Prepare the local changes before requesting a publishing sign-in, then complete the authorized browser writes in the same continuation.

**Why:** The browser notebook also reset between inspection and a later publishing continuation, dropping a previously verified GitHub login during local build work.

**How to apply:** Do independent builds and file preparation first. After handback, verify write access and proceed through the prepared operation without stopping after inspection. A previous successful sign-in is not proof the current browser remains signed in.
