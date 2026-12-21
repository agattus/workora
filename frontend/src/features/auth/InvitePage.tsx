import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { RoleCode } from '../../lib/types'
import { AuthLayout } from './AuthLayout'

interface Preview {
  email: string
  companyName: string
  role: RoleCode
  accountExists: boolean
  expiresAt: string
}

export function InvitePage() {
  const { token = '' } = useParams()
  const { acceptInvite } = useAuth()
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const preview = useQuery({
    queryKey: ['invite', token],
    queryFn: () => apiFetch<Preview>(`/invitations/preview?token=${encodeURIComponent(token)}`),
    enabled: Boolean(token),
  })

  if (preview.isLoading) {
    return <AuthLayout title="Invitation" subtitle="Checking this invitation…"><p className="text-sm text-slate-600">Loading…</p></AuthLayout>
  }
  if (preview.error || !preview.data) {
    return <AuthLayout title="Invitation" subtitle="This invitation is invalid or expired."><p className="text-sm text-red-600">Ask your administrator to send a new invitation.</p></AuthLayout>
  }

  return (
    <AuthLayout title={`Join ${preview.data.companyName}`} subtitle={`You were invited as ${preview.data.role.replaceAll('_', ' ').toLowerCase()}.`}>
      <form
        className="space-y-4"
        onSubmit={async (event) => {
          event.preventDefault()
          try {
            await acceptInvite({
              token,
              fullName: preview.data?.accountExists ? undefined : fullName,
              password: preview.data?.accountExists ? undefined : password,
            })
            navigate('/app/overview')
          } catch (err) {
            setError(err instanceof Error ? err.message : 'Unable to accept invitation')
          }
        }}
      >
        <p className="text-sm text-slate-600">{preview.data.email}</p>
        {!preview.data.accountExists && (
          <>
            <div>
              <Label htmlFor="fullName">Full name</Label>
              <Input id="fullName" value={fullName} onChange={(e) => setFullName(e.target.value)} required />
            </div>
            <div>
              <Label htmlFor="password">Password</Label>
              <Input id="password" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required minLength={10} />
            </div>
          </>
        )}
        {error && <p className="text-sm text-red-600">{error}</p>}
        <Button type="submit" className="w-full">Accept invitation</Button>
      </form>
    </AuthLayout>
  )
}
