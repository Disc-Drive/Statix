import { useRef, useState } from "react";
import { Link } from "wouter";
import { Download, Upload, Trash2, Power, BookOpen } from "lucide-react";
import { CATALOG } from "@/lib/catalog";
import { actions, useStore, type LibEntry } from "@/lib/store";
import { Cover, CompatChip, TypePill } from "@/components/mod-ui";
import { ModDetail } from "@/components/mod-detail";
import { PageHead } from "@/components/shell";
import { useToast } from "@/hooks/use-toast";
import { Switch } from "@/components/ui/switch";
import { AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger } from "@/components/ui/alert-dialog";
import { cn } from "@/lib/utils";

export default function LibraryPage() {
  const lib = useStore((s) => s.library);
  const active = useStore((s) => s.activeDevice);
  const [open, setOpen] = useState<string | null>(null);
  const [filter, setFilter] = useState<"all" | "on" | "off">("all");
  const fileRef = useRef<HTMLInputElement>(null);
  const { toast } = useToast();

  const rows = lib
    .map((e) => ({ e, item: CATALOG.find((c) => c.id === e.id) }))
    .filter((r): r is { e: LibEntry; item: (typeof CATALOG)[number] } => !!r.item)
    .filter((r) => filter === "all" || (filter === "on" ? r.e.enabled : !r.e.enabled));
  const on = lib.filter((e) => e.enabled).length;

  const exportJson = () => {
    const blob = new Blob([JSON.stringify({ app: "modport", version: 1, exportedAt: new Date().toISOString(), library: lib }, null, 2)], { type: "application/json" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "modport-library.json";
    a.click();
    URL.revokeObjectURL(a.href);
    toast({ title: "Library exported", description: `${lib.length} entries written to modport-library.json` });
  };
  const importJson = async (f: File) => {
    try {
      const data = JSON.parse(await f.text());
      const arr = Array.isArray(data) ? data : data.library;
      if (!Array.isArray(arr)) throw new Error();
      const n = actions.importLibrary(arr, new Set(CATALOG.map((c) => c.id)));
      toast({ title: "Import complete", description: `${n} matching entries merged into your library.` });
    } catch {
      toast({ title: "Could not read that file", description: "Expected a Modport library JSON export.", variant: "destructive" });
    }
  };

  return (
    <>
      <PageHead kicker="Your shelf" title={<>Library<span className="text-primary">.</span></>}>
        Saved themes and mods, with an enabled or disabled plan you track yourself. These toggles are notes for you, not a reading of what is actually on your device.
      </PageHead>
      <div className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="flex flex-wrap items-center gap-3 mb-6">
          <div className="flex rounded-full bg-muted p-1">
            {(["all", "on", "off"] as const).map((f) => (
              <button key={f} data-testid={`tab-lib-${f}`} onClick={() => setFilter(f)} className={cn("px-4 h-9 rounded-full text-sm font-semibold transition-all", filter === f ? "bg-secondary text-secondary-foreground" : "text-foreground/60")}>
                {f === "all" ? `All ${lib.length}` : f === "on" ? `Planned on ${on}` : `Off ${lib.length - on}`}
              </button>
            ))}
          </div>
          <div className="ml-auto flex gap-2">
            <input ref={fileRef} type="file" accept="application/json" className="hidden" data-testid="input-import" onChange={(e) => { const f = e.target.files?.[0]; if (f) importJson(f); e.target.value = ""; }} />
            <button data-testid="button-import" onClick={() => fileRef.current?.click()} className="h-10 px-4 rounded-full border bg-card text-sm font-semibold flex items-center gap-2 hover:border-foreground/40 transition-colors"><Upload className="size-4" />Import</button>
            <button data-testid="button-export" disabled={!lib.length} onClick={exportJson} className="h-10 px-4 rounded-full bg-secondary text-secondary-foreground text-sm font-semibold flex items-center gap-2 disabled:opacity-40"><Download className="size-4" />Export JSON</button>
          </div>
        </div>

        {lib.length === 0 ? (
          <div className="rounded-3xl border-2 border-dashed p-10 sm:p-16 text-center dots rise">
            <div className="mx-auto w-28 h-16 rounded-2xl bg-secondary relative"><div className="absolute inset-y-3 inset-x-8 rounded bg-primary/80" /><span className="absolute left-2.5 top-1/2 -translate-y-1/2 size-3 rounded-full bg-white/30" /><span className="absolute right-2.5 top-1/2 -translate-y-1/2 size-3 rounded-full bg-primary" /></div>
            <h3 className="font-display text-3xl font-extrabold mt-6">An empty cartridge slot</h3>
            <p className="text-muted-foreground mt-2 max-w-md mx-auto">Save a launcher theme or a game patch from the catalog and it lands here, ready to plan around.</p>
            <Link href="/" data-testid="link-empty-discover" className="inline-flex mt-6 h-11 px-6 items-center rounded-full bg-primary text-primary-foreground font-semibold shadow-[0_4px_0_hsl(16_80%_38%)]">Go discover</Link>
          </div>
        ) : rows.length === 0 ? (
          <p className="text-muted-foreground py-10 text-center">No entries in this view.</p>
        ) : (
          <div className="grid gap-3">
            {rows.map(({ e, item }, i) => (
              <div key={e.id} data-testid={`row-lib-${e.id}`} style={{ animationDelay: `${i * 35}ms` }} className={cn("rise grid grid-cols-[72px_1fr] sm:grid-cols-[110px_1fr_auto] gap-4 items-center rounded-2xl border bg-card p-3 transition-all", !e.enabled && "opacity-60")}>
                <button onClick={() => setOpen(item.id)} data-testid={`button-open-${e.id}`} className="rounded-xl overflow-hidden"><Cover item={item} className="h-16 sm:h-20" /></button>
                <div className="min-w-0 space-y-1">
                  <div className="flex gap-2 items-center flex-wrap"><TypePill type={item.type} />{active && <CompatChip v={item.compat[active]} />}</div>
                  <button onClick={() => setOpen(item.id)} className="font-display text-lg font-bold hover:text-primary transition-colors text-left">{item.name}</button>
                  <input data-testid={`input-note-${e.id}`} defaultValue={e.note ?? ""} onBlur={(ev) => actions.setNote(e.id, ev.target.value)} placeholder="Add a private note..." className="w-full bg-transparent text-sm text-foreground/70 outline-none border-b border-transparent focus:border-border" />
                </div>
                <div className="col-span-2 sm:col-span-1 flex items-center gap-3 justify-end">
                  <label className="flex items-center gap-2 font-mono text-xs uppercase">
                    <Power className={cn("size-4", e.enabled ? "text-primary" : "text-muted-foreground")} />{e.enabled ? "Planned on" : "Off"}
                    <Switch data-testid={`switch-enabled-${e.id}`} checked={e.enabled} onCheckedChange={() => actions.toggleEnabled(e.id)} />
                  </label>
                  <button data-testid={`button-remove-${e.id}`} onClick={() => { actions.toggleSave(e.id); toast({ title: "Removed from library", description: item.name }); }} className="size-9 grid place-items-center rounded-full hover:bg-destructive/10 hover:text-destructive transition-colors" aria-label="Remove"><Trash2 className="size-4" /></button>
                </div>
              </div>
            ))}
          </div>
        )}

        {lib.length > 0 && (
          <div className="mt-8 flex flex-wrap justify-between items-center gap-3 text-sm text-muted-foreground">
            <span className="flex items-center gap-2"><BookOpen className="size-4" />Saved only in this browser's local storage.</span>
            <AlertDialog>
              <AlertDialogTrigger data-testid="button-clear-library" className="text-destructive font-semibold hover:underline">Clear library</AlertDialogTrigger>
              <AlertDialogContent>
                <AlertDialogHeader><AlertDialogTitle className="font-display">Clear every saved entry?</AlertDialogTitle><AlertDialogDescription>This removes {lib.length} items and their notes from this browser. Export first if you want a copy.</AlertDialogDescription></AlertDialogHeader>
                <AlertDialogFooter><AlertDialogCancel>Keep them</AlertDialogCancel><AlertDialogAction data-testid="button-confirm-clear" onClick={() => actions.clearLibrary()} className="bg-destructive text-destructive-foreground">Clear library</AlertDialogAction></AlertDialogFooter>
              </AlertDialogContent>
            </AlertDialog>
          </div>
        )}
      </div>
      <ModDetail id={open} onClose={() => setOpen(null)} />
    </>
  );
}
