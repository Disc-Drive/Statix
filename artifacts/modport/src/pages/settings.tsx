import type { ReactNode } from "react";
import { Globe, HardDrive, PackageX, ShieldCheck } from "lucide-react";
import { actions, useStore } from "@/lib/store";
import { PageHead } from "@/components/shell";
import { Switch } from "@/components/ui/switch";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger } from "@/components/ui/alert-dialog";
import { useToast } from "@/hooks/use-toast";

function Row({ title, desc, children }: { title: string; desc: string; children: ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-6 py-5 border-b last:border-b-0">
      <div><h3 className="font-semibold">{title}</h3><p className="text-sm text-muted-foreground">{desc}</p></div>
      {children}
    </div>
  );
}

export default function SettingsPage() {
  const p = useStore((s) => s.prefs);
  const libCount = useStore((s) => s.library.length);
  const { toast } = useToast();
  return (
    <>
      <PageHead kicker="Browser preferences" title={<>Settings<span className="text-primary">.</span></>}>
        Everything here is stored in this browser's local storage. Clear your site data and it is gone.
      </PageHead>
      <div className="mx-auto max-w-7xl px-4 sm:px-6 grid lg:grid-cols-[1.4fr_1fr] gap-6">
        <div className="rounded-3xl border bg-card px-6">
          <Row title="Compact catalog cards" desc="Fit more entries on small handheld screens.">
            <Switch data-testid="switch-compact" checked={p.compactCards} onCheckedChange={(v) => actions.setPref("compactCards", v)} />
          </Row>
          <Row title="Reduce motion" desc="Turn off entrance and pop animations.">
            <Switch data-testid="switch-motion" checked={p.reduceMotion} onCheckedChange={(v) => actions.setPref("reduceMotion", v)} />
          </Row>
          <Row title="Show untested entries" desc="When filtering by device, include entries with no fit info.">
            <Switch data-testid="switch-untested" checked={p.showUntested} onCheckedChange={(v) => actions.setPref("showUntested", v)} />
          </Row>
          <Row title="Default sort" desc="How the catalog is ordered when you arrive.">
            <Select value={p.defaultSort} onValueChange={(v) => actions.setPref("defaultSort", v)}>
              <SelectTrigger data-testid="select-default-sort" className="w-44 rounded-full"><SelectValue /></SelectTrigger>
              <SelectContent>
                <SelectItem value="featured">Curated order</SelectItem>
                <SelectItem value="updated">Recently updated</SelectItem>
                <SelectItem value="name">Name A to Z</SelectItem>
                <SelectItem value="fit">Best device fit</SelectItem>
              </SelectContent>
            </Select>
          </Row>
          <Row title="Reset Modport" desc={`Clears ${libCount} library entries, device profiles and preferences.`}>
            <AlertDialog>
              <AlertDialogTrigger data-testid="button-reset-all" className="h-9 px-4 rounded-full border border-destructive text-destructive text-sm font-semibold hover:bg-destructive hover:text-destructive-foreground transition-colors">Reset</AlertDialogTrigger>
              <AlertDialogContent>
                <AlertDialogHeader><AlertDialogTitle className="font-display">Reset everything?</AlertDialogTitle><AlertDialogDescription>Your library, notes, device choices and preferences will be wiped from this browser.</AlertDialogDescription></AlertDialogHeader>
                <AlertDialogFooter><AlertDialogCancel>Cancel</AlertDialogCancel><AlertDialogAction data-testid="button-confirm-reset" className="bg-destructive text-destructive-foreground" onClick={() => { actions.resetAll(); toast({ title: "Modport reset", description: "Fresh start." }); }}>Reset all</AlertDialogAction></AlertDialogFooter>
              </AlertDialogContent>
            </AlertDialog>
          </Row>
        </div>
        <aside className="rounded-3xl bg-secondary text-secondary-foreground p-6 space-y-5">
          <h2 className="font-display text-2xl font-extrabold">How Modport works</h2>
          {[
            [Globe, "Browser only", "No accounts, no servers. Your library is saved with localStorage on this device."],
            [HardDrive, "No device bridge", "Modport cannot detect, connect to or install onto a handheld. Enabled toggles are your own plan."],
            [PackageX, "No packages hosted", "Themes and patches are not distributed here. Always get files from original creators."],
            [ShieldCheck, "Demo catalog", "Every listing, author and compatibility rating is fictional and illustrative."],
          ].map(([Icon, t, d]) => {
            const I = Icon as typeof Globe;
            return (
              <div key={t as string} className="flex gap-3"><I className="size-5 text-primary shrink-0 mt-0.5" /><div><h3 className="font-semibold">{t as string}</h3><p className="text-sm text-secondary-foreground/70">{d as string}</p></div></div>
            );
          })}
        </aside>
      </div>
    </>
  );
}
