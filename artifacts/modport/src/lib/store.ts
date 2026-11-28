import { useSyncExternalStore } from "react";

export interface LibEntry { id: string; enabled: boolean; savedAt: string; note?: string }
export interface Prefs { compactCards: boolean; reduceMotion: boolean; showUntested: boolean; defaultSort: string }
export interface State { library: LibEntry[]; activeDevice: string | null; myDevices: string[]; prefs: Prefs }

const KEY = "modport.v1";
const DEFAULT: State = {
  library: [],
  activeDevice: null,
  myDevices: [],
  prefs: { compactCards: false, reduceMotion: false, showUntested: true, defaultSort: "featured" },
};

function load(): State {
  try {
    const raw = localStorage.getItem(KEY);
    if (!raw) return DEFAULT;
    const p = JSON.parse(raw);
    return { ...DEFAULT, ...p, prefs: { ...DEFAULT.prefs, ...(p.prefs ?? {}) } };
  } catch {
    return DEFAULT;
  }
}

let state: State = load();
const subs = new Set<() => void>();

export function setState(fn: (s: State) => State) {
  state = fn(state);
  try { localStorage.setItem(KEY, JSON.stringify(state)); } catch { /* storage full or blocked */ }
  subs.forEach((s) => s());
}

export function useStore<T>(sel: (s: State) => T): T {
  return useSyncExternalStore(
    (cb) => { subs.add(cb); return () => subs.delete(cb); },
    () => sel(state),
  );
}

export const actions = {
  toggleSave(id: string): boolean {
    const has = state.library.some((e) => e.id === id);
    setState((s) => ({
      ...s,
      library: has ? s.library.filter((e) => e.id !== id) : [...s.library, { id, enabled: true, savedAt: new Date().toISOString() }],
    }));
    return !has;
  },
  toggleEnabled(id: string) {
    setState((s) => ({ ...s, library: s.library.map((e) => (e.id === id ? { ...e, enabled: !e.enabled } : e)) }));
  },
  setNote(id: string, note: string) {
    setState((s) => ({ ...s, library: s.library.map((e) => (e.id === id ? { ...e, note } : e)) }));
  },
  setActive(id: string | null) {
    setState((s) => ({ ...s, activeDevice: id, myDevices: id && !s.myDevices.includes(id) ? [...s.myDevices, id] : s.myDevices }));
  },
  toggleMine(id: string) {
    setState((s) => {
      const mine = s.myDevices.includes(id);
      return { ...s, myDevices: mine ? s.myDevices.filter((d) => d !== id) : [...s.myDevices, id], activeDevice: mine && s.activeDevice === id ? null : s.activeDevice };
    });
  },
  setPref<K extends keyof Prefs>(k: K, v: Prefs[K]) {
    setState((s) => ({ ...s, prefs: { ...s.prefs, [k]: v } }));
  },
  importLibrary(entries: LibEntry[], validIds: Set<string>) {
    const clean = entries.filter((e) => e && typeof e.id === "string" && validIds.has(e.id));
    setState((s) => {
      const map = new Map(s.library.map((e) => [e.id, e]));
      clean.forEach((e) => map.set(e.id, { id: e.id, enabled: e.enabled !== false, savedAt: e.savedAt || new Date().toISOString(), note: e.note }));
      return { ...s, library: [...map.values()] };
    });
    return clean.length;
  },
  clearLibrary() { setState((s) => ({ ...s, library: [] })); },
  resetAll() { setState(() => DEFAULT); },
  snapshot: () => state,
};
