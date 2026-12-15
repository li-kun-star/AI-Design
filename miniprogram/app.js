App({
  globalData: {
    userInfo: null
  },
  onLaunch() {
    const token = wx.getStorageSync('token')
    if (token) {
      this.globalData.userInfo = wx.getStorageSync('userInfo') || null
    }
  }
})
