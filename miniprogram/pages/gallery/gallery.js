// pages/gallery/gallery.js
const api = require('../../utils/api')

const CATEGORIES = [
  { value: 'ALL', label: '全部作品' },
  { value: 'IMAGE', label: '图像作品' },
  { value: 'TEXT', label: '创意文本' }
]

const SORTS = [
  { value: 'LATEST', label: '最新发布' },
  { value: 'MOST_LIKED', label: '最多点赞' }
]

const PAGE_SIZE = 12

function normalize(work) {
  return {
    ...work,
    coverUrl: api.fileUrl(work.imageUrl),
    isText: work.workType === 'CREATIVE_TEXT',
    typeLabel: work.textCategory === 'STORY' ? '创意故事' : '社媒文案',
    avatarText: (work.authorNickname || '创').slice(0, 1)
  }
}

Page({
  data: {
    categories: CATEGORIES,
    sorts: SORTS,
    category: 'ALL',
    sort: 'LATEST',
    items: [],
    page: 0,
    total: 0,
    loading: false,
    noMore: false
  },

  onLoad() {
    this.loadFirst()
  },

  onPullDownRefresh() {
    this.loadFirst(() => wx.stopPullDownRefresh())
  },

  onReachBottom() {
    if (this.data.loading || this.data.noMore) return
    this.loadMore()
  },

  selectCategory(e) {
    const value = e.currentTarget.dataset.value
    if (value === this.data.category) return
    this.setData({ category: value })
    this.loadFirst()
  },

  selectSort(e) {
    const value = e.currentTarget.dataset.value
    if (value === this.data.sort) return
    this.setData({ sort: value })
    this.loadFirst()
  },

  loadFirst(done) {
    this.setData({ page: 0, items: [], noMore: false })
    this.fetchPage(0, true, done)
  },

  loadMore() {
    this.fetchPage(this.data.page + 1, false)
  },

  fetchPage(page, reset, done) {
    if (this.data.loading) return
    this.setData({ loading: true })
    api
      .galleryList({
        category: this.data.category,
        sort: this.data.sort,
        page,
        size: PAGE_SIZE
      })
      .then((res) => {
        const list = (res && res.items ? res.items : []).map(normalize)
        const total = (res && res.totalElements) || 0
        const items = reset ? list : this.data.items.concat(list)
        this.setData({
          items,
          total,
          page,
          loading: false,
          noMore: items.length >= total || list.length === 0
        })
      })
      .catch(() => {
        this.setData({ loading: false })
      })
      .finally(() => {
        if (typeof done === 'function') done()
      })
  },

  goDetail(e) {
    const id = e.currentTarget.dataset.id
    wx.navigateTo({ url: '/pages/gallery-detail/gallery-detail?id=' + id })
  },

  onLike(e) {
    const { id, index } = e.currentTarget.dataset
    const item = this.data.items[index]
    if (!item || item.liking) return

    this.setData({ [`items[${index}].liking`]: true })
    api
      .toggleLike(id)
      .then((res) => {
        this.setData({
          [`items[${index}].likedByMe`]: !!res.liked,
          [`items[${index}].likeCount`]: res.likeCount,
          [`items[${index}].liking`]: false
        })
      })
      .catch(() => {
        this.setData({ [`items[${index}].liking`]: false })
      })
  },

  // 详情页点赞/评论后回写列表
  updateWork(id, patch) {
    const index = this.data.items.findIndex((w) => w.id === id)
    if (index === -1) return
    const data = {}
    Object.keys(patch).forEach((key) => {
      data[`items[${index}].${key}`] = patch[key]
    })
    this.setData(data)
  }
})
