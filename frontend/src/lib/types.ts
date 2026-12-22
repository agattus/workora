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

export interface ClientRecord {
  id: string
  displayName: string
  contactName: string | null
  email: string | null
  phone: string | null
  billingLine1: string | null
  billingLine2: string | null
  billingCity: string | null
  billingState: string | null
  billingPostalCode: string | null
  billingCountry: string | null
  status: 'ACTIVE' | 'INACTIVE'
  updatedAt: string
  version: number
}

export interface ProjectRecord {
  id: string
  projectNumber: string
  name: string
  description: string | null
  clientId: string
  clientName: string
  status: string
  managerMembershipId: string
  managerName: string
  plannedStartDate: string | null
  plannedCompletionDate: string | null
  updatedAt: string
  version: number
}

export interface ProjectMemberRecord {
  id: string
  membershipId: string
  fullName: string
  email: string
  assignment: string
  primary: boolean
}

export interface ContractRecord {
  id: string
  projectId: string
  projectNumber: string
  projectName: string
  contractNumber: string
  revisionNumber: number
  supersedesContractId: string | null
  contractType: string
  currency: string
  originalValue: string
  revisedValue: string
  awardDate: string | null
  commencementDate: string | null
  completionDate: string | null
  status: string
  updatedAt: string
  version: number
}

export interface DocumentRecord {
  id: string
  originalFilename: string
  contentType: string
  sizeBytes: number
  category: string
  entityType: string
  entityId: string
  uploadedByName: string
  uploadedAt: string
  status: string
  scanStatus: string
  versionNumber: number
  projectId?: string | null
  projectName?: string | null
  projectNumber?: string | null
  relatedName?: string | null
}

export interface DocumentConfig {
  maxBytes: number
  allowedExtensions: string[]
  scanDisclaimer: string
}

export type SiteStatus = 'PLANNED' | 'ACTIVE' | 'ON_HOLD' | 'COMPLETED' | 'CANCELLED'
export type SiteAssignmentRole = 'SUPERVISOR' | 'MEMBER' | 'VIEWER'

export interface SiteAssignmentSummary {
  assignmentId: string
  membershipId: string
  fullName: string
  assignment: SiteAssignmentRole
}

export interface SiteRecord {
  id: string
  projectId: string
  projectNumber: string
  projectName: string
  name: string
  siteCode: string
  description: string | null
  addressLine1: string | null
  addressLine2: string | null
  city: string | null
  state: string | null
  postalCode: string | null
  country: string | null
  locationLabel: string | null
  latitude: number | null
  longitude: number | null
  status: SiteStatus
  startDate: string | null
  expectedCompletionDate: string | null
  currentAssignments: SiteAssignmentSummary[]
  updatedAt: string
  version: number
}

export type DailySiteReportStatus = 'DRAFT' | 'SUBMITTED' | 'REVIEWED' | 'RETURNED'

export interface DailySiteReportRecord {
  id: string
  siteId: string
  siteCode: string
  siteName: string
  projectId: string
  projectNumber: string
  projectName: string
  reportDate: string
  status: DailySiteReportStatus
  weather: string | null
  workDone: string | null
  plannedNextDay: string | null
  issues: string | null
  safetyNotes: string | null
  labourCount: number | null
  staffCount: number | null
  visitorCount: number | null
  submittedAt: string | null
  submittedByMembershipId: string | null
  submittedByName: string | null
  reviewedAt: string | null
  reviewedByMembershipId: string | null
  reviewedByName: string | null
  reviewNote: string | null
  lastReturnedAt: string | null
  lastReturnedByMembershipId: string | null
  lastReturnedByName: string | null
  lastReturnNote: string | null
  returnHistory: Record<string, unknown>[]
  createdByMembershipId: string
  createdByName: string
  updatedAt: string
  version: number
  attendanceSummary?: AttendanceHeadcountSummary | null
}

export type AttendanceSheetStatus = 'DRAFT' | 'SUBMITTED' | 'REVIEWED' | 'RETURNED'
export type WorkerAttendanceStatus = 'PRESENT' | 'ABSENT' | 'HALF_DAY' | 'LEAVE'

export interface AttendanceHeadcountSummary {
  attendanceSheetId: string
  attendanceStatus: string
  presentCount: number
  absentCount: number
  halfDayCount: number
  leaveCount: number
  effectiveHeadcount: number | string
  source: string
}

export interface WorkerAttendanceEntry {
  workerId: string
  workerCode: string
  fullName: string
  employmentType: EmploymentType
  workerStatus: WorkerStatus
  status: WorkerAttendanceStatus
  remarks: string | null
}

export interface AttendanceSheetRecord {
  id: string
  siteId: string
  siteCode: string
  siteName: string
  projectId: string
  projectNumber: string
  projectName: string
  attendanceDate: string
  status: AttendanceSheetStatus
  summary: AttendanceHeadcountSummary
  entries: WorkerAttendanceEntry[]
  submittedAt: string | null
  submittedByMembershipId: string | null
  submittedByName: string | null
  reviewedAt: string | null
  reviewedByMembershipId: string | null
  reviewedByName: string | null
  reviewNote: string | null
  lastReturnedAt: string | null
  lastReturnedByMembershipId: string | null
  lastReturnedByName: string | null
  lastReturnNote: string | null
  returnHistory: Record<string, unknown>[]
  createdByMembershipId: string
  createdByName: string
  updatedAt: string
  version: number
}

export type WorkerStatus = 'ACTIVE' | 'INACTIVE'
export type EmploymentType = 'EMPLOYEE' | 'CONTRACTOR' | 'TEMPORARY'

export interface WorkerRecord {
  id: string
  workerCode: string
  fullName: string
  phone: string | null
  email: string | null
  designation: string | null
  employmentType: EmploymentType
  status: WorkerStatus
  joiningDate: string | null
  membershipId: string | null
  membershipName: string | null
  membershipEmail: string | null
  notes: string | null
  updatedAt: string
  version: number
}

export interface SiteAssignmentRecord {
  id: string
  siteId: string
  membershipId: string
  fullName: string
  email: string
  assignment: SiteAssignmentRole
  startsAt: string
  endsAt: string | null
  assignedByMembershipId: string
  assignedByName: string
  endedByMembershipId: string | null
  endedByName: string | null
  endReason: string | null
  note: string | null
  current: boolean
}
