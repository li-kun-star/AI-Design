import { creatorClient } from './client'
import type { ExportPreset, FrameStyle, TextCategory, WorkItem, WorkType } from '@/types/api'

export async function fetchMyWorks(workType?: WorkType): Promise<WorkItem[]> {
  const { data } = await creatorClient.get<WorkItem[]>('/works/mine', {
    params: workType ? { workType } : undefined
  })
  return data
}

export async function exportWorkBinary(
  workId: number,
  preset: ExportPreset,
  frameStyle?: FrameStyle
): Promise<Blob> {
  const { data } = await creatorClient.post<Blob>(
    `/works/${workId}/export`,
    { preset, frameStyle: preset === 'AVATAR_FRAME_1_1' ? frameStyle ?? 'CLASSIC_GOLD' : null },
    { responseType: 'blob' }
  )
  return data
}

export async function saveTextWork(payload: {
  title: string
  category: TextCategory
  keywords: string[]
  textContent: string
}): Promise<WorkItem> {
  const { data } = await creatorClient.post<WorkItem>('/works/text', payload)
  return data
}

export async function publishWork(workId: number): Promise<WorkItem> {
  const { data } = await creatorClient.post<WorkItem>(`/works/${workId}/publish`)
  return data
}
