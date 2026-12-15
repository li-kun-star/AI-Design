// pages/gallery-detail/gallery-detail.js
const api = require('../../utils/api')

function formatTime(input) {
  if (!input) return ''
  const d = new Date(input)
  if (isNaN(d.getTime())) return ''
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

function normalizeWork(work) {
  return {
    ...work,
    coverUrl: api.fileUrl(work.imageUrl),
    isText: work.workType === 'CREATIVE_TEXT',
    typeLabel: work.textCategory === 'STORY' ? '创意故事' : '社媒文案',
    avatarText: (work.authorNickname || '创').slice(0, 1),
    dateText: formatTime(work.createdAt)
  }
}

function normalizeComment(comment) {
  return {
    ...comment,
    avatarText: (comment.authorNickname || '匿').slice(0, 1),
    dateText: formatTime(comment.createdAt)
  }
}

Page({
  data: {
    id: null,
    loading: true,
    work: null,
    comments: [],
    draft: '',
    sending: false,
    liking: false
  },

  onLoad(options) {
    this.id = options.id
    this.loadAll()
  },

  loadAll() {
    this.setData({ loading: true })
    Promise.all([
      api.galleryDetail(this.id).catch(() => null),
      api.commentList(this.id).catch(() => [])
    ])
      .then(([work, comments]) => {
        this.setData({
          loading: false,
          work: work ? normalizeWork(work) : null,
          comments: (comments || []).map(normalizeComment)
        })
      })
      .catch(() => this.setData({ loading: false }))
  },

  onInput(e) {
    this.setData({ draft: e.detail.value })
  },

  onLike() {
    if (!this.data.work || this.data.liking) return
    this.setData({ liking: true })
    api
      .toggleLike(this.id)
      .then((res) => {
        const patch = {
          likedByMe: !!res.liked,
          likeCount: res.likeCount
        }
        this.setData({
          work: { ...this.data.work, ...patch },
          liking: false
        })
        this.syncPrev(patch)
      })
      .catch(() => this.setData({ liking: false }))
  },

  sendComment() {
    const content = (this.data.draft || '').trim()
    if (!content) {
      wx.showToast({ title: '请输入评论内容', icon: 'none' })
      return
    }
    if (content.length > 300) {
      wx.showToast({ title: '评论不能超过300字', icon: 'none' })
      return
    }
    if (this.data.sending) return

    this.setData({ sending: true })
    api
      .addComment(this.id, content)
      .then((created) => {
        const comment = normalizeComment(
          created && created.id
            ? created
            : {
                id: Date.now(),
                authorNickname: '我',
                content,
                createdAt: new Date().toISOString()
              }
        )
        const commentCount = (this.data.work.commentCount || 0) + 1
        this.setData({
          comments: this.data.comments.concat(comment),
          draft: '',
          sending: false,
          'work.commentCount': commentCount
        })
        this.syncPrev({ commentCount })
        wx.showToast({ title: '评论成功', icon: 'success' })
      })
      .catch(() => this.setData({ sending: false }))
  },

  previewImage() {
    const url = this.data.work && this.data.work.coverUrl
    if (url) wx.previewImage({ urls: [url] })
  },

  // 把点赞/评论数同步回列表页
  syncPrev(patch) {
    const pages = getCurrentPages()
    const prev = pages[pages.length - 2]
    if (prev && typeof prev.updateWork === 'function') {
      prev.updateWork(this.id, patch)
    }
  }
})
