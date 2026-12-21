import { useQuery } from '@tanstack/react-query'
import { Card } from '../../components/ui/card'
import { apiFetch } from '../../lib/api'
import type { AuditLog } from '../../lib/types'

export function AuditPage() {
  const logs = useQuery({
    queryKey: ['audit'],
    queryFn: () => apiFetch<AuditLog[]>('/audit-logs?page=0&size=50'),
  })

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Audit log</h1>
      <Card>
        {logs.isLoading && <p className="text-sm text-slate-500">Loading audit events…</p>}
        {logs.isError && <p className="text-sm text-red-600">Unable to load audit events.</p>}
        {logs.data?.length === 0 && (
          <div className="text-sm text-slate-600">
            <p className="font-medium text-brand-text">No audit events yet</p>
            <p className="mt-1">Saved company, invitation, and membership changes will appear here.</p>
          </div>
        )}
        <ul className="space-y-3 text-sm">
          {logs.data?.map((log) => (
            <li key={log.id} className="border-b border-slate-100 pb-3">
              <div className="font-medium">{log.action}</div>
              <div className="text-slate-500">{new Date(log.createdAt).toLocaleString()} · {log.resourceType ?? 'system'}</div>
            </li>
          ))}
        </ul>
      </Card>
    </div>
  )
}
