// pages/works/works.js
const api = require('../../utils/api')

const STATUS_MAP = {
  PRIVATE: { text: '仅自己可见', cls: 'pill-gray', dot: 'dot-gray' },
  PENDING: { text: '审核中', cls: 'pill-amber', dot: 'dot-amber' },
  APPROVED: { text: '已发布', cls: 'pill-green', dot: 'dot-green' },
  REJECTED: { text: '已驳回', cls: 'pill-red', dot: 'dot-red' }
}

const FILTERS = [
  { value: '', label: '全部' },
  { value: 'STYLE_IMAGE', label: '风格图像' },
  { value: 'WHITEBOARD_IMAGE', label: '白板快照' },
  { value: 'CREATIVE_TEXT', label: '创意文本' }
]

// 导出尺寸预设（与后端 ExportPreset 枚举一一对应）
const EXPORT_OPTIONS = [
  { label: '保存原图', preset: '' },
  { label: '手机壁纸 1080×1920', preset: 'WALLPAPER_9_16' },
  { label: '头像框 512×512', preset: 'AVATAR_FRAME_1_1' },
  { label: '社交配图 3:4', preset: 'SOCIAL_3_4' },
  { label: '社交配图 1:1', preset: 'SOCIAL_1_1' }
]

function formatDate(input) {
  if (!input) return ''
  const d = new Date(input)
  if (isNaN(d.getTime())) return ''
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function normalize(work) {
  const st = STATUS_MAP[work.reviewStatus] || {
    text: work.reviewStatus || '未知',
    cls: 'pill-gray',
    dot: 'dot-gray'
  }
  return {
    ...work,
    coverUrl: api.fileUrl(work.imageUrl),
    isText: work.workType === 'CREATIVE_TEXT',
    typeText: work.textCategory === 'STORY' ? '创意故事' : '社媒文案',
    statusText: st.text,
    statusClass: st.cls,
    dotClass: st.dot,
    dateText: formatDate(work.createdAt),
    expanded: false
  }
}

Page({
  data: {
    filters: FILTERS,
    filterType: '',
    works: [],
    loading: false
  },

  onShow() {
    // 投稿/生成后返回时刷新
    this.loadWorks()
  },

  onPullDownRefresh() {
    this.loadWorks(() => wx.stopPullDownRefresh())
  },

  selectFilter(e) {
    const value = e.currentTarget.dataset.value
    if (value === this.data.filterType) return
    this.setData({ filterType: value })
    this.loadWorks()
  },

  loadWorks(done) {
    this.setData({ loading: true })
    api
      .myWorks(this.data.filterType || undefined)
      .then((list) => {
        this.setData({
          works: (list || []).map(normalize),
          loading: false
        })
      })
      .catch(() => {
        this.setData({ loading: false })
      })
      .finally(() => {
        if (typeof done === 'function') done()
      })
  },

  toggleExpand(e) {
    const index = e.currentTarget.dataset.index
    this.setData({
      [`works[${index}].expanded`]: !this.data.works[index].expanded
    })
  },

  previewImage(e) {
    const url = e.currentTarget.dataset.url
    if (url) wx.previewImage({ urls: [url] })
  },

  // 点击“导出图片”：先选尺寸
  onExport(e) {
    const { id, url } = e.currentTarget.dataset
    if (!url && !id) {
      wx.showToast({ title: '图片地址为空', icon: 'none' })
      return
    }
    wx.showActionSheet({
      itemList: EXPORT_OPTIONS.map((o) => o.label),
      success: (res) => {
        const opt = EXPORT_OPTIONS[res.tapIndex]
        if (!opt.preset) {
          this.saveOriginal(url)
        } else {
          this.exportByPreset(id, opt.preset)
        }
      }
    })
  },

  // 直接下载并保存原图
  saveImage(e) {
    this.saveOriginal(e.currentTarget.dataset.url)
  },

  saveOriginal(url) {
    if (!url) {
      wx.showToast({ title: '图片地址为空', icon: 'none' })
      return
    }
    wx.showLoading({ title: '保存中' })
    wx.downloadFile({
      url,
      success: (res) => {
        if (res.statusCode === 200) {
          this.saveToAlbum(res.tempFilePath)
        } else {
          wx.hideLoading()
          wx.showToast({ title: '下载失败', icon: 'none' })
        }
      },
      fail: () => {
        wx.hideLoading()
        wx.showToast({ title: '下载失败', icon: 'none' })
      }
    })
  },

  // 按尺寸调用后端导出接口，返回 ArrayBuffer，写临时文件后存相册
  exportByPreset(id, preset) {
    if (!id) {
      wx.showToast({ title: '作品ID缺失', icon: 'none' })
      return
    }
    wx.showLoading({ title: '导出中…', mask: true })
    api
      .exportWork(id, { preset })
      .then((buffer) => {
        const filePath =
          `${wx.env.USER_DATA_PATH}/work_${id}_${preset}_${Date.now()}.png`
        wx.getFileSystemManager().writeFile({
          filePath,
          data: buffer,
          success: () => this.saveToAlbum(filePath),
          fail: () => {
            wx.hideLoading()
            wx.showToast({ title: '文件写入失败', icon: 'none' })
          }
        })
      })
      .catch((err) => {
        wx.hideLoading()
        if (err && err.statusCode === 401) {
          wx.reLaunch({ url: '/pages/login/login' })
          return
        }
        wx.showToast({
          title: (err && err.message) || '导出失败',
          icon: 'none'
        })
      })
  },

  // 统一保存到相册，拒绝授权时引导去设置
  saveToAlbum(filePath) {
    wx.saveImageToPhotosAlbum({
      filePath,
      success: () => {
        wx.hideLoading()
        wx.showToast({ title: '已保存到相册' })
      },
      fail: (err) => {
        wx.hideLoading()
        const msg = (err && err.errMsg) || ''
        if (/auth deny|authorize|denied/i.test(msg)) {
          wx.showModal({
            title: '需要相册权限',
            content: '请在设置中允许“保存到相册”',
            confirmText: '去设置',
            success: (r) => {
              if (r.confirm) wx.openSetting()
            }
          })
        } else {
          wx.showToast({ title: '保存失败', icon: 'none' })
        }
      }
    })
  },

  publish(e) {
    const { id, index } = e.currentTarget.dataset
    wx.showModal({
      title: '投稿到画廊',
      content: '提交后需管理员审核，通过后才会在灵感画廊公开展示。',
      confirmText: '投稿',
      success: (res) => {
        if (!res.confirm) return
        wx.showLoading({ title: '提交中' })
        api
          .publishWork(id)
          .then((updated) => {
            const patch = {}
            if (updated && updated.id) {
              patch[`works[${index}]`] = normalize(updated)
            } else {
              patch[`works[${index}].reviewStatus`] = 'PENDING'
              patch[`works[${index}].statusText`] = '审核中'
              patch[`works[${index}].statusClass`] = 'pill-amber'
              patch[`works[${index}].dotClass`] = 'dot-amber'
            }
            this.setData(patch)
            wx.hideLoading()
            wx.showToast({ title: '已提交审核', icon: 'success' })
          })
          .catch(() => wx.hideLoading())
      }
    })
  }
})
