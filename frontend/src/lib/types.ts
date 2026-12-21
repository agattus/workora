export type RoleCode =
  | 'OWNER'
  | 'ADMIN'
  | 'ACCOUNTANT'
  | 'PROJECT_MANAGER'
  | 'SITE_SUPERVISOR'
  | 'INVENTORY_MANAGER'
  | 'EMPLOYEE'

export type MembershipStatus = 'ACTIVE' | 'DEACTIVATED'
export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED'

export interface ApiError {
  code: string
  message: string
  fields?: { field: string; message: string }[]
}

export interface ApiResponse<T> {
  success: boolean
  data: T
  error: ApiError | null
  meta?: { page: number; size: number; totalElements: number; totalPages: number } | null
}

export interface MembershipSummary {
  tenantId: string
  tenantName: string
  role: RoleCode
  status: string
}

export interface SessionUser {
  id: string
  email: string
  fullName: string
  tenantId: string
  tenantName: string
  membershipId: string
  role: RoleCode
  permissions: string[]
  memberships: MembershipSummary[]
}

export interface TokenResponse {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
  user: SessionUser
}

export interface Company {
  id: string
  tenantId: string
  legalName: string
  displayName: string
  hasLogo: boolean
  addressLine1: string | null
  addressLine2: string | null
  city: string | null
  state: string | null
  postalCode: string | null
  country: string | null
  phone: string | null
  email: string | null
  website: string | null
  taxRegistrationNumber: string | null
  businessType: string | null
  financialYearStartMonth: number
  currency: string
  dateFormat: string
  language: string
  timezone: string
  settings: Record<string, unknown>
  updatedAt: string
  version: number
}

export interface Member {
  membershipId: string
  userId: string
  email: string
  fullName: string
  phone: string | null
  role: RoleCode
  status: MembershipStatus
  createdAt: string
  lastActiveOwner: boolean
}

export interface Invitation {
  id: string
  email: string
  role: RoleCode
  status: InvitationStatus
  expiresAt: string
  createdAt: string
  invitedByName: string
  deliveryStatus: string
  deliveryMessage: string | null
  developmentLink: string | null
}

export interface IncompleteField {
  key: string
  label: string
}

export interface OnboardingItem {
  id: string
  title: string
  description: string
  complete: boolean
  href: string
}

export interface RecentActivity {
  id: string
  action: string
  summary: string
  actorName: string
  resourceType: string | null
  createdAt: string
}

export interface Overview {
  companyName: string
  activeMembers: number
  pendingInvitations: number
  profileCompletenessPercent: number
  companyProfileComplete: boolean
  incompleteFields: IncompleteField[]
  onboarding: OnboardingItem[]
  recentActivity: RecentActivity[]
}

export interface AuditLog {
  id: string
  actorUserId: string | null
  action: string
  resourceType: string | null
  resourceId: string | null
  details: Record<string, unknown> | null
  createdAt: string
}

export interface SearchHit {
  type: string
  id: string
  title: string
  subtitle: string
}
