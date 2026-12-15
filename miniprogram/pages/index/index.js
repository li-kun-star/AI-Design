const { api, fileUrl } = require('../../utils/api')

Page({
  data: {
    styles: [],
    works: [],
    loading: true
  },

  onLoad() {
    this.loadAll()
  },

  onShow() {
    // 从登录页返回时刷新
    if (this.data.works.length === 0) {
      this.loadAll()
    }
  },

  onPullDownRefresh() {
    this.loadAll().finally(() => wx.stopPullDownRefresh())
  },

  async loadAll() {
    this.setData({ loading: true })
    try {
      const [styles, page] = await Promise.all([
        api.styleList().catch(() => []),
        api.galleryList({ sort: 'MOST_LIKED', page: 0, size: 20 }).catch(() => ({ items: [] }))
      ])

      const styleList = (styles || []).map((s) => ({
        ...s,
        coverFullUrl: fileUrl(s.coverImageUrl)
      }))
      const workList = (page.items || []).map((w) => ({
        ...w,
        imageFullUrl: fileUrl(w.imageUrl)
      }))

      this.setData({ styles: styleList, works: workList })
    } finally {
      this.setData({ loading: false })
    }
  },

  // 点击热门风格：进入风格迁移页
  onTapStyle() {
    wx.navigateTo({ url: '/pages/studio/studio' })
  },

  // 点击热门作品：进入画廊详情
  onTapWork(e) {
    const id = e.currentTarget.dataset.id
    if (!id) return
    wx.navigateTo({
      url: '/pages/gallery-detail/gallery-detail?id=' + id
    })
  }
})
