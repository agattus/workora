import { useQuery } from '@tanstack/react-query'
import { LogOut, Menu, Search, X } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import { apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { SearchHit } from '../../lib/types'
import { cn } from '../../lib/utils'
import { primaryNav, type NavItem } from './nav'

function NavItems({
  items,
  collapsed,
  onNavigate,
}: {
  items: NavItem[]
  collapsed?: boolean
  onNavigate?: () => void
}) {
  return (
    <>
      {items.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          onClick={onNavigate}
          title={collapsed ? item.label : undefined}
          className={({ isActive }) =>
            cn(
              'flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-white/80 hover:bg-white/10',
              isActive && 'bg-white/15 text-white',
            )
          }
        >
          <item.icon className="h-4 w-4 shrink-0" />
          {!collapsed && (
            <span className="flex min-w-0 flex-1 items-center gap-2">
              <span className="min-w-0 truncate">{item.label}</span>
              {item.comingSoon && (
                <span className="ml-auto shrink-0 whitespace-nowrap rounded-full bg-white/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-white/80">
                  Coming Soon
                </span>
              )}
            </span>
          )}
        </NavLink>
      ))}
    </>
  )
}

export function AppShell() {
  const { user, logout, hasPermission } = useAuth()
  const navigate = useNavigate()
  const [collapsed, setCollapsed] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [query, setQuery] = useState('')
  const canSearchPeople = hasPermission('members:read')
  const trimmedQuery = query.trim()
  const search = useQuery({
    queryKey: ['search', trimmedQuery],
    queryFn: () => apiFetch<SearchHit[]>(`/search?q=${encodeURIComponent(trimmedQuery)}`),
    enabled: canSearchPeople && trimmedQuery.length >= 2,
  })

  const items = useMemo(
    () => primaryNav.filter((item) => !item.permission || hasPermission(item.permission)),
    [hasPermission],
  )

  useEffect(() => {
    const media = window.matchMedia('(min-width: 768px) and (max-width: 1023px)')
    const applyTablet = () => {
      if (media.matches) setCollapsed(true)
    }
    applyTablet()
    media.addEventListener('change', applyTablet)
    return () => media.removeEventListener('change', applyTablet)
  }, [])

  useEffect(() => {
    if (!mobileOpen) return
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') setMobileOpen(false)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [mobileOpen])

  return (
    <div className="min-h-screen bg-brand-canvas">
      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-30 hidden flex-col bg-brand-indigo text-white transition-all md:flex',
          collapsed ? 'w-20' : 'w-72',
        )}
      >
        <div className="flex items-center gap-3 px-4 py-5">
          <img src="/workora-icon.svg" alt="" className="h-9 w-9" />
          {!collapsed && <span className="text-lg font-semibold">Workora</span>}
        </div>
        <nav className="flex-1 space-y-1 overflow-y-auto px-2" aria-label="Primary">
          <NavItems items={items} collapsed={collapsed} />
        </nav>
        <button
          className="m-3 rounded-lg px-3 py-2 text-left text-sm text-white/70 hover:bg-white/10"
          onClick={() => setCollapsed((value) => !value)}
        >
          {collapsed ? 'Expand' : 'Collapse'}
        </button>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 bg-black/40 md:hidden" onClick={() => setMobileOpen(false)}>
          <div
            className="flex h-full w-72 max-w-[85vw] flex-col bg-brand-indigo p-4 text-white"
            role="dialog"
            aria-modal="true"
            aria-label="Navigation"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="mb-4 flex items-center justify-between">
              <span className="font-semibold">Workora</span>
              <button onClick={() => setMobileOpen(false)} aria-label="Close navigation">
                <X className="h-5 w-5" />
              </button>
            </div>
            <nav className="space-y-1 overflow-y-auto" aria-label="Primary">
              <NavItems items={items} onNavigate={() => setMobileOpen(false)} />
            </nav>
          </div>
        </div>
      )}

      <div className={cn('md:pl-20', !collapsed && 'lg:pl-72')}>
        <header className="sticky top-0 z-20 flex items-center gap-3 border-b border-slate-200 bg-white/90 px-4 py-3 backdrop-blur">
          <button className="md:hidden" onClick={() => setMobileOpen(true)} aria-label="Open navigation" aria-expanded={mobileOpen}>
            <Menu className="h-5 w-5" />
          </button>
          {canSearchPeople ? (
            <div className="relative max-w-md flex-1">
              <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
              <Input
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                placeholder="Search people"
                className="pl-9"
                aria-label="Search people"
                aria-describedby="search-scope"
              />
              <p id="search-scope" className="sr-only">Search is limited to people in this company.</p>
              {trimmedQuery.length > 0 && (
                <div className="absolute mt-1 w-full rounded-lg border border-slate-200 bg-white p-2 shadow-card" role="listbox" aria-label="People search results">
                  <p className="px-2 pb-1 text-[11px] font-medium uppercase tracking-wide text-slate-400">People in this company</p>
                  {trimmedQuery.length < 2 && (
                    <p className="px-2 py-1 text-sm text-slate-500">Type at least 2 characters to search people.</p>
                  )}
                  {trimmedQuery.length >= 2 && search.isLoading && (
                    <p className="px-2 py-1 text-sm text-slate-500">Searching people…</p>
                  )}
                  {trimmedQuery.length >= 2 && search.isError && (
                    <p className="px-2 py-1 text-sm text-red-600">Unable to search people. Try again.</p>
                  )}
                  {trimmedQuery.length >= 2 && search.data?.length === 0 && (
                    <p className="px-2 py-1 text-sm text-slate-500">No people found for “{trimmedQuery}”.</p>
                  )}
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
          ) : (
            <div className="flex-1" />
          )}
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
        <main className="p-4 md:p-6">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
