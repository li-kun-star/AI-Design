import { creatorClient } from './client'
import type {
  DesignAdviceResponse,
  StyleTemplate,
  StyleTransferResponse,
  TextCategory,
  TextCreativeResponse
} from '@/types/api'

export async function fetchEnabledStyles(): Promise<StyleTemplate[]> {
  const { data } = await creatorClient.get<StyleTemplate[]>('/styles')
  return data
}

export async function runStyleTransfer(
  image: File,
  styleTemplateId: number,
  title?: string
): Promise<StyleTransferResponse> {
  const form = new FormData()
  form.append('image', image)
  form.append('styleTemplateId', String(styleTemplateId))
  if (title && title.trim()) {
    form.append('title', title.trim())
  }
  const { data } = await creatorClient.post<StyleTransferResponse>('/ai/style-transfer', form, {
    timeout: 180000
  })
  return data
}

export async function requestDesignAdvice(params: {
  workId?: number
  image?: File
}): Promise<DesignAdviceResponse> {
  const form = new FormData()
  if (params.workId !== undefined) {
    form.append('workId', String(params.workId))
  }
  if (params.image) {
    form.append('image', params.image)
  }
  const { data } = await creatorClient.post<DesignAdviceResponse>('/ai/design-advice', form)
  return data
}

export async function generateTextCreative(payload: {
  category: TextCategory
  keywords: string[]
  contextNote?: string
}): Promise<TextCreativeResponse> {
  const { data } = await creatorClient.post<TextCreativeResponse>('/ai/text-creative', payload)
  return data
}
