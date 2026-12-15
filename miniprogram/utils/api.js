// utils/api.js
// 微信原生小程序统一请求封装 + 全部后端接口
// 用法：const api = require('../../utils/api')
//      const res = await api.galleryList({ page: 0, size: 20 })

// ============ 配置 ============
// 真机调试改成电脑局域网 IP，例如 http://192.168.1.10:8080
const BASE_URL = 'http://localhost:8080'
const LOGIN_PAGE = '/pages/login/login' // 401 时跳转的登录页

// ============ token 管理 ============
function getToken() {
  return wx.getStorageSync('token') || ''
}
function setToken(token) {
  wx.setStorageSync('token', token)
}
function clearAuth() {
  wx.removeStorageSync('token')
  wx.removeStorageSync('userInfo')
}

// ============ 底层请求 ============
function request(options) {
  const {
    url,
    method = 'GET',
    data = {},
    header = {},
    responseType = 'text',
    showError = true,
    timeout = 60000
  } = options

  return new Promise((resolve, reject) => {
    wx.request({
      url: BASE_URL + url,
      method,
      data,
      responseType,
      timeout,
      header: {
        'Content-Type': 'application/json',
        ...(getToken() ? { Authorization: 'Bearer ' + getToken() } : {}),
        ...header
      },
      success(res) {
        // 二进制导出：成功直接返回 ArrayBuffer
        if (responseType === 'arraybuffer') {
          if (res.statusCode >= 200 && res.statusCode < 300) {
            resolve(res.data)
            return
          }
          // 失败时后端返回 JSON，需要把 ArrayBuffer 转成文本
          let errMsg = '导出失败'
          try {
            const text = decodeUtf8(res.data)
            const err = JSON.parse(text)
            errMsg = err.message || errMsg
          } catch (e) {}
          if (showError) wx.showToast({ title: errMsg, icon: 'none' })
          reject({ statusCode: res.statusCode, message: errMsg })
          return
        }

        if (res.statusCode >= 200 && res.statusCode < 300) {
          resolve(res.data)
          return
        }

        const body = res.data || {}
        const message = body.message || ('请求失败(' + res.statusCode + ')')

        if (res.statusCode === 401) {
          clearAuth()
          wx.reLaunch({ url: LOGIN_PAGE })
        } else if (showError) {
          wx.showToast({ title: message, icon: 'none', duration: 2500 })
        }
        reject({ statusCode: res.statusCode, code: body.code, message })
      },
      fail(err) {
        const message = '网络异常，请检查后端是否启动'
        if (showError) wx.showToast({ title: message, icon: 'none' })
        reject({ statusCode: 0, message, raw: err })
      }
    })
  })
}

// ArrayBuffer 转 UTF-8 字符串（用于解析错误 JSON）
function decodeUtf8(buffer) {
  try {
    return decodeURIComponent(
      escape(String.fromCharCode.apply(null, new Uint8Array(buffer)))
    )
  } catch (e) {
    return ''
  }
}

// ============ 文件上传（multipart/form-data） ============
// filePath: wx.chooseMedia 得到的临时路径
// formData: 普通字段，如 { styleTemplateId: 1, title: 'xx' }
function uploadFile(url, filePath, formData = {}, name = 'image', timeout = 180000) {
  return new Promise((resolve, reject) => {
    wx.uploadFile({
      url: BASE_URL + url,
      filePath,
      name,
      formData,
      timeout,
      header: getToken() ? { Authorization: 'Bearer ' + getToken() } : {},
      success(res) {
        let data = res.data
        try {
          data = JSON.parse(res.data)
        } catch (e) {}
        if (res.statusCode >= 200 && res.statusCode < 300) {
          resolve(data)
          return
        }
        const message = (data && data.message) || '上传失败(' + res.statusCode + ')'
        wx.showToast({ title: message, icon: 'none', duration: 2500 })
        reject({ statusCode: res.statusCode, code: data && data.code, message })
      },
      fail(err) {
        wx.showToast({ title: '网络异常，上传失败', icon: 'none' })
        reject({ statusCode: 0, message: 'upload fail', raw: err })
      }
    })
  })
}

