export const MAX_IMAGE_SIZE_BYTES = 10 * 1024 * 1024
export const ALLOWED_IMAGE_MIME_TYPES = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp']

export interface UploadValidationResult {
  valid: boolean
  reason?: string
}

export function validateImageUpload(file: { type: string; size: number; name?: string }): UploadValidationResult {
  const mime = (file.type || '').toLowerCase()
  if (!ALLOWED_IMAGE_MIME_TYPES.includes(mime)) {
    return { valid: false, reason: '仅支持 JPG、PNG 或 WEBP 格式图片' }
  }
  if (file.size <= 0) {
    return { valid: false, reason: '图片文件不能为空' }
  }
  if (file.size > MAX_IMAGE_SIZE_BYTES) {
    return { valid: false, reason: '图片文件大小不能超过 10 MB' }
  }
  return { valid: true }
}
