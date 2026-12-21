import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { useToast } from '../../components/Toast'
import { apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Invitation, Member, RoleCode } from '../../lib/types'

const roles: RoleCode[] = ['OWNER', 'ADMIN', 'ACCOUNTANT', 'PROJECT_MANAGER', 'SITE_SUPERVISOR', 'INVENTORY_MANAGER', 'EMPLOYEE']

type PendingAction =
  | { type: 'deactivate'; member: Member }
  | { type: 'activate'; member: Member }
  | { type: 'revoke'; invitation: Invitation }

export function UsersSettingsPage() {
  const { hasPermission, user } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<RoleCode>('EMPLOYEE')
  const [pending, setPending] = useState<PendingAction | null>(null)
  const [busy, setBusy] = useState(false)
  const canManage = hasPermission('members:manage')
  const members = useQuery({ queryKey: ['members'], queryFn: () => apiFetch<Member[]>('/members?page=0&size=100') })
  const invitations = useQuery({
    queryKey: ['invitations'],
    queryFn: () => apiFetch<Invitation[]>('/invitations'),
    enabled: canManage,
  })

  const invite = useMutation({
    mutationFn: () => apiFetch<Invitation>('/invitations', { method: 'POST', body: JSON.stringify({ email, role }) }),
    onSuccess: (data) => {
      toast.push(data.developmentLink ? `Invitation created. Local link: ${data.developmentLink}` : 'Invitation created')
      setEmail('')
      queryClient.invalidateQueries({ queryKey: ['invitations'] })
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    },
    onError: (error: Error) => toast.push(error.message, 'error'),
  })

  async function updateMember(membershipId: string, body: Record<string, string>) {
    try {
      await apiFetch(`/members/${membershipId}`, { method: 'PATCH', body: JSON.stringify(body) })
      toast.push('Member updated')
      queryClient.invalidateQueries({ queryKey: ['members'] })
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    } catch (error) {
      toast.push(error instanceof Error ? error.message : 'Unable to update member', 'error')
    }
  }

  async function confirmPending() {
    if (!pending) return
    setBusy(true)
    try {
      if (pending.type === 'revoke') {
        await apiFetch(`/invitations/${pending.invitation.id}/revoke`, { method: 'POST' })
        toast.push('Invitation revoked')
        queryClient.invalidateQueries({ queryKey: ['invitations'] })
        queryClient.invalidateQueries({ queryKey: ['overview'] })
      } else {
        await updateMember(pending.member.membershipId, {
          status: pending.type === 'deactivate' ? 'DEACTIVATED' : 'ACTIVE',
        })
      }
      setPending(null)
    } catch (error) {
      toast.push(error instanceof Error ? error.message : 'Unable to complete this action', 'error')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold">People</h1>
      {canManage && (
        <Card>
          <h2 className="text-lg font-semibold">Invite a team member</h2>
          <form
            className="mt-4 grid gap-3 md:grid-cols-[1fr_200px_auto]"
            onSubmit={(event) => {
              event.preventDefault()
              invite.mutate()
            }}
          >
            <div>
              <Label htmlFor="invite-email">Email</Label>
              <Input id="invite-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </div>
            <div>
              <Label htmlFor="invite-role">Role</Label>
              <select id="invite-role" className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm" value={role} onChange={(e) => setRole(e.target.value as RoleCode)}>
                {roles.map((item) => <option key={item} value={item}>{item.replaceAll('_', ' ')}</option>)}
              </select>
            </div>
            <div className="flex items-end">
              <Button type="submit" disabled={invite.isPending}>{invite.isPending ? 'Sending…' : 'Send invitation'}</Button>
            </div>
          </form>
        </Card>
      )}
      <Card>
        <h2 className="text-lg font-semibold">Members</h2>
        {members.isLoading && <p className="mt-3 text-sm text-slate-500">Loading members…</p>}
        {members.isError && <p className="mt-3 text-sm text-red-600">Unable to load members. Refresh the page to try again.</p>}
        {members.data?.length === 0 && <p className="mt-3 text-sm text-slate-500">No members found for this company.</p>}
        <div className="mt-4 space-y-3 md:hidden">
          {members.data?.map((member) => (
            <div key={member.membershipId} className="rounded-xl border border-slate-100 p-3">
              <p className="font-medium">{member.fullName}</p>
              <p className="text-sm text-slate-500">{member.email}</p>
              <p className="mt-2 text-sm text-slate-600">{member.role.replaceAll('_', ' ')} · {member.status}</p>
              {canManage && (
                <div className="mt-3 flex flex-wrap items-center gap-2">
                  <select
                    aria-label={`Role for ${member.fullName}`}
                    className="rounded-md border border-slate-200 px-2 py-1 text-sm"
                    value={member.role}
                    onChange={(e) => updateMember(member.membershipId, { role: e.target.value })}
                  >
                    {roles.map((item) => <option key={item} value={item}>{item.replaceAll('_', ' ')}</option>)}
                  </select>
                  {member.userId !== user?.id && (
                    <Button
                      variant="secondary"
                      onClick={() => setPending({
                        type: member.status === 'ACTIVE' ? 'deactivate' : 'activate',
                        member,
                      })}
                    >
                      {member.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                    </Button>
                  )}
                </div>
              )}
            </div>
          ))}
        </div>
        <div className="mt-4 hidden overflow-x-auto md:block">
          <table className="min-w-[640px] w-full text-left text-sm">
            <thead>
              <tr className="border-b text-slate-500">
                <th className="py-2 pr-4">Name</th>
                <th className="py-2 pr-4">Email</th>
                <th className="py-2 pr-4">Role</th>
                <th className="py-2 pr-4">Status</th>
                {canManage && <th className="py-2">Actions</th>}
              </tr>
            </thead>
            <tbody>
              {members.data?.map((member) => (
                <tr key={member.membershipId} className="border-b border-slate-100">
                  <td className="py-3 pr-4">{member.fullName}</td>
                  <td className="py-3 pr-4">{member.email}</td>
                  <td className="py-3 pr-4">
                    {canManage ? (
                      <select
                        aria-label={`Role for ${member.fullName}`}
                        className="rounded-md border border-slate-200 px-2 py-1"
                        value={member.role}
                        onChange={(e) => updateMember(member.membershipId, { role: e.target.value })}
                      >
                        {roles.map((item) => <option key={item} value={item}>{item.replaceAll('_', ' ')}</option>)}
                      </select>
                    ) : member.role.replaceAll('_', ' ')}
                  </td>
                  <td className="py-3 pr-4">{member.status}</td>
                  {canManage && (
                    <td className="py-3">
                      {member.userId !== user?.id && (
                        <Button
                          variant="secondary"
                          onClick={() => setPending({
                            type: member.status === 'ACTIVE' ? 'deactivate' : 'activate',
                            member,
                          })}
                        >
                          {member.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                        </Button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
      {canManage && (
        <Card>
          <h2 className="text-lg font-semibold">Invitations</h2>
          {invitations.isLoading && <p className="mt-3 text-sm text-slate-500">Loading invitations…</p>}
          {invitations.isError && <p className="mt-3 text-sm text-red-600">Unable to load invitations.</p>}
          <ul className="mt-3 space-y-2 text-sm">
            {invitations.data?.length === 0 && <li className="text-slate-500">No invitations yet. Send one to add a teammate.</li>}
            {invitations.data?.map((invitation) => (
              <li key={invitation.id} className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 py-2">
                <span>{invitation.email} · {invitation.role} · {invitation.status}</span>
                {invitation.status === 'PENDING' && (
                  <Button variant="secondary" onClick={() => setPending({ type: 'revoke', invitation })}>
                    Revoke
                  </Button>
                )}
              </li>
            ))}
          </ul>
        </Card>
      )}
      <ConfirmDialog
        open={pending !== null}
        title={
          pending?.type === 'revoke'
            ? 'Revoke invitation?'
            : pending?.type === 'deactivate'
              ? 'Deactivate member?'
              : 'Activate member?'
        }
        description={
          pending?.type === 'revoke'
            ? `This invitation for ${pending.invitation.email} will no longer be usable.`
            : pending?.type === 'deactivate'
              ? `${pending.member.fullName} will lose access to this company until reactivated.`
              : pending
                ? `${pending.member.fullName} will regain access to this company.`
                : ''
        }
        confirmLabel={pending?.type === 'revoke' ? 'Revoke invitation' : pending?.type === 'deactivate' ? 'Deactivate' : 'Activate'}
        tone={pending?.type === 'activate' ? 'primary' : 'danger'}
        busy={busy}
        onCancel={() => setPending(null)}
        onConfirm={confirmPending}
      />
    </div>
  )
}
