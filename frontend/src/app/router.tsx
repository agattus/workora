import { Navigate, createBrowserRouter } from 'react-router-dom'
import { InvitePage } from '../features/auth/InvitePage'
import { LoginPage } from '../features/auth/LoginPage'
import { ResetConfirmPage, ResetRequestPage } from '../features/auth/ResetPasswordPages'
import { SetupPage } from '../features/auth/SetupPage'
import { ClientsPage } from '../features/clients/ClientsPage'
import { ContractDetailPage } from '../features/contracts/ContractDetailPage'
import { ContractsPage } from '../features/contracts/ContractsPage'
import { DocumentsPage } from '../features/documents/DocumentsPage'
import { CompanySettingsPage } from '../features/company/CompanySettingsPage'
import { ProjectDetailPage } from '../features/projects/ProjectDetailPage'
import { AttendancePage } from '../features/attendance/AttendancePage'
import { AttendanceSheetPage } from '../features/attendance/AttendanceSheetPage'
import { DailyReportDetailPage } from '../features/reports/DailyReportDetailPage'
import { DailyReportsPage } from '../features/reports/DailyReportsPage'
import { SiteDetailPage } from '../features/sites/SiteDetailPage'
import { SitesPage } from '../features/sites/SitesPage'
import { ProjectsPage } from '../features/projects/ProjectsPage'
import { OverviewPage } from '../features/overview/OverviewPage'
import { AuditPage } from '../features/settings/AuditPage'
import { SettingsLayout } from '../features/settings/SettingsLayout'
import { AppShell } from '../features/shell/AppShell'
import { laterPhaseCopy } from '../features/shell/nav'
import { UnavailablePage } from '../features/shell/UnavailablePage'
import { UsersSettingsPage } from '../features/users/UsersSettingsPage'
import { TenderDetailPage } from '../features/tenders/TenderDetailPage'
import { TendersPage } from '../features/tenders/TendersPage'
import { WorkerDetailPage } from '../features/workforce/WorkerDetailPage'
import { WorkforcePage } from '../features/workforce/WorkforcePage'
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
          { path: 'clients', element: <ClientsPage /> },
          { path: 'projects', element: <ProjectsPage /> },
          { path: 'projects/:projectId', element: <ProjectDetailPage /> },
          { path: 'contracts', element: <ContractsPage /> },
          { path: 'contracts/:contractId', element: <ContractDetailPage /> },
          { path: 'tenders', element: <TendersPage /> },
          { path: 'tenders/:tenderId', element: <TenderDetailPage /> },
          { path: 'sites', element: <SitesPage /> },
          { path: 'sites/:siteId', element: <SiteDetailPage /> },
          { path: 'daily-reports', element: <DailyReportsPage /> },
          { path: 'daily-reports/:reportId', element: <DailyReportDetailPage /> },
          { path: 'attendance', element: <AttendancePage /> },
          { path: 'attendance/:attendanceId', element: <AttendanceSheetPage /> },
          { path: 'workforce', element: <WorkforcePage /> },
          { path: 'workforce/:workerId', element: <WorkerDetailPage /> },
          { path: 'documents', element: <DocumentsPage /> },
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
