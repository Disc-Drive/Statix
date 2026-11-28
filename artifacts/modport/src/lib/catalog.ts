export type ModType = "theme" | "mod";

export interface Device {
  id: string;
  name: string;
  form: string;
  screen: string;
  aspect: "4:3" | "16:9" | "1:1" | "dual";
  note: string;
}

export interface CatalogItem {
  id: string;
  name: string;
  type: ModType;
  category: string;
  author: string;
  version: string;
  updated: string;
  size: string;
  hue: number;
  pattern: "grid" | "stripes" | "rings" | "pixels";
  tagline: string;
  description: string;
  requirements: string[];
  compat: Record<string, "works" | "partial" | "untested">;
  steps: string[];
  tags: string[];
}

export const DEVICES: Device[] = [
  { id: "rp-nova", name: "Retroid Pocket Nova", form: "Horizontal, dual stick", screen: "Wide display (as described by you)", aspect: "16:9", note: "Named per your request. Specs here are illustrative placeholders, not verified hardware data." },
  { id: "wide-slab", name: "Generic 16:9 Slab", form: "Horizontal, dual stick", screen: "5.5 in widescreen", aspect: "16:9", note: "Stand-in profile for most modern widescreen Android handhelds." },
  { id: "square-four", name: "Generic 4:3 Compact", form: "Vertical or horizontal", screen: "3.5 to 4 in, 4:3", aspect: "4:3", note: "Ideal for classic-era layouts and pixel-perfect integer scaling." },
  { id: "clam-duo", name: "Generic Dual-Screen Clamshell", form: "Folding, two displays", screen: "Top + bottom panels", aspect: "dual", note: "Layouts must account for a second screen and a hinge gap." },
  { id: "cube-one", name: "Generic 1:1 Square", form: "Vertical, D-pad first", screen: "3.9 in square", aspect: "1:1", note: "Square panels reward centered grids and letterboxed art." },
];

const W = (a: Partial<Record<string, CatalogItem["compat"][string]>>): CatalogItem["compat"] =>
  Object.fromEntries(DEVICES.map((d) => [d.id, a[d.id] ?? "untested"]));

const themeSteps = [
  "Confirm your launcher supports custom theme packages (check its own documentation).",
  "Obtain the package from the original creator's official page. Modport does not host or distribute files.",
  "Copy the theme folder to the location your launcher documents, usually a themes directory on internal storage.",
  "Open launcher settings, pick the theme, and restart the launcher if artwork does not refresh.",
];
const modSteps = [
  "Use only game files you legally own. Modport never supplies game data.",
  "Get the patch from its original author. This listing is a fictional demo entry.",
  "Back up your original file, then apply the patch with a standard patching tool.",
  "Point your emulator or frontend at the patched copy and test before deleting the backup.",
];

