import { Dialog, DialogContent, DialogTitle, DialogDescription } from "@/components/ui/dialog";
import { AlertTriangle, Check, Info } from "lucide-react";
import { CATALOG, DEVICES } from "@/lib/catalog";
import { useStore } from "@/lib/store";
import { Cover, CompatChip, DemoTag, SaveButton, TypePill } from "./mod-ui";
import { cn } from "@/lib/utils";

export function ModDetail({ id, onClose }: { id: string | null; onClose: () => void }) {
  const item = CATALOG.find((c) => c.id === id);
  const active = useStore((s) => s.activeDevice);
  return (
    <Dialog open={!!item} onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-w-3xl p-0 gap-0 overflow-hidden max-h-[92dvh] overflow-y-auto bg-card">
        {item && (
          <div data-testid={`detail-${item.id}`}>
            <Cover item={item} className="h-56 sm:h-64" />
            <div className="p-6 sm:p-8 space-y-7">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div className="space-y-2">
                  <div className="flex gap-2 items-center"><TypePill type={item.type} /><DemoTag /><span className="font-mono text-xs text-muted-foreground">{item.category}</span></div>
                  <DialogTitle className="font-display text-3xl sm:text-4xl font-extrabold tracking-tight">{item.name}</DialogTitle>
                  <DialogDescription className="text-base text-foreground/75">{item.tagline}</DialogDescription>
                  <p className="font-mono text-xs text-muted-foreground">by {item.author} (fictional creator)</p>
                </div>
                <SaveButton id={item.id} name={item.name} big />
              </div>

              <dl className="grid grid-cols-3 rounded-xl border overflow-hidden font-mono text-sm">
                {[["Version", item.version], ["Updated", item.updated], ["Listed size", item.size]].map(([k, v]) => (
                  <div key={k} className="p-3 border-r last:border-r-0"><dt className="text-[10px] uppercase tracking-wider text-muted-foreground">{k}</dt><dd className="font-semibold">{v}</dd></div>
                ))}
              </dl>

              <p className="leading-relaxed text-foreground/85">{item.description}</p>

              <section>
                <h3 className="font-display font-bold text-lg mb-2">Requirements</h3>
                <ul className="space-y-1.5">{item.requirements.map((r) => <li key={r} className="flex gap-2 text-sm"><Check className="size-4 mt-0.5 text-primary shrink-0" />{r}</li>)}</ul>
              </section>

              <section>
                <div className="flex items-baseline justify-between mb-2"><h3 className="font-display font-bold text-lg">Compatibility</h3><span className="font-mono text-[10px] uppercase text-muted-foreground">Illustrative, not verified</span></div>
                <div className="rounded-xl border divide-y">
                  {DEVICES.map((d) => (
                    <div key={d.id} className={cn("flex items-center justify-between px-4 py-2.5 text-sm", d.id === active && "bg-primary/10")}>
                      <span>{d.name}{d.id === active && <span className="ml-2 font-mono text-[10px] text-primary uppercase">your active profile</span>}</span>
                      <CompatChip v={item.compat[d.id]} />
                    </div>
                  ))}
                </div>
              </section>

              <section>
                <h3 className="font-display font-bold text-lg mb-3">Installation guidance</h3>
                <ol className="space-y-3">
                  {item.steps.map((s, i) => (
                    <li key={i} className="flex gap-3 text-sm"><span className="size-6 shrink-0 rounded-full bg-secondary text-secondary-foreground font-mono text-xs grid place-items-center">{i + 1}</span><span className="pt-0.5">{s}</span></li>
                  ))}
                </ol>
              </section>

              <div className="rounded-xl bg-muted p-4 text-sm flex gap-3">
                <AlertTriangle className="size-5 text-primary shrink-0" />
                <p>This is a fictional demo listing. Modport runs entirely in your browser, has no connection to your handheld, and does not host or download any theme, patch, or game file.</p>
              </div>
              <p className="flex gap-2 text-xs text-muted-foreground"><Info className="size-4" />Tags: {item.tags.join(", ")}</p>
            </div>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
