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
export type AiCapability = 'STYLE_TRANSFER' | 'TEXT_CREATIVE' | 'DESIGN_ADVICE'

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

export interface ColorSuggestion {
  hex: string
  role: 'PRIMARY' | 'SECONDARY' | 'ACCENT'
  usage: string
}

export interface DesignAdviceResponse {
  colors: ColorSuggestion[]
  compositionTips: string[]
  remainingCredits: number
}

export interface StyleTransferResponse {
  work: WorkItem
  remainingCredits: number
}

export interface TextCreativeResponse {
  textContent: string
  remainingCredits: number
}

export interface WhiteboardRoom {
  roomCode: string
  inviteUrl: string
  maxParticipants: number
  status: 'ACTIVE' | 'CLOSED'
  participantCount: number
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
  dailyTrend: Array<{
    date: string
    dau: number
    aiCalls: number
    aiSuccessCalls: number
  }>
  capabilityStats: Array<{
    capability: AiCapability
    totalCalls: number
    successCalls: number
    failedCalls: number
    successRate: number
  }>
}
