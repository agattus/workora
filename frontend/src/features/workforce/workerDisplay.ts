import type { EmploymentType, WorkerRecord, WorkerStatus } from '../../lib/types'

export const employmentTypes: EmploymentType[] = ['EMPLOYEE', 'CONTRACTOR', 'TEMPORARY']

export function employmentTypeLabel(type: EmploymentType): string {
  if (type === 'EMPLOYEE') return 'Employee'
  if (type === 'CONTRACTOR') return 'Contractor'
  return 'Temporary'
}

export function workerStatusLabel(status: WorkerStatus): string {
  return status === 'ACTIVE' ? 'Active' : 'Inactive'
}

export function linkedLoginLabel(worker: Pick<WorkerRecord, 'membershipName' | 'membershipEmail' | 'membershipId'>): string {
  if (!worker.membershipId) return 'No linked login'
  return [worker.membershipName, worker.membershipEmail].filter(Boolean).join(' · ') || 'Linked login'
}
