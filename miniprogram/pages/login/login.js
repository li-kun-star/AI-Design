const { api, setToken } = require('../../utils/api')

Page({
  data: {
    mode: 'login',
    username: '',
    password: '',
    loading: false
  },

  switchMode(e) {
    this.setData({ mode: e.currentTarget.dataset.mode })
  },

  onInput(e) {
    const field = e.currentTarget.dataset.field
    this.setData({ [field]: e.detail.value })
  },

  async submit() {
    const { mode, username, password } = this.data
    if (!username || !password) {
      wx.showToast({ title: '请输入用户名和密码', icon: 'none' })
      return
    }
    if (username.length < 3 || password.length < 6) {
      wx.showToast({ title: '用户名至少3位、密码至少6位', icon: 'none' })
      return
    }

    this.setData({ loading: true })
    try {
      const res = mode === 'login'
        ? await api.login({ username, password })
        : await api.register({ username, password })

      setToken(res.token)
      wx.setStorageSync('userInfo', res.user)
      getApp().globalData.userInfo = res.user

      wx.showToast({ title: mode === 'login' ? '登录成功' : '注册成功', icon: 'success' })
      setTimeout(() => {
        wx.reLaunch({ url: '/pages/index/index' })
      }, 500)
    } catch (err) {
      // 错误提示已在 request 封装中统一弹出
      console.error('auth failed', err)
    } finally {
      this.setData({ loading: false })
    }
  }
})
