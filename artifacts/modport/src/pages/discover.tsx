import { useMemo, useState } from "react";
import { Search, X, SearchX } from "lucide-react";
import { CATALOG, CATEGORIES, DEVICES } from "@/lib/catalog";
import { useStore } from "@/lib/store";
import { Cover, CompatChip, DemoTag, SaveButton, TypePill } from "@/components/mod-ui";
import { ModDetail } from "@/components/mod-detail";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { cn } from "@/lib/utils";

export default function Discover() {
  const prefs = useStore((s) => s.prefs);
  const active = useStore((s) => s.activeDevice);
  const [q, setQ] = useState("");
  const [type, setType] = useState<"all" | "theme" | "mod">("all");
  const [cat, setCat] = useState("all");
  const [dev, setDev] = useState<string>(active ?? "any");
  const [sort, setSort] = useState(prefs.defaultSort);
  const [open, setOpen] = useState<string | null>(null);

  const list = useMemo(() => {
    const t = q.trim().toLowerCase();
    let r = CATALOG.filter((c) =>
      (type === "all" || c.type === type) &&
      (cat === "all" || c.category === cat) &&
      (!t || [c.name, c.tagline, c.author, c.category, ...c.tags].join(" ").toLowerCase().includes(t)) &&
      (dev === "any" || (prefs.showUntested ? true : c.compat[dev] !== "untested")) &&
      (dev === "any" || c.compat[dev] !== "untested" || prefs.showUntested),
    );
    if (dev !== "any") r = r.filter((c) => c.compat[dev] !== "untested" || prefs.showUntested);
    const rank = { works: 0, partial: 1, untested: 2 };
    if (sort === "name") r = [...r].sort((a, b) => a.name.localeCompare(b.name));
    if (sort === "updated") r = [...r].sort((a, b) => b.updated.localeCompare(a.updated));
    if (sort === "fit" && dev !== "any") r = [...r].sort((a, b) => rank[a.compat[dev]] - rank[b.compat[dev]]);
    return r;
  }, [q, type, cat, dev, sort, prefs.showUntested]);

  const reset = () => { setQ(""); setType("all"); setCat("all"); setDev("any"); };
  const featured = CATALOG[0];

  return (
    <>
      <section className="mx-auto max-w-7xl px-4 sm:px-6 pt-8">
        <div className="relative rounded-[28px] bg-secondary text-secondary-foreground overflow-hidden grid md:grid-cols-[1.1fr_1fr] rise">
          <div className="p-7 sm:p-12 flex flex-col justify-center gap-5 relative z-10">
            <p className="font-mono text-xs uppercase tracking-[0.25em] text-primary">Themes + mods, one shelf</p>
            <h1 className="font-display text-5xl sm:text-7xl font-extrabold tracking-tight leading-[0.9]">Make the handheld<br /><span className="text-primary">yours.</span></h1>
            <p className="text-secondary-foreground/75 max-w-md">Browse launcher themes, layouts and game patches side by side, save what fits your device, and keep a personal plan of what you want running. Everything lives in this browser.</p>
            <div className="flex flex-wrap gap-3">
              <button data-testid="button-hero-featured" onClick={() => setOpen(featured.id)} className="h-11 px-5 rounded-full bg-primary text-primary-foreground font-semibold shadow-[0_4px_0_hsl(16_80%_38%)] hover:-translate-y-0.5 transition-transform">See this week's pick</button>
              <a href="#catalog" data-testid="link-hero-browse" className="h-11 px-5 rounded-full border border-white/20 font-semibold grid place-items-center hover:bg-white/10 transition-colors">Browse catalog</a>
            </div>
          </div>
          <div className="relative min-h-[240px]">
            <img src={`${import.meta.env.BASE_URL}hero.png`} alt="Illustrated handheld surrounded by floating theme cards" className="absolute inset-0 w-full h-full object-cover" />
            <div className="absolute inset-0 bg-gradient-to-r from-secondary via-secondary/20 to-transparent md:block hidden" />
          </div>
        </div>
      </section>

      <section id="catalog" className="mx-auto max-w-7xl px-4 sm:px-6 pt-12">
        <div className="flex items-end justify-between flex-wrap gap-3 mb-5">
          <div>
            <h2 className="font-display text-3xl sm:text-4xl font-extrabold tracking-tight">The catalog</h2>
            <p className="text-sm text-muted-foreground flex items-center gap-2 mt-1"><DemoTag /> {CATALOG.length} curated fictional entries. No live stats, no downloads.</p>
          </div>
          <div className="flex rounded-full bg-muted p-1" role="tablist">
            {(["all", "theme", "mod"] as const).map((t) => (
              <button key={t} data-testid={`tab-type-${t}`} onClick={() => setType(t)} className={cn("px-4 h-9 rounded-full text-sm font-semibold transition-all", type === t ? "bg-secondary text-secondary-foreground" : "text-foreground/60 hover:text-foreground")}>
                {t === "all" ? "Everything" : t === "theme" ? "Launcher themes" : "Game mods"}
              </button>
            ))}
          </div>
        </div>

        <div className="sticky top-16 z-30 -mx-4 px-4 sm:mx-0 sm:px-0 py-3 bg-background/90 backdrop-blur grid gap-2 sm:grid-cols-[1fr_auto_auto_auto]">
          <label className="relative">
            <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 size-4 text-muted-foreground" />
            <input data-testid="input-search" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search shaders, carousels, translations..." className="w-full h-11 rounded-full border bg-card pl-10 pr-10 outline-none focus:ring-2 focus:ring-ring transition" />
            {q && <button data-testid="button-clear-search" onClick={() => setQ("")} className="absolute right-3 top-1/2 -translate-y-1/2"><X className="size-4" /></button>}
          </label>
          <Select value={cat} onValueChange={setCat}>
            <SelectTrigger data-testid="select-category" className="h-11 rounded-full sm:w-44 bg-card"><SelectValue /></SelectTrigger>
            <SelectContent><SelectItem value="all">All categories</SelectItem>{CATEGORIES.map((c) => <SelectItem key={c} value={c}>{c}</SelectItem>)}</SelectContent>
          </Select>
          <Select value={dev} onValueChange={setDev}>
            <SelectTrigger data-testid="select-device" className="h-11 rounded-full sm:w-52 bg-card"><SelectValue /></SelectTrigger>
            <SelectContent><SelectItem value="any">Any device</SelectItem>{DEVICES.map((d) => <SelectItem key={d.id} value={d.id}>Fits {d.name}</SelectItem>)}</SelectContent>
          </Select>
          <Select value={sort} onValueChange={setSort}>
            <SelectTrigger data-testid="select-sort" className="h-11 rounded-full sm:w-40 bg-card"><SelectValue /></SelectTrigger>
            <SelectContent>
              <SelectItem value="featured">Curated order</SelectItem>
              <SelectItem value="updated">Recently updated</SelectItem>
              <SelectItem value="name">Name A to Z</SelectItem>
              <SelectItem value="fit">Best device fit</SelectItem>
            </SelectContent>
          </Select>
        </div>

        {list.length === 0 ? (
          <div className="mt-6 rounded-3xl border-2 border-dashed p-12 text-center dots">
            <SearchX className="size-10 mx-auto text-primary" />
            <h3 className="font-display text-2xl font-bold mt-3">Nothing on this shelf</h3>
            <p className="text-muted-foreground mt-1">No demo entries match those filters. Loosen them up and try again.</p>
            <button data-testid="button-reset-filters" onClick={reset} className="mt-5 h-10 px-5 rounded-full bg-secondary text-secondary-foreground font-semibold">Reset filters</button>
          </div>
        ) : (
          <div className={cn("mt-4 grid gap-5", prefs.compactCards ? "grid-cols-2 sm:grid-cols-3 lg:grid-cols-4" : "sm:grid-cols-2 lg:grid-cols-3")}>
            {list.map((c, i) => (
              <article key={c.id} data-testid={`card-mod-${c.id}`} onClick={() => setOpen(c.id)} style={{ animationDelay: `${i * 40}ms` }}
                className={cn("rise group cursor-pointer rounded-3xl bg-card border overflow-hidden transition-all duration-300 hover:-translate-y-1 hover:shadow-[0_10px_0_hsl(232_38%_14%/.12)] hover:border-foreground/30", i === 0 && !prefs.compactCards && "lg:col-span-2 lg:row-span-1")}>
                <div className="overflow-hidden"><Cover item={c} className={cn("transition-transform duration-500 group-hover:scale-105", prefs.compactCards ? "h-32" : "h-44")} /></div>
                <div className="p-4 space-y-2">
                  <div className="flex items-center gap-2 flex-wrap"><TypePill type={c.type} />{dev !== "any" && <CompatChip v={c.compat[dev]} />}</div>
                  <h3 className="font-display text-xl font-bold leading-tight">{c.name}</h3>
                  {!prefs.compactCards && <p className="text-sm text-foreground/65 line-clamp-2">{c.tagline}</p>}
                  <div className="flex items-center justify-between pt-1">
                    <span className="font-mono text-[11px] text-muted-foreground">v{c.version} / {c.category}</span>
                    <SaveButton id={c.id} name={c.name} />
                  </div>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      <section className="mx-auto max-w-7xl px-4 sm:px-6 pt-16 grid md:grid-cols-3 gap-4">
        {[
          ["01", "Browse", "Themes and patches share one catalog, filterable by the device you actually hold."],
          ["02", "Save", "Build a library in this browser. Toggle what you plan to run, add notes, export as JSON."],
          ["03", "Install yourself", "Follow each listing's guidance and get files from original creators. Modport never touches your device."],
        ].map(([n, t, d]) => (
          <div key={n} className="rounded-3xl border p-6 bg-card">
            <span className="font-mono text-primary text-sm">{n}</span>
            <h3 className="font-display text-2xl font-bold mt-1">{t}</h3>
            <p className="text-sm text-foreground/70 mt-2">{d}</p>
          </div>
        ))}
      </section>

      <ModDetail id={open} onClose={() => setOpen(null)} />
    </>
  );
}
