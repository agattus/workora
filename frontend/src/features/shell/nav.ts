import {
  Briefcase,
  Building2,
  ClipboardList,
  FileText,
  FolderKanban,
  LayoutDashboard,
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
}

export const primaryNav: NavItem[] = [
  { to: '/app/overview', label: 'Overview', icon: LayoutDashboard },
  { to: '/app/projects', label: 'Projects', icon: FolderKanban },
  { to: '/app/workforce', label: 'Workforce', icon: Users },
  { to: '/app/sites', label: 'Site Operations', icon: ClipboardList },
  { to: '/app/inventory', label: 'Inventory', icon: Package },
  { to: '/app/procurement', label: 'Procurement', icon: ShoppingCart },
  { to: '/app/finance', label: 'Finance', icon: Wallet },
  { to: '/app/billing', label: 'Billing', icon: Receipt },
  { to: '/app/documents', label: 'Documents', icon: FileText },
  { to: '/app/reports', label: 'Reports', icon: Briefcase },
  { to: '/app/ai', label: 'Workora AI', icon: Sparkles },
  { to: '/app/settings/company', label: 'Settings', icon: Settings, permission: 'company:read' },
]

export const laterPhaseCopy: Record<string, { title: string; phase: string }> = {
  projects: { title: 'Projects', phase: 'Phase 1' },
  workforce: { title: 'Workforce', phase: 'Phase 1' },
  sites: { title: 'Site Operations', phase: 'Phase 1' },
  inventory: { title: 'Inventory', phase: 'Phase 2' },
  procurement: { title: 'Procurement', phase: 'Phase 2' },
  finance: { title: 'Finance', phase: 'Phase 3' },
  billing: { title: 'Billing', phase: 'Phase 3' },
  documents: { title: 'Documents', phase: 'Phase 4' },
  reports: { title: 'Reports', phase: 'Phase 4' },
  ai: { title: 'Workora AI', phase: 'Phase 5' },
}

export const settingsNav = [
  { to: '/app/settings/company', label: 'Company', icon: Building2, permission: 'company:read' },
  { to: '/app/settings/users', label: 'People', icon: Users, permission: 'members:read' },
  { to: '/app/settings/audit', label: 'Audit log', icon: ClipboardList, permission: 'audit:read' },
]
