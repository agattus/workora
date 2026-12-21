import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { useToast } from '../../components/Toast'
import { apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Invitation, Member, RoleCode } from '../../lib/types'

const roles: RoleCode[] = ['OWNER', 'ADMIN', 'ACCOUNTANT', 'PROJECT_MANAGER', 'SITE_SUPERVISOR', 'INVENTORY_MANAGER', 'EMPLOYEE']

export function UsersSettingsPage() {
  const { hasPermission, user } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<RoleCode>('EMPLOYEE')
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
    } catch (error) {
      toast.push(error instanceof Error ? error.message : 'Unable to update member', 'error')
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
              <Button type="submit" disabled={invite.isPending}>Send invitation</Button>
            </div>
          </form>
        </Card>
      )}
      <Card>
        <h2 className="text-lg font-semibold">Members</h2>
        <div className="mt-4 overflow-x-auto">
          <table className="min-w-full text-left text-sm">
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
                          onClick={() => updateMember(member.membershipId, { status: member.status === 'ACTIVE' ? 'DEACTIVATED' : 'ACTIVE' })}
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
          <ul className="mt-3 space-y-2 text-sm">
            {invitations.data?.length === 0 && <li className="text-slate-500">No invitations yet.</li>}
            {invitations.data?.map((invitation) => (
              <li key={invitation.id} className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 py-2">
                <span>{invitation.email} · {invitation.role} · {invitation.status}</span>
                {invitation.status === 'PENDING' && (
                  <Button
                    variant="secondary"
                    onClick={async () => {
                      await apiFetch(`/invitations/${invitation.id}/revoke`, { method: 'POST' })
                      queryClient.invalidateQueries({ queryKey: ['invitations'] })
                    }}
                  >
                    Revoke
                  </Button>
                )}
              </li>
            ))}
          </ul>
        </Card>
      )}
    </div>
  )
}
