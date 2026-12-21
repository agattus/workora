import { Card } from '../../components/ui/card'

export function UnavailablePage({ title, phase }: { title: string; phase: string }) {
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">{title}</h1>
      <Card>
        <p className="text-sm text-slate-600">
          {title} is part of {phase} and is not available in this foundation release. No actions on this page are active yet.
        </p>
      </Card>
    </div>
  )
}
