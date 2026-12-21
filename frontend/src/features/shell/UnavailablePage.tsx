import { Card } from '../../components/ui/card'

export function UnavailablePage({ title, phase }: { title: string; phase: string }) {
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-semibold">{title}</h1>
        <span className="rounded-full bg-amber-50 px-2.5 py-1 text-xs font-semibold uppercase tracking-wide text-amber-800">
          Coming Soon
        </span>
      </div>
      <Card>
        <p className="text-sm font-medium text-brand-text">{title} is not available yet.</p>
        <p className="mt-2 text-sm text-slate-600">
          This module is planned for {phase}. It is not operational in the current Workora release, and no actions on this page are active.
        </p>
      </Card>
    </div>
  )
}
