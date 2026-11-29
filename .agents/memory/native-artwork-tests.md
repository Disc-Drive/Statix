---
name: Native artwork test lifetimes
description: Why full-resolution artwork can expose misleading failures between Robolectric render tests.
---

Finish background artwork work and deliver its main-thread callbacks before each Robolectric test tears down.

**Why:** Raising cover resolution made the first group of decoded images exceed the memory cache. Native tests then showed placeholders even though the same original images decoded correctly in isolation: pending deliveries from earlier tests could be discarded when Robolectric reset its main queue. A smaller image cache had previously masked this lifecycle issue. Offline fixture selection and completing worker deliveries before teardown restored the complete native rendering suite without reducing image quality.

**How to apply:** When a native artwork regression appears only across tests or after changing resolution/cache limits, inspect test isolation and queued image deliveries before blaming the approved URLs or weakening artwork validation. Native APK screens must be verified with Android rendering, not the separate website preview.
