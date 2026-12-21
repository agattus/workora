import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Card } from '../../components/ui/card'
import { apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Overview } from '../../lib/types'

export function OverviewPage() {
  const { user, hasPermission } = useAuth()
  const overview = useQuery({
    queryKey: ['overview'],
    queryFn: () => apiFetch<Overview>('/overview'),
  })

  if (overview.isLoading) {
    return <div className="h-40 animate-pulse rounded-2xl bg-white" />
  }
  if (overview.error || !overview.data) {
    return <Card>Unable to load the overview. Refresh the page to try again.</Card>
  }

  const data = overview.data
  return (
    <div className="space-y-6">
      <div>
        <p className="text-sm text-slate-500">Overview</p>
        <h1 className="text-2xl font-semibold">{data.companyName}</h1>
        <p className="mt-1 text-sm text-slate-600">Welcome back, {user?.fullName}. This command center will fill in as later modules come online.</p>
      </div>
      <div className="grid gap-4 md:grid-cols-3">
        <Card>
          <p className="text-sm text-slate-500">Active people</p>
          <p className="mt-2 text-3xl font-semibold">{data.activeMembers}</p>
        </Card>
        <Card>
          <p className="text-sm text-slate-500">Pending invitations</p>
          <p className="mt-2 text-3xl font-semibold">{data.pendingInvitations}</p>
        </Card>
        <Card>
          <p className="text-sm text-slate-500">Company profile</p>
          <p className="mt-2 text-3xl font-semibold">{data.profileCompletenessPercent}%</p>
        </Card>
      </div>
      <Card>
        <h2 className="text-lg font-semibold">Getting started</h2>
        <ul className="mt-3 space-y-2 text-sm text-slate-600">
          <li>{data.companyProfileComplete ? 'Company profile is complete.' : 'Complete the company profile so documents and billing can use the right legal details later.'}</li>
          <li>Invite the people who will run operations with you.</li>
          <li>Projects, workforce, inventory, and finance are scheduled for later phases and are not available yet.</li>
        </ul>
        <div className="mt-4 flex flex-wrap gap-3">
          {hasPermission('company:write') && <Link className="text-sm font-medium text-brand-blue" to="/app/settings/company">Open company settings</Link>}
          {hasPermission('members:manage') && <Link className="text-sm font-medium text-brand-blue" to="/app/settings/users">Manage people</Link>}
        </div>
      </Card>
    </div>
  )
}
