import { adminClient } from './client'
import type {
  AccountStatus,
  DashboardMetrics,
  OrderStatus,
  RechargeOrder,
  ReviewStatus,
  StyleStatus,
  StyleTemplate,
  UserProfile,
  WorkItem
} from '@/types/api'

export type DashboardRange = 'today' | '7d' | '30d'

export interface AdminUserQuery {
  keyword?: string
  status?: AccountStatus | ''
}

export interface AdminOrderQuery {
  orderNo?: string
  username?: string
  status?: OrderStatus | ''
  startDate?: string
  endDate?: string
}

export interface StyleTemplatePayload {
  name: string
  coverImageUrl: string
  stylePrompt: string
  sortOrder: number
  status: StyleStatus
}

export async function fetchAdminUsers(query: AdminUserQuery = {}): Promise<UserProfile[]> {
  const { data } = await adminClient.get<UserProfile[]>('/admin/users', {
    params: {
      keyword: query.keyword || undefined,
      status: query.status || undefined
    }
  })
  return data
}

export async function updateAdminUserStatus(id: number, status: AccountStatus): Promise<UserProfile> {
  const { data } = await adminClient.patch<UserProfile>(`/admin/users/${id}/status`, { status })
  return data
}

export async function fetchAdminWorks(reviewStatus: ReviewStatus = 'PENDING'): Promise<WorkItem[]> {
  const { data } = await adminClient.get<WorkItem[]>('/admin/works', {
    params: { reviewStatus }
  })
  return data
}

export async function reviewAdminWork(
  id: number,
  decision: 'APPROVED' | 'REJECTED',
  rejectReason?: string
): Promise<WorkItem> {
  const { data } = await adminClient.post<WorkItem>(`/admin/works/${id}/review`, {
    decision,
    rejectReason: decision === 'REJECTED' ? rejectReason : null
  })
  return data
}

export async function fetchAdminStyles(): Promise<StyleTemplate[]> {
  const { data } = await adminClient.get<StyleTemplate[]>('/admin/styles')
  return data
}

export async function createAdminStyle(payload: StyleTemplatePayload): Promise<StyleTemplate> {
  const { data } = await adminClient.post<StyleTemplate>('/admin/styles', payload)
  return data
}

export async function updateAdminStyle(id: number, payload: StyleTemplatePayload): Promise<StyleTemplate> {
  const { data } = await adminClient.put<StyleTemplate>(`/admin/styles/${id}`, payload)
  return data
}

export async function fetchAdminOrders(query: AdminOrderQuery = {}): Promise<RechargeOrder[]> {
  const { data } = await adminClient.get<RechargeOrder[]>('/admin/orders', {
    params: {
      orderNo: query.orderNo || undefined,
      username: query.username || undefined,
      status: query.status || undefined,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
    }
  })
  return data
}

export async function fetchDashboardMetrics(range: DashboardRange): Promise<DashboardMetrics> {
  const { data } = await adminClient.get<DashboardMetrics>('/admin/dashboard/metrics', {
    params: { range }
  })
  return data
}
