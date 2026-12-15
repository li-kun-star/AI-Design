const { api, getToken, clearAuth, fileUrl } = require('../../utils/api')

Page({
  data: {
    userInfo: null,
    avatarFullUrl: '',
    myWorkCount: 0
  },

  onShow() {
    if (getToken()) {
      this.refreshMe()
      this.loadMyWorks()
    } else {
      this.setData({ userInfo: null, myWorkCount: 0 })
    }
  },

  async refreshMe() {
    try {
      const me = await api.me()
      wx.setStorageSync('userInfo', me)
      getApp().globalData.userInfo = me
      this.setData({
        userInfo: me,
        avatarFullUrl: fileUrl(me.avatarUrl)
      })
    } catch (e) {
      // 401 已由封装处理跳转
    }
  },

  async loadMyWorks() {
    try {
      const list = await api.myWorks()
      this.setData({ myWorkCount: (list || []).length })
    } catch (e) {}
  },

  goLogin() {
    wx.navigateTo({ url: '/pages/login/login' })
  },

  logout() {
    wx.showModal({
      title: '提示',
      content: '确定退出登录吗？',
      success: (res) => {
        if (res.confirm) {
          clearAuth()
          getApp().globalData.userInfo = null
          this.setData({ userInfo: null, myWorkCount: 0 })
        }
      }
    })
  },

  onTapRecharge() {
    wx.showToast({ title: '充值页待生成', icon: 'none' })
  },
  onTapOrders() {
    wx.showToast({ title: '订单页待生成', icon: 'none' })
  },
  onTapMyWorks() {
    wx.showToast({ title: '我的作品页待生成', icon: 'none' })
  },
  goGallery() {
    wx.navigateTo({ url: '/pages/gallery/gallery' })
  }
  
})
