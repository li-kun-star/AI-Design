// pages/studio/studio.js
const api = require('../../utils/api')

const ROLE_LABEL = {
  PRIMARY: '主色',
  SECONDARY: '辅色',
  ACCENT: '强调色'
}

Page({
  data: {
    credits: 0,
    styles: [],
    selectedStyleId: null,
    selectedStyleName: '',
    imagePath: '',
    imageName: '',
    title: '',
    transferring: false,
    advising: false,
    resultWork: null,
    resultImageUrl: '',
    sourceImageUrl: '',
    compareMode: 'result',
    advice: null
  },

  onLoad() {
    this.loadStyles()
  },

  onShow() {
    // 从充值等页面返回时刷新点数
    this.loadCredits()
  },

  loadCredits() {
    api.me()
      .then((user) => {
        this.setData({ credits: user.credits || 0 })
      })
      .catch(() => {})
  },

  loadStyles() {
    api.styleList()
      .then((list) => {
        const styles = (list || []).map((s) => ({
          ...s,
          coverUrl: api.fileUrl(s.coverImageUrl)
        }))
        const first = styles[0]
        this.setData({
          styles,
          selectedStyleId: first ? first.id : null,
          selectedStyleName: first ? first.name : ''
        })
      })
      .catch(() => {})
  },

  selectStyle(e) {
    const id = e.currentTarget.dataset.id
    const style = this.data.styles.find((s) => s.id === id)
    this.setData({
      selectedStyleId: id,
      selectedStyleName: style ? style.name : ''
    })
  },

  chooseImage() {
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sourceType: ['album', 'camera'],
      sizeType: ['compressed'],
      success: (res) => {
        const file = res.tempFiles[0]
        const ext = (file.tempFilePath.split('.').pop() || '').toLowerCase()
        if (['jpg', 'jpeg', 'png', 'webp'].indexOf(ext) === -1) {
          wx.showToast({ title: '仅支持 JPG/PNG/WEBP', icon: 'none' })
          return
        }
        if (file.size > 10 * 1024 * 1024) {
          wx.showToast({ title: '图片不能超过 10MB', icon: 'none' })
          return
        }
        this.setData({
          imagePath: file.tempFilePath,
          imageName: '已选择图像',
          resultWork: null,
          advice: null
        })
      }
    })
  },

  onTitleInput(e) {
    this.setData({ title: e.detail.value })
  },

  switchCompare(e) {
    this.setData({ compareMode: e.currentTarget.dataset.mode })
  },

  generate() {
    const { imagePath, selectedStyleId, title } = this.data
    if (!imagePath) {
      wx.showToast({ title: '请先上传图片', icon: 'none' })
      return
    }
    if (!selectedStyleId) {
      wx.showToast({ title: '请选择风格', icon: 'none' })
      return
    }

    this.setData({ transferring: true })
    api
      .styleTransfer(imagePath, {
        styleTemplateId: selectedStyleId,
        title: title || ''
      })
      .then((res) => {
        const work = res.work || {}
        this.setData({
          transferring: false,
          resultWork: work,
          resultImageUrl: api.fileUrl(work.imageUrl),
          sourceImageUrl: api.fileUrl(work.sourceImageUrl) || imagePath,
          compareMode: 'result',
          credits:
            res.remainingCredits != null
              ? res.remainingCredits
              : this.data.credits
        })
        wx.showToast({ title: '生成成功', icon: 'success' })
      })
      .catch(() => {
        this.setData({ transferring: false })
      })
  },

  getAdvice() {
    const { imagePath } = this.data
    if (!imagePath) {
      wx.showToast({ title: '请先上传图片', icon: 'none' })
      return
    }

    this.setData({ advising: true })
    api
      .designAdvice(imagePath, {})
      .then((res) => {
        const colors = (res.colors || []).map((c) => ({
          ...c,
          roleLabel: ROLE_LABEL[c.role] || c.role
        }))
        this.setData({
          advising: false,
          advice: {
            colors,
            compositionTips: res.compositionTips || []
          },
          credits:
            res.remainingCredits != null
              ? res.remainingCredits
              : this.data.credits
        })
      })
      .catch(() => {
        this.setData({ advising: false })
      })
  },

  copyHex(e) {
    const hex = e.currentTarget.dataset.hex
    wx.setClipboardData({ data: hex })
  },

  previewResult() {
    const url =
      this.data.compareMode === 'result'
        ? this.data.resultImageUrl
        : this.data.sourceImageUrl
    if (url) {
      wx.previewImage({ urls: [url] })
    }
  },

  saveResult() {
    const url = this.data.resultImageUrl
    if (!url) return
    wx.showLoading({ title: '保存中' })
    wx.downloadFile({
      url,
      success: (res) => {
        if (res.statusCode === 200) {
          wx.saveImageToPhotosAlbum({
            filePath: res.tempFilePath,
            success: () => wx.showToast({ title: '已保存到相册' }),
            fail: () =>
              wx.showToast({ title: '保存失败，请授权相册', icon: 'none' })
          })
        } else {
          wx.showToast({ title: '下载失败', icon: 'none' })
        }
      },
      fail: () => wx.showToast({ title: '下载失败', icon: 'none' }),
      complete: () => wx.hideLoading()
    })
  }
})
