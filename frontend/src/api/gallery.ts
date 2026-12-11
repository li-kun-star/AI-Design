import { creatorClient } from './client'
import type { GalleryPageResponse, WorkComment, WorkItem } from '@/types/api'

export type GalleryCategory = 'ALL' | 'IMAGE' | 'TEXT'
export type GallerySort = 'LATEST' | 'MOST_LIKED'

export async function fetchGalleryWorks(params: {
  category?: GalleryCategory
  sort?: GallerySort
  page?: number
  size?: number
}): Promise<GalleryPageResponse> {
  const { data } = await creatorClient.get<GalleryPageResponse>('/gallery/works', { params })
  return data
}

export async function fetchGalleryWorkDetail(workId: number): Promise<WorkItem> {
  const { data } = await creatorClient.get<WorkItem>(`/gallery/works/${workId}`)
  return data
}

export async function toggleGalleryLike(workId: number): Promise<{ liked: boolean; likeCount: number }> {
  const { data } = await creatorClient.post<{ liked: boolean; likeCount: number }>(`/gallery/works/${workId}/like`)
  return data
}

export async function fetchWorkComments(workId: number): Promise<WorkComment[]> {
  const { data } = await creatorClient.get<WorkComment[]>(`/gallery/works/${workId}/comments`)
  return data
}

export async function createWorkComment(workId: number, content: string): Promise<WorkComment> {
  const { data } = await creatorClient.post<WorkComment>(`/gallery/works/${workId}/comments`, { content })
  return data
}
