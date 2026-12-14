import { creatorClient } from './client'
import type {
  AttachmentSourceType,
  CreativeSessionDetail,
  CreativeSessionSummary,
  ExportPreset,
  FrameStyle,
  SessionArtifactItem,
  SessionAttachmentItem,
  SessionPreset,
  WorkItem
} from '@/types/api'

export async function listSessions(): Promise<CreativeSessionSummary[]> {
  const { data } = await creatorClient.get<CreativeSessionSummary[]>('/sessions')
  return data
}

export async function createSession(payload?: {
  title?: string
  preset?: SessionPreset
}): Promise<CreativeSessionSummary> {
  const { data } = await creatorClient.post<CreativeSessionSummary>('/sessions', payload ?? {})
  return data
}

export async function getSessionDetail(sessionId: number): Promise<CreativeSessionDetail> {
  const { data } = await creatorClient.get<CreativeSessionDetail>(`/sessions/${sessionId}`)
  return data
}

export async function joinSessionByRoomCode(roomCode: string): Promise<CreativeSessionDetail> {
  const { data } = await creatorClient.get<CreativeSessionDetail>(
    `/sessions/join/${encodeURIComponent(roomCode.trim().toUpperCase())}`
  )
  return data
}

export async function updateSession(
  sessionId: number,
  payload: { title?: string; preset?: SessionPreset }
): Promise<CreativeSessionSummary> {
  const { data } = await creatorClient.patch<CreativeSessionSummary>(`/sessions/${sessionId}`, payload)
  return data
}

export async function deleteSession(sessionId: number): Promise<void> {
  await creatorClient.delete(`/sessions/${sessionId}`)
}

export async function enableSessionCollab(
  sessionId: number,
  maxParticipants = 6
): Promise<CreativeSessionSummary> {
  const { data } = await creatorClient.post<CreativeSessionSummary>(
    `/sessions/${sessionId}/collab/enable`,
    { maxParticipants }
  )
  return data
}

export async function closeSessionCollab(sessionId: number): Promise<CreativeSessionSummary> {
  const { data } = await creatorClient.post<CreativeSessionSummary>(`/sessions/${sessionId}/collab/close`)
  return data
}

export async function uploadSessionAttachment(
  sessionId: number,
  file: Blob | File,
  sourceType: Exclude<AttachmentSourceType, 'ARTIFACT_REF'>,
  filename = 'image.png'
): Promise<SessionAttachmentItem> {
  const form = new FormData()
  form.append('image', file, file instanceof File ? file.name : filename)
  form.append('sourceType', sourceType)
  const { data } = await creatorClient.post<SessionAttachmentItem>(
    `/sessions/${sessionId}/attachments`,
    form
  )
  return data
}

export async function saveWhiteboardSnapshotWork(
  sessionId: number,
  pngBlob: Blob,
  title: string
): Promise<WorkItem> {
  const form = new FormData()
  form.append('image', pngBlob, 'whiteboard.png')
  form.append('title', title)
  const { data } = await creatorClient.post<WorkItem>(
    `/sessions/${sessionId}/whiteboard/snapshot-work`,
    form
  )
  return data
}

export async function updateTextArtifact(
  sessionId: number,
  artifactId: number,
  payload: { title?: string; textContent: string }
): Promise<SessionArtifactItem> {
  const { data } = await creatorClient.patch<SessionArtifactItem>(
    `/sessions/${sessionId}/artifacts/${artifactId}`,
    payload
  )
  return data
}

export async function exportArtifactBinary(
  sessionId: number,
  artifactId: number,
  preset: ExportPreset,
  frameStyle?: FrameStyle
): Promise<Blob> {
  const { data } = await creatorClient.post<Blob>(
    `/sessions/${sessionId}/artifacts/${artifactId}/export`,
    { preset, frameStyle },
    { responseType: 'blob' }
  )
  return data
}

export async function saveArtifactToWork(
  sessionId: number,
  artifactId: number,
  payload: { title: string; textContent?: string }
): Promise<WorkItem> {
  const { data } = await creatorClient.post<WorkItem>(
    `/sessions/${sessionId}/artifacts/${artifactId}/save-work`,
    payload
  )
  return data
}

export async function registerArtifactReference(
  sessionId: number,
  artifactId: number
): Promise<SessionAttachmentItem> {
  const { data } = await creatorClient.post<SessionAttachmentItem>(
    `/sessions/${sessionId}/artifacts/${artifactId}/reference`
  )
  return data
}