export const CATALOG: CatalogItem[] = [
  { id: "tangerine-shelf", name: "Tangerine Shelf", type: "theme", category: "Launcher theme", author: "Studio Kumquat", version: "2.4.1", updated: "2025-03-11", size: "38 MB", hue: 18, pattern: "stripes", tagline: "A warm cartridge shelf that slides sideways.", description: "Every system becomes a spine on a wooden shelf. Pull one out and the box art tilts toward you with a soft parallax. Built around a horizontal carousel so it suits wide panels best.", requirements: ["Frontend launcher with XML theme support", "Box art scraped locally", "Approx. 38 MB free storage"], compat: W({ "rp-nova": "works", "wide-slab": "works", "square-four": "partial", "cube-one": "partial" }), steps: themeSteps, tags: ["carousel", "box art", "warm"] },
  { id: "night-transit", name: "Night Transit", type: "theme", category: "Launcher theme", author: "Platform 9 Pixels", version: "1.7.0", updated: "2025-02-02", size: "21 MB", hue: 232, pattern: "grid", tagline: "Your library as a departure board.", description: "Systems listed as platforms, games as departures. Flip-board animations announce recently played titles, and a clock sits where the next train would be.", requirements: ["Frontend launcher with grid view support", "Recently-played metadata enabled"], compat: W({ "rp-nova": "works", "wide-slab": "works", "clam-duo": "partial" }), steps: themeSteps, tags: ["typographic", "dark", "clock"] },
  { id: "pocket-herbarium", name: "Pocket Herbarium", type: "theme", category: "Launcher theme", author: "Fennel & Fret", version: "0.9.3", updated: "2025-04-20", size: "54 MB", hue: 90, pattern: "rings", tagline: "Pressed-flower plates for every console.", description: "Each system gets a hand-labeled botanical plate. Quiet, papery and slow, with captions set in a field-journal style.", requirements: ["Frontend launcher with image backgrounds", "Approx. 54 MB free storage"], compat: W({ "square-four": "works", "cube-one": "works", "rp-nova": "partial" }), steps: themeSteps, tags: ["illustrated", "light", "calm"] },
  { id: "dual-deck", name: "Dual Deck", type: "theme", category: "Layout", author: "Hinge Collective", version: "3.0.0", updated: "2025-01-15", size: "12 MB", hue: 190, pattern: "grid", tagline: "A layout that finally uses the second screen.", description: "Game list on the bottom panel, artwork and notes on top. Falls back to a split single-screen view on slab devices.", requirements: ["Launcher with multi-display layout support", "Secondary display enabled in system settings"], compat: W({ "clam-duo": "works", "rp-nova": "partial", "wide-slab": "partial" }), steps: themeSteps, tags: ["dual screen", "layout"] },
  { id: "square-one", name: "Square One", type: "theme", category: "Layout", author: "Cubeworks", version: "1.2.2", updated: "2024-12-08", size: "9 MB", hue: 330, pattern: "pixels", tagline: "Centered tiles built for square panels.", description: "A 3x3 tile layout that respects 1:1 screens. Bold system glyphs, no scrolling marquees, and a focus ring you can see from across the room.", requirements: ["Launcher with custom grid sizes"], compat: W({ "cube-one": "works", "square-four": "works" }), steps: themeSteps, tags: ["grid", "minimal"] },
  { id: "icon-forge", name: "Icon Forge Mono", type: "theme", category: "Icon pack", author: "Ledger Type", version: "5.1.0", updated: "2025-03-29", size: "6 MB", hue: 45, pattern: "pixels", tagline: "412 one-color system and app icons.", description: "A cohesive monoline icon set covering emulator apps, settings, and common Android utilities, tinted from your wallpaper.", requirements: ["Android home launcher with icon pack support"], compat: W({ "rp-nova": "works", "wide-slab": "works", "square-four": "works", "cube-one": "works", "clam-duo": "works" }), steps: ["Install a home launcher that supports icon packs.", "Obtain the pack from the creator's official listing.", "Apply it in your home launcher's appearance settings."], tags: ["icons", "monoline"] },
  { id: "crt-velvet", name: "CRT Velvet", type: "mod", category: "Shader preset", author: "Phosphor Club", version: "4.0.2", updated: "2025-02-24", size: "1 MB", hue: 300, pattern: "stripes", tagline: "Soft scanlines tuned for small bright screens.", description: "A shader preset bundle that keeps scanlines subtle on high-density handheld panels, with a lighter variant for battery-friendly play.", requirements: ["Emulator frontend with shader preset support", "GPU capable of multi-pass shaders"], compat: W({ "rp-nova": "works", "wide-slab": "works", "square-four": "partial" }), steps: ["Locate your frontend's shader presets folder.", "Copy the preset files from the original author's release.", "Load the preset per core and save an override."], tags: ["shader", "visual"] },
  { id: "ember-quest-hd", name: "Ember Quest: Widescreen Patch", type: "mod", category: "Widescreen patch", author: "Margin Notes", version: "1.3.0", updated: "2025-04-02", size: "84 KB", hue: 8, pattern: "rings", tagline: "Fills the side bars of a fictional RPG classic.", description: "For the fictional homebrew RPG Ember Quest. Extends the camera to 16:9 and repositions the HUD. A demo listing showing how widescreen patches are presented.", requirements: ["Your own legally obtained copy of the game", "Standard IPS/BPS patching tool"], compat: W({ "rp-nova": "works", "wide-slab": "works", "square-four": "untested" }), steps: modSteps, tags: ["widescreen", "rpg"] },
  { id: "lantern-translation", name: "Lantern Isles Translation", type: "mod", category: "Translation", author: "Tidewords", version: "1.0.0", updated: "2024-11-19", size: "212 KB", hue: 205, pattern: "rings", tagline: "Full script translation of a fictional island mystery.", description: "Demo entry for the fictional adventure Lantern Isles. Shows how translation patches list version, required base file revision, and font changes.", requirements: ["Base file revision 1.1", "Patching tool supporting BPS"], compat: W({ "rp-nova": "works", "wide-slab": "works", "square-four": "works", "cube-one": "works", "clam-duo": "works" }), steps: modSteps, tags: ["translation", "adventure"] },
  { id: "quickstep-qol", name: "Quickstep QoL Pack", type: "mod", category: "Quality of life", author: "Fewer Menus", version: "2.2.5", updated: "2025-03-05", size: "140 KB", hue: 150, pattern: "grid", tagline: "Faster text, skippable intros, run toggle.", description: "Quality-of-life changes for the fictional racer Quickstep Rally: instant text, skippable logos and a remapped boost. Illustrative demo content.", requirements: ["Your own copy of the base game", "Patching tool"], compat: W({ "rp-nova": "works", "wide-slab": "partial", "square-four": "works" }), steps: modSteps, tags: ["qol", "speed"] },
  { id: "chip-remix", name: "Chiptune Remix Soundfont", type: "mod", category: "Audio", author: "Square Wave Society", version: "0.6.0", updated: "2025-01-28", size: "3 MB", hue: 270, pattern: "stripes", tagline: "Rebalanced audio channels for small speakers.", description: "Boosts mid frequencies so music stays readable through handheld speakers. A fictional demo audio mod.", requirements: ["Emulator core with external soundfont support"], compat: W({ "rp-nova": "partial", "wide-slab": "partial", "clam-duo": "works" }), steps: modSteps, tags: ["audio"] },
  { id: "control-hints", name: "Glyph Swap Control Hints", type: "mod", category: "Controls", author: "Button Mash Lab", version: "1.1.4", updated: "2025-04-11", size: "560 KB", hue: 60, pattern: "pixels", tagline: "On-screen prompts that match your face buttons.", description: "Replaces in-game prompt glyphs in the fictional platformer Hollow Bell with generic handheld-style labels.", requirements: ["Your own copy of the base game", "Texture replacement enabled in emulator"], compat: W({ "rp-nova": "works", "wide-slab": "works", "square-four": "works", "cube-one": "partial" }), steps: modSteps, tags: ["controls", "textures"] },
];

export const CATEGORIES = Array.from(new Set(CATALOG.map((c) => c.category)));
