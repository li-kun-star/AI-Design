export interface ApiError {
  code: string
  message: string
  timestamp: string
}

export type AccountStatus = 'ACTIVE' | 'DISABLED'
export type StyleStatus = 'ENABLED' | 'DISABLED'
export type WorkType = 'STYLE_IMAGE' | 'WHITEBOARD_IMAGE' | 'CREATIVE_TEXT'
export type TextCategory = 'STORY' | 'COPYWRITING'
export type ReviewStatus = 'PRIVATE' | 'PENDING' | 'APPROVED' | 'REJECTED'
export type OrderStatus = 'PENDING' | 'PAID' | 'CANCELLED'
export type ExportPreset = 'WALLPAPER_9_16' | 'AVATAR_FRAME_1_1' | 'SOCIAL_3_4' | 'SOCIAL_1_1'
export type FrameStyle = 'CLASSIC_GOLD' | 'NEON_GLOW' | 'MINIMAL_WHITE'
export type AiCapability =
  | 'STYLE_TRANSFER'
  | 'TEXT_CREATIVE'
  | 'DESIGN_ADVICE'
  | 'AGENT_CHAT'
  | 'IMAGE_GENERATION'
  | 'COPYWRITING_DRAFT'

export type SessionPreset = 'GENERAL' | 'IMAGE' | 'COPYWRITING'
export type CollabStatus = 'SOLO' | 'ACTIVE' | 'CLOSED'
export type ArtifactType = 'IMAGE' | 'TEXT'
export type SenderType = 'USER' | 'ASSISTANT' | 'SYSTEM'
export type AttachmentSourceType = 'UPLOAD' | 'WHITEBOARD_SNAPSHOT' | 'ARTIFACT_REF'

export interface UserProfile {
  id: number
  username: string
  nickname: string
  avatarUrl: string | null
  credits: number
  status: AccountStatus
  createdAt: string
}

export interface UserAuthResponse {
  token: string
  user: UserProfile
}

export interface AdminAuthResponse {
  token: string
  username: string
}

export interface AdminProfile {
  id: number
  username: string
}

export interface StyleTemplate {
  id: number
  name: string
  coverImageUrl: string
  stylePrompt: string
  sortOrder: number
  status: StyleStatus
  updatedAt: string
}

export interface CreativeSessionSummary {
  id: number
  ownerUserId: number
  ownerNickname: string
  title: string
  preset: SessionPreset
  collabEnabled: boolean
  roomCode: string | null
  maxParticipants: number
  collabStatus: CollabStatus
  onlineCount: number
  artifactCount: number
  whiteboardBgUrl: string | null
  lastActivityAt: string
  createdAt: string
}

export interface SessionAttachmentItem {
  id: number
  attachmentKey: string
  sourceType: AttachmentSourceType
  fileUrl: string
  mimeType: string
  createdAt: string
}

export interface MessageAttachmentRef {
  attachmentKey: string
  sourceType: string
  fileUrl: string
}

export interface ToolStepItem {
  stepIndex: number
  toolName: string
  status: 'RUNNING' | 'SUCCESS' | 'FAILED'
  summary: string
  durationMs: number
  artifactVersion: number | null
}

export interface SessionMessageItem {
  id: number
  sessionId: number
  senderType: SenderType
  senderUserId: number | null
  senderNickname: string | null
  content: string
  mentionAi: boolean
  attachments: MessageAttachmentRef[]
  toolSteps: ToolStepItem[]
  promptTokens: number
  completionTokens: number
  totalTokens: number
  creditsCharged: number
  createdAt: string
}

export interface SessionArtifactItem {
  id: number
  sessionId: number
  versionNo: number
  artifactType: ArtifactType
  title: string
  imageUrl: string | null
  sourceImageUrl: string | null
  styleTemplateId: number | null
  styleName: string | null
  textCategory: TextCategory | null
  textContent: string | null
  keywords: string | null
  createdByUserId: number
  createdByNickname: string
  createdAt: string
}

export interface CreativeSessionDetail {
  session: CreativeSessionSummary
  messages: SessionMessageItem[]
  artifacts: SessionArtifactItem[]
}

export interface WorkItem {
  id: number
  userId: number
  authorNickname: string
  workType: WorkType
  title: string
  imageUrl: string | null
  textContent: string | null
  sourceImageUrl: string | null
  styleTemplateId: number | null
  styleName: string | null
  textCategory: TextCategory | null
  keywords: string | null
  reviewStatus: ReviewStatus
  rejectReason: string | null
  likeCount: number
  commentCount: number
  likedByMe: boolean
  publishedAt: string | null
  createdAt: string
}

export interface GalleryPageResponse {
  items: WorkItem[]
  totalElements: number
}

export interface WorkComment {
  id: number
  userId: number
  authorNickname: string
  content: string
  createdAt: string
}

export interface RechargePackage {
  id: number
  name: string
  priceCents: number
  credits: number
  status: 'ENABLED' | 'DISABLED'
}

export interface RechargeOrder {
  id: number
  orderNo: string
  userId: number
  username: string
  packageName: string
  amountCents: number
  credits: number
  status: OrderStatus
  tradeNo: string | null
  createdAt: string
  paidAt: string | null
}

export interface DashboardMetrics {
  range: 'today' | '7d' | '30d'
  totalDau: number
  newWorksCount: number
  totalAiCalls: number
  aiSuccessRate: number
  totalTokens: number
  dailyTrend: Array<{
    date: string
    dau: number
    aiCalls: number
    aiSuccessCalls: number
    totalTokens: number
  }>
  capabilityStats: Array<{
    capability: AiCapability
    totalCalls: number
    successCalls: number
    failedCalls: number
    successRate: number
    totalTokens: number
  }>
}
