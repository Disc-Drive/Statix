import type { ReactNode } from "react";
import { Link, useLocation } from "wouter";
import { Compass, Library, Gamepad2, SlidersHorizontal } from "lucide-react";
import { DEVICES } from "@/lib/catalog";
import { useStore } from "@/lib/store";
import { cn } from "@/lib/utils";

const NAV = [
  { href: "/", label: "Discover", icon: Compass },
  { href: "/library", label: "Library", icon: Library },
  { href: "/devices", label: "Devices", icon: Gamepad2 },
  { href: "/settings", label: "Settings", icon: SlidersHorizontal },
];

export function Shell({ children }: { children: ReactNode }) {
  const [loc] = useLocation();
  const count = useStore((s) => s.library.length);
  const active = useStore((s) => s.activeDevice);
  const reduce = useStore((s) => s.prefs.reduceMotion);
  const dev = DEVICES.find((d) => d.id === active);
  return (
    <div className={cn("grain min-h-[100dvh] bg-background", reduce && "[&_*]:!animate-none")}>
      <header className="sticky top-0 z-40 bg-secondary text-secondary-foreground">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 h-16 flex items-center gap-6">
          <Link href="/" className="flex items-center gap-2 shrink-0" data-testid="link-home">
            <span className="relative w-9 h-6 rounded-md bg-primary"><span className="absolute inset-y-1 left-2 right-2 rounded-sm bg-secondary" /></span>
            <span className="font-display font-extrabold text-xl tracking-tight">modport</span>
          </Link>
          <nav className="hidden md:flex items-center gap-1">
            {NAV.map((n) => (
              <Link key={n.href} href={n.href} data-testid={`link-nav-${n.label.toLowerCase()}`} className={cn("px-3.5 py-2 rounded-full text-sm font-semibold transition-colors", loc === n.href ? "bg-primary text-primary-foreground" : "text-secondary-foreground/70 hover:text-secondary-foreground hover:bg-white/10")}>
                {n.label}{n.label === "Library" && count > 0 && <span className="ml-1.5 font-mono text-xs opacity-80">{count}</span>}
              </Link>
            ))}
          </nav>
          <Link href="/devices" data-testid="link-active-device" className="ml-auto flex items-center gap-2 rounded-full border border-white/15 px-3 py-1.5 text-xs font-mono hover:border-primary transition-colors">
            <Gamepad2 className="size-4 text-primary" />
            <span className="max-w-[9rem] truncate">{dev ? dev.name : "Pick a device"}</span>
          </Link>
        </div>
      </header>
      <main className="pb-28 md:pb-16">{children}</main>
      <nav className="md:hidden fixed bottom-3 inset-x-3 z-40 rounded-2xl bg-secondary text-secondary-foreground grid grid-cols-4 p-1.5 shadow-[0_8px_0_hsl(232_38%_8%/.3)]">
        {NAV.map((n) => (
          <Link key={n.href} href={n.href} data-testid={`link-mnav-${n.label.toLowerCase()}`} className={cn("flex flex-col items-center gap-0.5 rounded-xl py-2 text-[11px] font-semibold transition-colors", loc === n.href ? "bg-primary text-primary-foreground" : "text-secondary-foreground/70")}>
            <n.icon className="size-5" />{n.label}
          </Link>
        ))}
      </nav>
      <footer className="mx-auto max-w-7xl px-6 pb-24 md:pb-10 font-mono text-[11px] text-muted-foreground">
        Modport is a browser-only organizer. No native device bridge, no package hosting. All catalog entries are fictional demo content.
      </footer>
    </div>
  );
}

export function PageHead({ kicker, title, children }: { kicker: string; title: ReactNode; children?: ReactNode }) {
  return (
    <div className="mx-auto max-w-7xl px-4 sm:px-6 pt-10 pb-6 rise">
      <p className="font-mono text-xs uppercase tracking-[0.2em] text-primary mb-2">{kicker}</p>
      <h1 className="font-display text-4xl sm:text-6xl font-extrabold tracking-tight leading-[0.95]">{title}</h1>
      {children && <div className="mt-4 max-w-2xl text-foreground/70">{children}</div>}
    </div>
  );
}
