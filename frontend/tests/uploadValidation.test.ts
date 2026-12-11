import { describe, expect, it } from 'vitest'
import { MAX_IMAGE_SIZE_BYTES, validateImageUpload } from '@/utils/uploadValidation'

describe('validateImageUpload', () => {
  it('accepts JPG, PNG and WEBP images within the 10 MB limit', () => {
    for (const type of ['image/jpeg', 'image/png', 'image/webp']) {
      expect(validateImageUpload({ type, size: 1024 })).toEqual({ valid: true })
    }
  })

  it('rejects unsupported file formats before any upload', () => {
    const result = validateImageUpload({ type: 'text/plain', size: 128 })
    expect(result.valid).toBe(false)
    expect(result.reason).toContain('JPG')
  })

  it('rejects images larger than 10 MB', () => {
    const result = validateImageUpload({ type: 'image/png', size: MAX_IMAGE_SIZE_BYTES + 1 })
    expect(result.valid).toBe(false)
    expect(result.reason).toContain('10 MB')
  })

  it('accepts an image exactly at the 10 MB boundary', () => {
    expect(validateImageUpload({ type: 'image/png', size: MAX_IMAGE_SIZE_BYTES }).valid).toBe(true)
  })

  it('rejects empty files', () => {
    const result = validateImageUpload({ type: 'image/png', size: 0 })
    expect(result.valid).toBe(false)
    expect(result.reason).toBe('图片文件不能为空')
  })
})
