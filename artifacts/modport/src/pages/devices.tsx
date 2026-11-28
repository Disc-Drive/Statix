import { Check, Plus, Minus, Unplug } from "lucide-react";
import { CATALOG, DEVICES } from "@/lib/catalog";
import { actions, useStore } from "@/lib/store";
import { PageHead } from "@/components/shell";
import { useToast } from "@/hooks/use-toast";
import { cn } from "@/lib/utils";

const SHAPES: Record<string, string> = { "16:9": "w-28 h-14", "4:3": "w-20 h-16", "1:1": "w-16 h-16", dual: "w-20 h-12" };

export default function DevicesPage() {
  const active = useStore((s) => s.activeDevice);
  const mine = useStore((s) => s.myDevices);
  const { toast } = useToast();
  return (
    <>
      <PageHead kicker="Profiles" title={<>Your devices<span className="text-primary">.</span></>}>
        Pick the handheld you are customizing. Modport uses it to filter the catalog and highlight illustrative fit. Nothing is detected or connected; this is just a preference saved in your browser.
      </PageHead>
      <div className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="mb-6 rounded-2xl bg-muted p-4 flex gap-3 text-sm"><Unplug className="size-5 text-primary shrink-0" />No native device bridge. Modport cannot see, read or write to any handheld.</div>
        <div className="grid sm:grid-cols-2 lg:grid-cols-3 gap-4">
          {DEVICES.map((d, i) => {
            const isActive = active === d.id;
            const isMine = mine.includes(d.id);
            const fits = CATALOG.filter((c) => c.compat[d.id] === "works").length;
            return (
              <div key={d.id} data-testid={`card-device-${d.id}`} style={{ animationDelay: `${i * 50}ms` }} className={cn("rise rounded-3xl border-2 p-5 bg-card transition-all duration-300", isActive ? "border-primary shadow-[0_8px_0_hsl(16_92%_54%/.25)]" : "hover:border-foreground/30 hover:-translate-y-0.5")}>
                <div className="h-28 rounded-2xl dots bg-muted grid place-items-center">
                  <div className={cn("relative rounded-xl bg-secondary p-1.5 transition-transform", SHAPES[d.aspect], isActive && "scale-110")}>
                    <div className={cn("w-full h-full rounded-md", isActive ? "bg-primary" : "bg-secondary-foreground/20")} />
                    {d.aspect === "dual" && <div className="absolute -bottom-9 left-0 right-0 h-8 rounded-xl bg-secondary p-1.5"><div className="w-full h-full rounded-md bg-secondary-foreground/15" /></div>}
                  </div>
                </div>
                <div className="mt-4 flex items-start justify-between gap-2">
                  <div>
                    <h3 className="font-display text-xl font-bold">{d.name}</h3>
                    <p className="font-mono text-[11px] text-muted-foreground">{d.form} / {d.screen}</p>
                  </div>
                  {isActive && <span className="font-mono text-[10px] uppercase bg-primary text-primary-foreground rounded-full px-2 py-1">Active</span>}
                </div>
                <p className="text-sm text-foreground/65 mt-2">{d.note}</p>
                <p className="font-mono text-xs mt-3">{fits} demo entries marked as likely fits</p>
                <div className="mt-4 flex gap-2">
                  <button data-testid={`button-activate-${d.id}`} onClick={() => { actions.setActive(isActive ? null : d.id); toast({ title: isActive ? "Active profile cleared" : `${d.name} is now active`, description: "Saved in this browser." }); }}
                    className={cn("flex-1 h-10 rounded-full text-sm font-semibold flex items-center justify-center gap-2 transition-all active:scale-95", isActive ? "bg-secondary text-secondary-foreground" : "bg-primary text-primary-foreground")}>
                    <Check className="size-4" />{isActive ? "Active profile" : "Set active"}
                  </button>
                  <button data-testid={`button-mine-${d.id}`} onClick={() => actions.toggleMine(d.id)} className="h-10 px-3 rounded-full border text-sm font-semibold flex items-center gap-1 hover:border-foreground/40 transition-colors">
                    {isMine ? <Minus className="size-4" /> : <Plus className="size-4" />}{isMine ? "Owned" : "I own this"}
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </>
  );
}
