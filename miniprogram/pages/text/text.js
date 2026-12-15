// pages/text/text.js
const api = require('../../utils/api')

const PRESETS = ['晨雾', '独立书店', '极简美学', '老式电车']

Page({
  data: {
    credits: 0,
    category: 'STORY',
    keywordInput: '',
    keywords: [],
    contextNote: '',
    generatedText: '',
    generating: false,
    presets: PRESETS
  },

  onShow() {
    this.loadCredits()
  },

  loadCredits() {
    api
      .me()
      .then((user) => this.setData({ credits: user.credits || 0 }))
      .catch(() => {})
  },

  switchCategory(e) {
    this.setData({ category: e.currentTarget.dataset.value })
  },

  onKeywordInput(e) {
    this.setData({ keywordInput: e.detail.value })
  },

  addKeyword() {
    const kw = (this.data.keywordInput || '').trim()
    if (!kw) return
    if (kw.length > 20) {
      wx.showToast({ title: '单个关键词不超过20字', icon: 'none' })
      return
    }
    if (this.data.keywords.length >= 5) {
      wx.showToast({ title: '最多添加5个关键词', icon: 'none' })
      return
    }
    if (this.data.keywords.indexOf(kw) !== -1) {
      wx.showToast({ title: '关键词已存在', icon: 'none' })
      return
    }
    this.setData({
      keywords: this.data.keywords.concat(kw),
      keywordInput: ''
    })
  },

  quickAdd(e) {
    const kw = e.currentTarget.dataset.kw
    if (this.data.keywords.indexOf(kw) !== -1) {
      wx.showToast({ title: '已添加过该关键词', icon: 'none' })
      return
    }
    if (this.data.keywords.length >= 5) {
      wx.showToast({ title: '最多添加5个关键词', icon: 'none' })
      return
    }
    this.setData({ keywords: this.data.keywords.concat(kw) })
  },

  removeKeyword(e) {
    const index = e.currentTarget.dataset.index
    const keywords = this.data.keywords.slice()
    keywords.splice(index, 1)
    this.setData({ keywords })
  },

  onContextInput(e) {
    this.setData({ contextNote: e.detail.value })
  },

  onEditText(e) {
    this.setData({ generatedText: e.detail.value })
  },

  generate() {
    const { category, keywords, contextNote } = this.data
    if (keywords.length === 0) {
      wx.showToast({ title: '请至少添加1个关键词', icon: 'none' })
      return
    }

    this.setData({ generating: true })
    api
      .textCreative({
        category,
        keywords,
        contextNote: contextNote.trim() || undefined
      })
      .then((res) => {
        this.setData({
          generating: false,
          generatedText: res.textContent || '',
          credits:
            res.remainingCredits != null
              ? res.remainingCredits
              : this.data.credits
        })
        wx.showToast({ title: '生成成功', icon: 'success' })
      })
      .catch(() => {
        this.setData({ generating: false })
      })
  },

  copyText() {
    if (!this.data.generatedText) return
    wx.setClipboardData({ data: this.data.generatedText })
  },

  openSave() {
    const text = this.data.generatedText
    if (!text || !text.trim()) {
      wx.showToast({ title: '内容为空，无法保存', icon: 'none' })
      return
    }
    const defaultTitle =
      this.data.keywords.join(' · ') || '创意文本作品'

    wx.showModal({
      title: '保存文本作品',
      editable: true,
      placeholderText: '请输入作品标题',
      content: defaultTitle,
      confirmText: '保存',
      success: (res) => {
        if (!res.confirm) return
        const title = (res.content || '').trim()
        if (!title) {
          wx.showToast({ title: '请输入标题', icon: 'none' })
          return
        }
        this.doSave(title)
      }
    })
  },

  doSave(title) {
    wx.showLoading({ title: '保存中' })
    api
      .saveTextWork({
        title,
        category: this.data.category,
        keywords: this.data.keywords,
        textContent: this.data.generatedText
      })
      .then(() => {
        wx.hideLoading()
        wx.showToast({ title: '已保存到我的作品', icon: 'success' })
      })
      .catch(() => wx.hideLoading())
  }
})
