import { creatorClient } from './client'
import type { WhiteboardRoom, WorkItem } from '@/types/api'

export async function createWhiteboardRoom(maxParticipants = 6): Promise<WhiteboardRoom> {
  const { data } = await creatorClient.post<WhiteboardRoom>('/whiteboard/rooms', { maxParticipants })
  return data
}

export async function fetchWhiteboardRoom(roomCode: string): Promise<WhiteboardRoom> {
  const { data } = await creatorClient.get<WhiteboardRoom>(`/whiteboard/rooms/${encodeURIComponent(roomCode)}`)
  return data
}

export async function saveWhiteboardSnapshot(roomCode: string, blob: Blob, title: string): Promise<WorkItem> {
  const form = new FormData()
  form.append('image', blob, 'whiteboard.png')
  form.append('title', title)
  const { data } = await creatorClient.post<WorkItem>(
    `/whiteboard/rooms/${encodeURIComponent(roomCode)}/snapshot`,
    form
  )
  return data
}

export async function closeWhiteboardRoom(roomCode: string): Promise<void> {
  await creatorClient.post(`/whiteboard/rooms/${encodeURIComponent(roomCode)}/close`)
}
