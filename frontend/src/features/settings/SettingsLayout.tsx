import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../../lib/auth'
import { cn } from '../../lib/utils'
import { settingsNav } from '../shell/nav'

export function SettingsLayout() {
  const { hasPermission } = useAuth()
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap gap-2">
        {settingsNav.filter((item) => hasPermission(item.permission)).map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            className={({ isActive }) => cn('rounded-full px-3 py-1.5 text-sm', isActive ? 'bg-brand-blue text-white' : 'bg-white text-slate-600')}
          >
            {item.label}
          </NavLink>
        ))}
      </div>
      <Outlet />
    </div>
  )
}
