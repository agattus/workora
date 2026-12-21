import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { useToast } from '../../components/Toast'
import { apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Invitation, Member, RoleCode } from '../../lib/types'

const roles: RoleCode[] = ['OWNER', 'ADMIN', 'ACCOUNTANT', 'PROJECT_MANAGER', 'SITE_SUPERVISOR', 'INVENTORY_MANAGER', 'EMPLOYEE']
const pageSize = 20

type PendingAction =
  | { type: 'deactivate'; member: Member }
  | { type: 'activate'; member: Member }
  | { type: 'revoke'; invitation: Invitation }
  | { type: 'resend'; invitation: Invitation }
  | { type: 'role'; member: Member; role: RoleCode }

function formatDate(value: string) {
  return new Date(value).toLocaleString()
}

export function UsersSettingsPage() {
  const { hasPermission, user } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<RoleCode>('EMPLOYEE')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [pending, setPending] = useState<PendingAction | null>(null)
  const [busy, setBusy] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)
  const canManage = hasPermission('members:manage')
  const isOwner = user?.role === 'OWNER'
  const members = useQuery({
    queryKey: ['members', page, search],
    queryFn: () => apiFetchPage<Member[]>(`/members?page=${page}&size=${pageSize}&q=${encodeURIComponent(search)}`),
  })
  const invitations = useQuery({
    queryKey: ['invitations'],
    queryFn: () => apiFetch<Invitation[]>('/invitations'),
    enabled: canManage,
  })
  const invite = useMutation({
    mutationFn: () => apiFetch<Invitation>('/invitations', { method: 'POST', body: JSON.stringify({ email, role }) }),
    onSuccess: (data) => {
      const local = data.developmentLink ? ` Local link: ${data.developmentLink}` : ''
      toast.push(`${data.deliveryMessage ?? 'Invitation created'}${local}`)
      setEmail('')
      queryClient.invalidateQueries({ queryKey: ['invitations'] })
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    },
    onError: (error: Error) => toast.push(error.message, 'error'),
  })

  function availableRoles(member?: Member) {
    return roles.filter((item) => item !== 'OWNER' || isOwner || member?.role === 'OWNER')
  }

  function roleLocked(member: Member) {
    return member.lastActiveOwner
  }

  async function confirmPending() {
    if (!pending) return
    setBusy(true)
    setActionError(null)
    try {
      if (pending.type === 'revoke') {
        await apiFetch(`/invitations/${pending.invitation.id}/revoke`, { method: 'POST' })
        toast.push('Invitation revoked')
        queryClient.invalidateQueries({ queryKey: ['invitations'] })
        queryClient.invalidateQueries({ queryKey: ['overview'] })
      } else if (pending.type === 'resend') {
        const data = await apiFetch<Invitation>(`/invitations/${pending.invitation.id}/resend`, { method: 'POST' })
        const local = data.developmentLink ? ` Local link: ${data.developmentLink}` : ''
        toast.push(`${data.deliveryMessage ?? 'Invitation resent'}${local}`)
        queryClient.invalidateQueries({ queryKey: ['invitations'] })
      } else if (pending.type === 'role') {
        await apiFetch(`/members/${pending.member.membershipId}`, {
          method: 'PATCH',
          body: JSON.stringify({ role: pending.role }),
        })
        toast.push('Member role updated')
        queryClient.invalidateQueries({ queryKey: ['members'] })
      } else {
        await apiFetch(`/members/${pending.member.membershipId}`, {
          method: 'PATCH',
          body: JSON.stringify({ status: pending.type === 'deactivate' ? 'DEACTIVATED' : 'ACTIVE' }),
        })
        toast.push(pending.type === 'deactivate' ? 'Member deactivated' : 'Member activated')
        queryClient.invalidateQueries({ queryKey: ['members'] })
        queryClient.invalidateQueries({ queryKey: ['overview'] })
      }
      setPending(null)
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unable to complete this action'
      setActionError(message)
      toast.push(message, 'error')
    } finally {
      setBusy(false)
    }
  }

  const totalPages = members.data?.meta?.totalPages ?? 0

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold">People</h1>
      {canManage && (
        <Card>
          <h2 className="text-lg font-semibold">Invite a team member</h2>
          <p className="mt-2 text-sm text-slate-600">
            Invitations are emailed only when SMTP is configured. Local development writes them to the mail outbox and does not send email.
          </p>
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
                {availableRoles().map((item) => <option key={item} value={item}>{item.replaceAll('_', ' ')}</option>)}
              </select>
            </div>
            <div className="flex items-end">
              <Button type="submit" disabled={invite.isPending}>{invite.isPending ? 'Sending…' : 'Send invitation'}</Button>
            </div>
          </form>
        </Card>
      )}
      <Card>
        <div className="flex flex-col gap-3 md:flex-row md:items-end md:justify-between">
          <h2 className="text-lg font-semibold">Members</h2>
          <div className="w-full md:max-w-xs">
            <Label htmlFor="member-search">Search by name or email</Label>
            <Input
              id="member-search"
              value={search}
              onChange={(event) => {
                setSearch(event.target.value)
                setPage(0)
              }}
              placeholder="Search people"
            />
          </div>
        </div>
        {actionError && <p className="mt-3 text-sm text-red-600">{actionError}</p>}
        {members.isLoading && <p className="mt-3 text-sm text-slate-500">Loading members…</p>}
        {members.isError && <p className="mt-3 text-sm text-red-600">Unable to load members. Refresh the page to try again.</p>}
        {members.data?.data.length === 0 && <p className="mt-3 text-sm text-slate-500">No members found for this company.</p>}
        <div className="mt-4 space-y-3 md:hidden">
          {members.data?.data.map((member) => (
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
                    disabled={roleLocked(member)}
                    onChange={(e) => setPending({ type: 'role', member, role: e.target.value as RoleCode })}
                  >
                    {availableRoles(member).map((item) => <option key={item} value={item}>{item.replaceAll('_', ' ')}</option>)}
                  </select>
                  {member.userId !== user?.id && !member.lastActiveOwner && (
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
                  {roleLocked(member) && (
                    <p className="w-full text-sm text-slate-600">The last active owner cannot be demoted or deactivated.</p>
                  )}
                  {member.userId === user?.id && (
                    <p className="w-full text-sm text-slate-600">You cannot deactivate your own membership.</p>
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
              {members.data?.data.map((member) => (
                <tr key={member.membershipId} className="border-b border-slate-100">
                  <td className="py-3 pr-4">{member.fullName}</td>
                  <td className="py-3 pr-4">{member.email}</td>
                  <td className="py-3 pr-4">
                    {canManage ? (
                      <select
                        aria-label={`Role for ${member.fullName}`}
                        className="rounded-md border border-slate-200 px-2 py-1"
                        value={member.role}
                        disabled={roleLocked(member)}
                        onChange={(e) => setPending({ type: 'role', member, role: e.target.value as RoleCode })}
                      >
                        {availableRoles(member).map((item) => <option key={item} value={item}>{item.replaceAll('_', ' ')}</option>)}
                      </select>
                    ) : member.role.replaceAll('_', ' ')}
                  </td>
                  <td className="py-3 pr-4">{member.status}</td>
                  {canManage && (
                    <td className="py-3">
                      {member.userId !== user?.id && !member.lastActiveOwner ? (
                        <Button
                          variant="secondary"
                          onClick={() => setPending({
                            type: member.status === 'ACTIVE' ? 'deactivate' : 'activate',
                            member,
                          })}
                        >
                          {member.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                        </Button>
                      ) : (
                        <span className="text-slate-500">
                          {member.userId === user?.id
                            ? 'You cannot deactivate yourself'
                            : 'Last owner is protected'}
                        </span>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {totalPages > 1 && (
          <div className="mt-4 flex items-center justify-between text-sm">
            <Button variant="secondary" disabled={page === 0} onClick={() => setPage((current) => Math.max(0, current - 1))}>Previous</Button>
            <span>Page {page + 1} of {totalPages}</span>
            <Button variant="secondary" disabled={page + 1 >= totalPages} onClick={() => setPage((current) => current + 1)}>Next</Button>
          </div>
        )}
      </Card>
      {canManage && (
        <Card>
          <h2 className="text-lg font-semibold">Invitations</h2>
          {invitations.isLoading && <p className="mt-3 text-sm text-slate-500">Loading invitations…</p>}
          {invitations.isError && <p className="mt-3 text-sm text-red-600">Unable to load invitations.</p>}
          <ul className="mt-3 space-y-3 text-sm">
            {invitations.data?.length === 0 && <li className="text-slate-500">No invitations yet. Send one to add a teammate.</li>}
            {invitations.data?.map((invitation) => {
              const expired = invitation.status === 'EXPIRED' || (invitation.status === 'PENDING' && new Date(invitation.expiresAt).getTime() <= Date.now())
              return (
                <li key={invitation.id} className="rounded-xl border border-slate-100 p-3">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <p className="font-medium">{invitation.email}</p>
                      <p className="text-slate-600">{invitation.role.replaceAll('_', ' ')} · {expired ? 'EXPIRED' : invitation.status}</p>
                      <p className="mt-1 text-slate-500">Invited by {invitation.invitedByName}</p>
                      <p className="text-slate-500">Created {formatDate(invitation.createdAt)}</p>
                      <p className="text-slate-500">Expires {formatDate(invitation.expiresAt)}</p>
                      <p className="text-slate-500">{invitation.deliveryMessage}</p>
                      {expired && <p className="mt-1 font-medium text-amber-700">This invitation has expired. Resend it to create a new link.</p>}
                    </div>
                    <div className="flex flex-wrap gap-2">
                      {(invitation.status === 'PENDING' || invitation.status === 'EXPIRED' || expired) && invitation.status !== 'ACCEPTED' && invitation.status !== 'REVOKED' && (
                        <Button variant="secondary" onClick={() => setPending({ type: 'resend', invitation })}>Resend</Button>
                      )}
                      {invitation.status === 'PENDING' && !expired && (
                        <Button variant="secondary" onClick={() => setPending({ type: 'revoke', invitation })}>Revoke</Button>
                      )}
                    </div>
                  </div>
                </li>
              )
            })}
          </ul>
        </Card>
      )}
      <ConfirmDialog
        open={pending !== null}
        title={
          pending?.type === 'revoke'
            ? 'Revoke invitation?'
            : pending?.type === 'resend'
              ? 'Resend invitation?'
              : pending?.type === 'role'
                ? 'Change member role?'
                : pending?.type === 'deactivate'
                  ? 'Deactivate member?'
                  : 'Activate member?'
        }
        description={
          pending?.type === 'revoke'
            ? `This invitation for ${pending.invitation.email} will no longer be usable.`
            : pending?.type === 'resend'
              ? `A new invitation link will be created for ${pending.invitation.email}. The previous link will stop working.`
              : pending?.type === 'role'
                ? `${pending.member.fullName} will change from ${pending.member.role.replaceAll('_', ' ')} to ${pending.role.replaceAll('_', ' ')}.`
                : pending?.type === 'deactivate'
                  ? `${pending.member.fullName} will lose access to this company. Historical records are preserved and the person can be reactivated later.`
                  : pending
                    ? `${pending.member.fullName} will regain access to this company.`
                    : ''
        }
        confirmLabel={
          pending?.type === 'revoke'
            ? 'Revoke invitation'
            : pending?.type === 'resend'
              ? 'Resend invitation'
              : pending?.type === 'role'
                ? 'Change role'
                : pending?.type === 'deactivate'
                  ? 'Deactivate'
                  : 'Activate'
        }
        tone={pending?.type === 'activate' || pending?.type === 'resend' || pending?.type === 'role' ? 'primary' : 'danger'}
        busy={busy}
        onCancel={() => setPending(null)}
        onConfirm={confirmPending}
      />
    </div>
  )
}