// ============ 图片地址拼接 ============
function fileUrl(path) {
  if (!path) return ''
  if (/^https?:\/\//.test(path)) return path
  return BASE_URL + path
}

// ============ 接口定义 ============
const api = {
  // ---- 认证 ----
  register: (data) => request({ url: '/api/auth/register', method: 'POST', data }),
  login: (data) => request({ url: '/api/auth/login', method: 'POST', data }),
  me: () => request({ url: '/api/users/me' }),

  // ---- 风格 ----
  styleList: () => request({ url: '/api/styles' }),

  // ---- AI 图像 ----
  // formData: { styleTemplateId, title? }；返回 { work, remainingCredits }
  styleTransfer: (filePath, formData) =>
    uploadFile('/api/ai/style-transfer', filePath, formData),
  designAdvice: (filePath, formData) =>
    uploadFile('/api/ai/design-advice', filePath, formData),

  // ---- AI 文本 ----
  textCreative: (data) =>
    request({ url: '/api/ai/text-creative', method: 'POST', data }),
  saveTextWork: (data) =>
    request({ url: '/api/works/text', method: 'POST', data }),

  // ---- 画廊 ----
  galleryList: (params = {}) =>
    request({ url: '/api/gallery/works', data: params }), // category/sort/page/size
  galleryDetail: (id) => request({ url: '/api/gallery/works/' + id }),
  toggleLike: (id) =>
    request({ url: '/api/gallery/works/' + id + '/like', method: 'POST' }),
  commentList: (id) =>
    request({ url: '/api/gallery/works/' + id + '/comments' }),
  addComment: (id, content) =>
    request({
      url: '/api/gallery/works/' + id + '/comments',
      method: 'POST',
      data: { content }
    }),

  // ---- 我的作品 / 发布 / 导出 ----
  myWorks: (workType) =>
    request({ url: '/api/works/mine', data: workType ? { workType } : {} }),
  publishWork: (id) =>
    request({ url: '/api/works/' + id + '/publish', method: 'POST' }),
  // 返回 ArrayBuffer，需写临时文件后保存相册
  exportWork: (id, data) =>
    request({
      url: '/api/works/' + id + '/export',
      method: 'POST',
      data,
      responseType: 'arraybuffer',
      showError: false
    }),

  // ---- 充值 ----
  packageList: () => request({ url: '/api/recharge/packages' }),
  createOrder: (packageId) =>
    request({ url: '/api/recharge/orders', method: 'POST', data: { packageId } }),
  sandboxPay: (orderNo) =>
    request({
      url: '/api/recharge/orders/' + orderNo + '/sandbox-pay',
      method: 'POST'
    }),
  orderList: () => request({ url: '/api/recharge/orders' }),
  cancelOrder: (orderNo) =>
    request({
      url: '/api/recharge/orders/' + orderNo + '/cancel',
      method: 'POST'
    }),

  // ---- 白板 ----
  createRoom: (maxParticipants) =>
    request({
      url: '/api/whiteboard/rooms',
      method: 'POST',
      data: maxParticipants ? { maxParticipants } : {}
    }),
  getRoom: (roomCode) =>
    request({ url: '/api/whiteboard/rooms/' + roomCode }),
  saveSnapshot: (roomCode, filePath, title) =>
    uploadFile(
      '/api/whiteboard/rooms/' + roomCode + '/snapshot',
      filePath,
      { title }
    ),
  closeRoom: (roomCode) =>
    request({
      url: '/api/whiteboard/rooms/' + roomCode + '/close',
      method: 'POST'
    })
}

module.exports = {
  BASE_URL,
  getToken,
  setToken,
  clearAuth,
  fileUrl,
  request,
  uploadFile,
  api
}
