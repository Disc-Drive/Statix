---
name: Native catalog integration constraints
description: Public directory access and artwork trust boundaries when adding native catalog sources.
---

Keep externally supplied catalog IDs separate from artwork approval.

**Why:** Different directories reuse short IDs, and the same title can refer to a different console or remake. Reusing an approved image merely because another source supplied that ID can restore the wrong cover.

**How to apply:** Reuse reviewed artwork through a matched game/platform identity. Unmatched external entries need independently reviewed artwork; keep the missing-art visibility preference authoritative.

Use a descriptive Statix Android catalog client User-Agent for public directory requests.

**Why:** The public DroidPorts/Recompedia pages returned HTTP 403 to the default Python client, while ordinary requests identifying the app returned HTTP 200. These are public pages and do not require credentials.

**How to apply:** Keep request identification consistent when comparing shell research with the native client. Surface actual source errors and keep cached data rather than assuming an endpoint is unavailable.

Do not treat CDN outages, rate limits or blocked requests as permanently broken artwork.

**Why:** The hide-missing-art preference can otherwise remove most of a healthy catalog after temporary image failures. Successful catalog imports alone do not verify visible inventory.

**How to apply:** Only confirmed missing responses or invalid image data establish broken covers. Test approved-cover visibility across repeated catalog merges and migrate legacy failure flags when their meaning changes. Keep total catalog counts distinct from filtered/visible counts.
