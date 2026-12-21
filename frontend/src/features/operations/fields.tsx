import type { ReactNode } from 'react'
import { Label } from '../../components/ui/label'

export function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="block space-y-1.5 text-sm">
      <Label>{label}</Label>
      {children}
    </div>
  )
}

export function Notice({ children }: { children: ReactNode }) {
  return <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">{children}</p>
}

export function ErrorText({ children }: { children: ReactNode }) {
  return <p className="text-sm text-red-700">{children}</p>
}
