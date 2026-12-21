import { Navigate, createBrowserRouter } from 'react-router-dom'
import { InvitePage } from '../features/auth/InvitePage'
import { LoginPage } from '../features/auth/LoginPage'
import { ResetConfirmPage, ResetRequestPage } from '../features/auth/ResetPasswordPages'
import { SetupPage } from '../features/auth/SetupPage'
import { CompanySettingsPage } from '../features/company/CompanySettingsPage'
import { OverviewPage } from '../features/overview/OverviewPage'
import { AuditPage } from '../features/settings/AuditPage'
import { SettingsLayout } from '../features/settings/SettingsLayout'
import { AppShell } from '../features/shell/AppShell'
import { laterPhaseCopy } from '../features/shell/nav'
import { UnavailablePage } from '../features/shell/UnavailablePage'
import { UsersSettingsPage } from '../features/users/UsersSettingsPage'
import { RequireAuth } from './RequireAuth'

export const router = createBrowserRouter([
  { path: '/', element: <Navigate to="/app/overview" replace /> },
  { path: '/login', element: <LoginPage /> },
  { path: '/setup', element: <SetupPage /> },
  { path: '/invite/:token', element: <InvitePage /> },
  { path: '/reset-password', element: <ResetRequestPage /> },
  { path: '/reset-password/:token', element: <ResetConfirmPage /> },
  {
    path: '/app',
    element: <RequireAuth />,
    children: [
      {
        element: <AppShell />,
        children: [
          { path: 'overview', element: <OverviewPage /> },
          ...Object.entries(laterPhaseCopy).map(([path, copy]) => ({
            path,
            element: <UnavailablePage title={copy.title} phase={copy.phase} />,
          })),
          {
            path: 'settings',
            element: <SettingsLayout />,
            children: [
              { index: true, element: <Navigate to="company" replace /> },
              { path: 'company', element: <CompanySettingsPage /> },
              { path: 'users', element: <UsersSettingsPage /> },
              { path: 'audit', element: <AuditPage /> },
            ],
          },
        ],
      },
    ],
  },
])
