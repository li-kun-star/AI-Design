import { creatorClient } from './client'
import type { StyleTemplate } from '@/types/api'

export async function fetchEnabledStyles(): Promise<StyleTemplate[]> {
  const { data } = await creatorClient.get<StyleTemplate[]>('/styles')
  return data
}
