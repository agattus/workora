import { useQuery } from '@tanstack/react-query'
import { LogOut, Menu, Search, X } from 'lucide-react'
import { useMemo, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import { apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { cn } from '../../lib/utils'
import { primaryNav } from './nav'

export function AppShell() {
  const { user, logout, hasPermission } = useAuth()
  const navigate = useNavigate()
  const [collapsed, setCollapsed] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [query, setQuery] = useState('')
  const search = useQuery({
    queryKey: ['search', query],
    queryFn: () => apiFetch<{ type: string; id: string; title: string; subtitle: string }[]>(`/search?q=${encodeURIComponent(query)}`),
    enabled: query.trim().length >= 2,
  })

  const items = useMemo(
    () => primaryNav.filter((item) => !item.permission || hasPermission(item.permission)),
    [hasPermission],
  )

  return (
    <div className="min-h-screen bg-brand-canvas">
      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-30 hidden flex-col bg-brand-indigo text-white transition-all md:flex',
          collapsed ? 'w-20' : 'w-64',
        )}
      >
        <div className="flex items-center gap-3 px-4 py-5">
          <img src="/workora-icon.svg" alt="" className="h-9 w-9" />
          {!collapsed && <span className="text-lg font-semibold">Workora</span>}
        </div>
        <nav className="flex-1 space-y-1 px-2">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-white/80 hover:bg-white/10',
                  isActive && 'bg-white/15 text-white',
                )
              }
            >
              <item.icon className="h-4 w-4 shrink-0" />
              {!collapsed && item.label}
            </NavLink>
          ))}
        </nav>
        <button className="m-3 rounded-lg px-3 py-2 text-left text-sm text-white/70 hover:bg-white/10" onClick={() => setCollapsed((v) => !v)}>
          {collapsed ? 'Expand' : 'Collapse'}
        </button>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 bg-black/40 md:hidden" onClick={() => setMobileOpen(false)}>
          <div className="h-full w-72 bg-brand-indigo p-4 text-white" onClick={(e) => e.stopPropagation()}>
            <div className="mb-4 flex items-center justify-between">
              <span className="font-semibold">Workora</span>
              <button onClick={() => setMobileOpen(false)} aria-label="Close navigation"><X className="h-5 w-5" /></button>
            </div>
            <nav className="space-y-1">
              {items.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  onClick={() => setMobileOpen(false)}
                  className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-white/90"
                >
                  <item.icon className="h-4 w-4" />
                  {item.label}
                </NavLink>
              ))}
            </nav>
          </div>
        </div>
      )}

      <div className={cn('md:pl-64', collapsed && 'md:pl-20')}>
        <header className="sticky top-0 z-20 flex items-center gap-3 border-b border-slate-200 bg-white/90 px-4 py-3 backdrop-blur">
          <button className="md:hidden" onClick={() => setMobileOpen(true)} aria-label="Open navigation">
            <Menu className="h-5 w-5" />
          </button>
          <div className="relative max-w-md flex-1">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <Input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search people"
              className="pl-9"
              aria-label="Search people"
            />
            {query.trim().length >= 2 && (
              <div className="absolute mt-1 w-full rounded-lg border border-slate-200 bg-white p-2 shadow-card">
                {search.isLoading && <p className="px-2 py-1 text-sm text-slate-500">Searching…</p>}
                {search.data?.length === 0 && <p className="px-2 py-1 text-sm text-slate-500">No matching people.</p>}
                {search.data?.map((hit) => (
                  <button
                    key={hit.id}
                    className="block w-full rounded-md px-2 py-2 text-left text-sm hover:bg-slate-50"
                    onClick={() => {
                      setQuery('')
                      navigate('/app/settings/users')
                    }}
                  >
                    <div className="font-medium">{hit.title}</div>
                    <div className="text-slate-500">{hit.subtitle}</div>
                  </button>
                ))}
              </div>
            )}
          </div>
          <div className="ml-auto flex items-center gap-3">
            <div className="hidden text-right sm:block">
              <div className="text-sm font-medium">{user?.fullName}</div>
              <div className="text-xs text-slate-500">{user?.tenantName} · {user?.role.replaceAll('_', ' ')}</div>
            </div>
            <Button
              variant="secondary"
              onClick={async () => {
                await logout()
                navigate('/login')
              }}
            >
              <LogOut className="h-4 w-4" />
              <span className="hidden sm:inline">Log out</span>
            </Button>
          </div>
        </header>
        <main className="p-4 pb-36 md:p-6 md:pb-6">
          <Outlet />
        </main>
      </div>

      <nav className="fixed inset-x-0 bottom-0 z-20 grid grid-cols-4 border-t border-slate-200 bg-white md:hidden">
        {items.slice(0, 4).map((item) => (
          <NavLink key={item.to} to={item.to} className="flex flex-col items-center gap-1 py-2 text-[11px] text-slate-600">
            <item.icon className="h-4 w-4" />
            {item.label}
          </NavLink>
        ))}
      </nav>
    </div>
  )
}
