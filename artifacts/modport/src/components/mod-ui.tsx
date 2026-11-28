import { useState } from "react";
import { Bookmark, BookmarkCheck, Layers, Wrench } from "lucide-react";
import type { CatalogItem } from "@/lib/catalog";
import { actions, useStore } from "@/lib/store";
import { useToast } from "@/hooks/use-toast";
import { cn } from "@/lib/utils";

export function Cover({ item, className }: { item: CatalogItem; className?: string }) {
  const h = item.hue;
  const bgs: Record<CatalogItem["pattern"], string> = {
    grid: `linear-gradient(hsl(${h} 60% 30% / .35) 1px, transparent 1px) 0 0/18px 18px, linear-gradient(90deg, hsl(${h} 60% 30% / .35) 1px, transparent 1px) 0 0/18px 18px`,
    stripes: `repeating-linear-gradient(-35deg, hsl(${h} 80% 45% / .5) 0 10px, transparent 10px 22px)`,
    rings: `repeating-radial-gradient(circle at 80% 20%, hsl(${h} 70% 40% / .45) 0 2px, transparent 2px 16px)`,
    pixels: `conic-gradient(hsl(${h} 70% 35% / .35) 25%, transparent 0 50%, hsl(${h} 70% 35% / .35) 0 75%, transparent 0) 0 0/24px 24px`,
  };
  return (
    <div className={cn("relative overflow-hidden", className)} style={{ background: `${bgs[item.pattern]}, linear-gradient(135deg, hsl(${h} 85% 62%), hsl(${(h + 40) % 360} 75% 48%))` }}>
      <div className="absolute inset-x-[18%] top-[22%] bottom-[22%] rounded-[14px] bg-[hsl(232_38%_14%)] shadow-[0_10px_0_hsl(232_38%_8%/.35)] flex items-center justify-center">
        <div className="absolute inset-[10%_22%] rounded-md" style={{ background: `linear-gradient(160deg, hsl(${h} 90% 70%), hsl(${(h + 60) % 360} 70% 40%))` }} />
        <span className="relative font-display font-extrabold text-[hsl(40_38%_96%)] text-lg tracking-tight drop-shadow">{item.name.split(" ")[0]}</span>
        <span className="absolute left-[5%] top-1/2 -translate-y-1/2 w-[9%] aspect-square rounded-full bg-[hsl(40_38%_90%/.25)]" />
        <span className="absolute right-[5%] top-1/2 -translate-y-1/2 w-[9%] aspect-square rounded-full bg-[hsl(16_92%_54%)]" />
      </div>
    </div>
  );
}

export function TypePill({ type }: { type: CatalogItem["type"] }) {
  const Icon = type === "theme" ? Layers : Wrench;
  return (
    <span className={cn("inline-flex items-center gap-1 rounded-full px-2 py-0.5 font-mono text-[10px] uppercase tracking-wider", type === "theme" ? "bg-secondary text-secondary-foreground" : "bg-accent text-accent-foreground")}>
      <Icon className="size-3" /> {type === "theme" ? "Theme" : "Game mod"}
    </span>
  );
}

export function DemoTag() {
  return <span className="font-mono text-[10px] uppercase tracking-wider rounded border border-dashed border-foreground/30 px-1.5 py-0.5 text-muted-foreground">Demo</span>;
}

export function SaveButton({ id, name, big }: { id: string; name: string; big?: boolean }) {
  const saved = useStore((s) => s.library.some((e) => e.id === id));
  const [k, setK] = useState(0);
  const { toast } = useToast();
  return (
    <button
      data-testid={`button-save-${id}`}
      onClick={(e) => {
        e.stopPropagation();
        const now = actions.toggleSave(id);
        setK((x) => x + 1);
        toast({ title: now ? "Saved to your library" : "Removed from library", description: now ? `${name} is now on your shelf. Stored in this browser only.` : `${name} was taken off your shelf.` });
      }}
      className={cn(
        "inline-flex items-center justify-center gap-2 rounded-full font-semibold transition-all duration-200 active:scale-95",
        big ? "h-12 px-6 text-base" : "h-9 px-3.5 text-sm",
        saved ? "bg-secondary text-secondary-foreground hover:bg-secondary/85" : "bg-primary text-primary-foreground hover:-translate-y-0.5 shadow-[0_4px_0_hsl(16_80%_38%)] hover:shadow-[0_6px_0_hsl(16_80%_38%)]",
      )}
      aria-pressed={saved}
    >
      <span key={k} className={k ? "pop" : ""}>{saved ? <BookmarkCheck className="size-4" /> : <Bookmark className="size-4" />}</span>
      {saved ? "Saved" : "Save"}
    </button>
  );
}

const compatStyle = {
  works: "bg-accent text-accent-foreground",
  partial: "bg-[hsl(45_95%_62%)] text-foreground",
  untested: "bg-muted text-muted-foreground",
};
export function CompatChip({ v }: { v: "works" | "partial" | "untested" }) {
  return <span className={cn("rounded-full px-2 py-0.5 font-mono text-[10px] uppercase tracking-wider", compatStyle[v])}>{v === "works" ? "Likely fits" : v === "partial" ? "Partial" : "Untested"}</span>;
}
