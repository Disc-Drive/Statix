---
name: Native controller test focus
description: Why direct Robolectric key dispatch can differ from real controller input.
---

Verify that a tile actually has focus before diagnosing a failed controller-navigation assertion.

**Why:** Directly dispatching a key event to a Robolectric view does not reproduce the input pipeline's touch-mode changes. A programmatic focus request can fail in touch mode, making a correct-looking event test remain on the old item. Recycled views also exist only after layout, unlike the former eager grid.

**How to apply:** Establish and assert focus, perform layout and deliver main-thread work before inspecting recycled cards, and locate games by their identities rather than assuming every game is a child view. Distinguish adapter inventory from attached-view count; offscreen games must remain reachable without being instantiated.

Validate the focused view against the real view tree, not Robolectric's Activity focus getter.

**Why:** Robolectric's Activity shadow overrides `getCurrentFocus()` with a separate manually maintained field. It can return null even when a real tile has focus and the content root's focus chain is correct.

**How to apply:** Assert the tile's `hasFocus()` and the content root's `findFocus()`. Do not seed the shadow's fake current-focus field just to make a controller test pass.
