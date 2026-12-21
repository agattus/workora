import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, Circle } from 'lucide-react'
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
    return (
      <div className="space-y-4" aria-busy="true" aria-live="polite">
        <div className="h-16 animate-pulse rounded-2xl bg-white" />
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
          <div className="h-28 animate-pulse rounded-2xl bg-white" />
          <div className="h-28 animate-pulse rounded-2xl bg-white" />
          <div className="h-28 animate-pulse rounded-2xl bg-white" />
          <div className="h-28 animate-pulse rounded-2xl bg-white" />
        </div>
        <p className="text-sm text-slate-500">Loading company overview…</p>
      </div>
    )
  }
  if (overview.error || !overview.data) {
    return (
      <Card>
        <p className="font-medium">Unable to load the overview.</p>
        <p className="mt-1 text-sm text-slate-600">Refresh the page to try again. Metrics are loaded from the company API.</p>
      </Card>
    )
  }

  const data = overview.data
  const completedCount = data.onboarding.filter((item) => item.complete).length

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <p className="text-sm text-slate-500">Overview</p>
          <h1 className="text-2xl font-semibold">{data.companyName}</h1>
          <p className="mt-1 max-w-2xl text-sm text-slate-600">
            Welcome back, {user?.fullName}. These figures come from your saved company, people, invitations, and activity records.
          </p>
        </div>
        <p className="text-sm text-slate-500">
          Onboarding {completedCount} of {data.onboarding.length} complete
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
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
          <div className="mt-3 h-2 overflow-hidden rounded-full bg-slate-100" aria-hidden="true">
            <div className="h-full rounded-full bg-brand-blue" style={{ width: `${data.profileCompletenessPercent}%` }} />
          </div>
        </Card>
        <Card>
          <p className="text-sm text-slate-500">Incomplete profile fields</p>
          <p className="mt-2 text-3xl font-semibold">{data.incompleteFields.length}</p>
        </Card>
      </div>

      <div className="grid gap-4 xl:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)]">
        <div className="space-y-4">
          <Card>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-lg font-semibold">Onboarding checklist</h2>
              <span className="text-sm text-slate-500">{completedCount}/{data.onboarding.length}</span>
            </div>
            <ul className="mt-4 space-y-3">
              {data.onboarding.map((item) => (
                <li key={item.id}>
                  <Link
                    to={item.href}
                    className="flex items-start gap-3 rounded-xl border border-slate-100 px-3 py-3 hover:border-brand-blue/30 hover:bg-slate-50"
                  >
                    {item.complete ? (
                      <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-brand-success" aria-hidden="true" />
                    ) : (
                      <Circle className="mt-0.5 h-5 w-5 shrink-0 text-slate-400" aria-hidden="true" />
                    )}
                    <span>
                      <span className="block text-sm font-medium text-brand-text">{item.title}</span>
                      <span className="mt-1 block text-sm text-slate-600">{item.description}</span>
                      <span className="mt-1 block text-xs font-medium text-brand-blue">
                        {item.complete ? 'Review saved details' : 'Continue setup'}
                      </span>
                    </span>
                    <span className="sr-only">{item.complete ? 'Complete' : 'Incomplete'}</span>
                  </Link>
                </li>
              ))}
            </ul>
          </Card>

          <Card>
            <h2 className="text-lg font-semibold">Company profile gaps</h2>
            {data.incompleteFields.length === 0 ? (
              <p className="mt-3 text-sm text-slate-600">Every tracked company profile field is saved.</p>
            ) : (
              <>
                <p className="mt-2 text-sm text-slate-600">
                  Completion is calculated from the company record. These fields are still empty:
                </p>
                <ul className="mt-3 grid gap-2 sm:grid-cols-2">
                  {data.incompleteFields.map((field) => (
                    <li key={field.key}>
                      {hasPermission('company:write') ? (
                        <Link className="text-sm font-medium text-brand-blue" to="/app/settings/company">
                          {field.label}
                        </Link>
                      ) : (
                        <span className="text-sm text-slate-700">{field.label}</span>
                      )}
                    </li>
                  ))}
                </ul>
              </>
            )}
          </Card>
        </div>

        <Card className="h-fit">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-lg font-semibold">Recent activity</h2>
            {hasPermission('audit:read') && (
              <Link className="text-sm font-medium text-brand-blue" to="/app/settings/audit">View audit log</Link>
            )}
          </div>
          {data.recentActivity.length === 0 ? (
            <div className="mt-4 rounded-xl bg-slate-50 px-4 py-6 text-sm text-slate-600">
              <p className="font-medium text-brand-text">No activity recorded yet</p>
              <p className="mt-1">Company updates, invitations, and sign-ins will appear here after they are saved.</p>
            </div>
          ) : (
            <ul className="mt-4 space-y-3">
              {data.recentActivity.map((item) => (
                <li key={item.id} className="border-b border-slate-100 pb-3 last:border-0 last:pb-0">
                  <p className="text-sm font-medium text-brand-text">{item.summary}</p>
                  <p className="mt-1 text-xs text-slate-500">
                    {item.actorName} · {new Date(item.createdAt).toLocaleString()}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  )
}
