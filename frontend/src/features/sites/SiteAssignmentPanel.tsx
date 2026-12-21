import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { useToast } from '../../components/Toast'
import { apiFetch } from '../../lib/api'
import type { Member, SiteAssignmentRecord, SiteAssignmentRole } from '../../lib/types'
import { ErrorText, Field, Notice } from '../operations/fields'

const roles: SiteAssignmentRole[] = ['SUPERVISOR', 'MEMBER', 'VIEWER']

export function SiteAssignmentPanel({
  siteId,
  people,
  canAssign,
}: {
  siteId: string
  people: Member[]
  canAssign: boolean
}) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [membershipId, setMembershipId] = useState('')
  const [assignment, setAssignment] = useState<SiteAssignmentRole>('SUPERVISOR')
  const [historyOpen, setHistoryOpen] = useState(false)
  const [pendingEnd, setPendingEnd] = useState<SiteAssignmentRecord | null>(null)
  const current = useQuery({
    queryKey: ['site-assignments', siteId, true],
    queryFn: () => apiFetch<SiteAssignmentRecord[]>(`/sites/${siteId}/assignments?current=true`),
  })
  const history = useQuery({
    queryKey: ['site-assignments', siteId, false],
    queryFn: () => apiFetch<SiteAssignmentRecord[]>(`/sites/${siteId}/assignments?current=false`),
    enabled: historyOpen,
  })
  const assign = useMutation({
    mutationFn: () => apiFetch(`/sites/${siteId}/assignments`, {
      method: 'POST',
      body: JSON.stringify({ membershipId, assignment }),
    }),
    onSuccess: () => {
      toast.push('Assignment saved. If they were new to the project, they now have project access.')
      setMembershipId('')
      queryClient.invalidateQueries({ queryKey: ['site-assignments', siteId] })
      queryClient.invalidateQueries({ queryKey: ['sites'] })
      queryClient.invalidateQueries({ queryKey: ['project-members'] })
    },
    onError: (reason: Error) => toast.push(reason.message, 'error'),
  })
  const end = useMutation({
    mutationFn: (id: string) => apiFetch(`/sites/${siteId}/assignments/${id}/end`, {
      method: 'POST',
      body: JSON.stringify({}),
    }),
    onSuccess: () => {
      toast.push('Assignment ended')
      setPendingEnd(null)
      queryClient.invalidateQueries({ queryKey: ['site-assignments', siteId] })
      queryClient.invalidateQueries({ queryKey: ['sites'] })
    },
    onError: (reason: Error) => toast.push(reason.message, 'error'),
  })

  return (
    <div className="space-y-4">
      <h2 className="font-medium">People on this site</h2>
      <p className="text-sm text-slate-600">
        Assigning someone who is not already on the project grants them project-level membership. That is recorded in the audit log. Ending a site assignment does not remove them from the project.
      </p>
      {current.isLoading && <Notice>Loading assignments…</Notice>}
      {current.data?.length === 0 && <Notice>No current assignments.</Notice>}
      <ul className="space-y-2">
        {current.data?.map((item) => (
          <li key={item.id} className="flex flex-col gap-2 rounded-lg border border-slate-200 p-3 text-sm sm:flex-row sm:items-center sm:justify-between">
            <span>{item.fullName} · {item.email} · {item.assignment}</span>
            {canAssign && (
              <Button className="min-h-11" variant="secondary" onClick={() => setPendingEnd(item)}>End</Button>
            )}
          </li>
        ))}
      </ul>
      {canAssign && (
        <div className="grid gap-3 sm:grid-cols-[1fr_160px_auto]">
          <Field label="Person">
            <select className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={membershipId} onChange={(event) => setMembershipId(event.target.value)} aria-label="Site member">
              <option value="">Choose a person</option>
              {people.map((person) => (
                <option key={person.membershipId} value={person.membershipId}>{person.fullName}</option>
              ))}
            </select>
          </Field>
          <Field label="Role">
            <select className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={assignment} onChange={(event) => setAssignment(event.target.value as SiteAssignmentRole)} aria-label="Site assignment">
              {roles.map((item) => <option key={item} value={item}>{item}</option>)}
            </select>
          </Field>
          <div className="flex items-end">
            <Button className="min-h-11 w-full" onClick={() => assign.mutate()} disabled={!membershipId || assign.isPending}>Assign</Button>
          </div>
        </div>
      )}
      {assign.isError && <ErrorText>{assign.error.message}</ErrorText>}
      <button type="button" className="text-sm text-brand-blue" onClick={() => setHistoryOpen((open) => !open)}>
        {historyOpen ? 'Hide assignment history' : 'Assignment history'}
      </button>
      {historyOpen && (
        <ul className="space-y-2 text-sm text-slate-600">
          {history.isLoading && <Notice>Loading history…</Notice>}
          {history.data?.map((item) => (
            <li key={item.id}>
              {item.fullName} · {item.assignment}
              {item.current ? ' · current' : ` · ended ${item.endReason ?? ''}`}
            </li>
          ))}
        </ul>
      )}
      <ConfirmDialog
        open={Boolean(pendingEnd)}
        title="End this assignment?"
        description={pendingEnd ? `${pendingEnd.fullName} will lose this site duty. They stay on the project team. History is kept.` : ''}
        confirmLabel="End assignment"
        busy={end.isPending}
        onConfirm={() => pendingEnd && end.mutate(pendingEnd.id)}
        onCancel={() => setPendingEnd(null)}
      />
    </div>
  )
}
