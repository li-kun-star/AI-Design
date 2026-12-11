import { creatorClient } from './client'
import type { RechargeOrder, RechargePackage } from '@/types/api'

export async function fetchRechargePackages(): Promise<RechargePackage[]> {
  const { data } = await creatorClient.get<RechargePackage[]>('/recharge/packages')
  return data
}

export async function createRechargeOrder(packageId: number): Promise<{ order: RechargeOrder; paymentUrl: string }> {
  const { data } = await creatorClient.post<{ order: RechargeOrder; paymentUrl: string }>('/recharge/orders', {
    packageId
  })
  return data
}

export async function fetchMyOrders(): Promise<RechargeOrder[]> {
  const { data } = await creatorClient.get<RechargeOrder[]>('/recharge/orders')
  return data
}

export async function cancelRechargeOrder(orderNo: string): Promise<RechargeOrder> {
  const { data } = await creatorClient.post<RechargeOrder>(`/recharge/orders/${encodeURIComponent(orderNo)}/cancel`)
  return data
}

export async function completeSandboxPayment(orderNo: string): Promise<RechargeOrder> {
  const { data } = await creatorClient.post<RechargeOrder>(
    `/recharge/orders/${encodeURIComponent(orderNo)}/sandbox-pay`
  )
  return data
}
