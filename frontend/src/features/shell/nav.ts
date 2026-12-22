import {
  Briefcase,
  Building2,
  ClipboardCheck,
  ClipboardList,
  Contact,
  FileSearch,
  FileSignature,
  FileText,
  FolderKanban,
  LayoutDashboard,
  NotebookPen,
  Package,
  Receipt,
  Settings,
  ShoppingCart,
  Sparkles,
  Users,
  Wallet,
  type LucideIcon,
} from 'lucide-react'

export interface NavItem {
  to: string
  label: string
  icon: LucideIcon
  permission?: string
  comingSoon?: boolean
}

export const primaryNav: NavItem[] = [
  { to: '/app/overview', label: 'Overview', icon: LayoutDashboard },
  { to: '/app/clients', label: 'Clients', icon: Contact, permission: 'projects:read' },
  { to: '/app/projects', label: 'Projects', icon: FolderKanban, permission: 'projects:read' },
  { to: '/app/contracts', label: 'Contracts', icon: FileSignature, permission: 'contracts:read' },
  { to: '/app/tenders', label: 'Tenders', icon: FileSearch, permission: 'tenders:read' },
  { to: '/app/workforce', label: 'Workforce', icon: Users, permission: 'workforce:read' },
  { to: '/app/sites', label: 'Sites', icon: ClipboardList, permission: 'sites:read' },
  { to: '/app/daily-reports', label: 'Daily reports', icon: NotebookPen, permission: 'reports:read' },
  { to: '/app/attendance', label: 'Attendance', icon: ClipboardCheck, permission: 'attendance:read' },
  { to: '/app/inventory', label: 'Inventory', icon: Package, comingSoon: true },
  { to: '/app/procurement', label: 'Procurement', icon: ShoppingCart, comingSoon: true },
  { to: '/app/finance', label: 'Finance', icon: Wallet, comingSoon: true },
  { to: '/app/billing', label: 'Billing', icon: Receipt, comingSoon: true },
  { to: '/app/documents', label: 'Documents', icon: FileText, permission: 'documents:read' },
  { to: '/app/reports', label: 'Reports', icon: Briefcase, comingSoon: true },
  { to: '/app/ai', label: 'Workora AI', icon: Sparkles, comingSoon: true },
  { to: '/app/settings/company', label: 'Settings', icon: Settings, permission: 'company:read' },
]

export const laterPhaseCopy: Record<string, { title: string; phase: string }> = {
  inventory: { title: 'Inventory', phase: 'Phase 2' },
  procurement: { title: 'Procurement', phase: 'Phase 2' },
  finance: { title: 'Finance', phase: 'Phase 3' },
  billing: { title: 'Billing', phase: 'Phase 3' },
  reports: { title: 'Reports', phase: 'Phase 4' },
  ai: { title: 'Workora AI', phase: 'Phase 5' },
}

export const settingsNav = [
  { to: '/app/settings/company', label: 'Company', icon: Building2, permission: 'company:read' },
  { to: '/app/settings/users', label: 'People', icon: Users, permission: 'members:read' },
  { to: '/app/settings/audit', label: 'Audit log', icon: ClipboardList, permission: 'audit:read' },
]
