// pages/recharge/recharge.js
const api = require('../../utils/api')

const ORDER_STATUS = {
  PENDING: { text: '待支付', cls: 'pill-amber', dot: 'dot-amber' },
  PAID: { text: '已支付', cls: 'pill-green', dot: 'dot-green' },
  CANCELLED: { text: '已取消', cls: 'pill-gray', dot: 'dot-gray' }
}

function yuan(cents) {
  return (Number(cents || 0) / 100).toFixed(2)
}

function formatTime(input) {
  if (!input) return ''
  const d = new Date(input)
  if (isNaN(d.getTime())) return ''
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

function normalizePackage(pkg) {
  const credits = Number(pkg.credits || 0)
  const price = Number(pkg.priceCents || 0)
  return {
    ...pkg,
    priceYuan: yuan(price),
    unitPrice: credits > 0 ? (price / 100 / credits).toFixed(2) : '0.00'
  }
}

function normalizeOrder(order) {
  const st = ORDER_STATUS[order.status] || {
    text: order.status || '未知',
    cls: 'pill-gray',
    dot: 'dot-gray'
  }
  return {
    ...order,
    amountYuan: yuan(order.amountCents),
    statusText: st.text,
    statusClass: st.cls,
    dotClass: st.dot,
    createdText: formatTime(order.createdAt)
  }
}

Page({
  data: {
    credits: 0,
    packages: [],
    orders: [],
    loadingOrders: false,
    payVisible: false,
    paying: false,
    pending: null
  },

  onShow() {
    this.loadCredits()
    this.loadOrders()
  },

  loadCredits() {
    api
      .me()
      .then((user) => this.setData({ credits: user.credits || 0 }))
      .catch(() => {})
  },

  loadPackages() {
    api
      .packageList()
      .then((list) => {
        const packages = (list || [])
          .filter((p) => p.status !== 'DISABLED')
          .map(normalizePackage)
        this.setData({ packages })
      })
      .catch(() => {})
  },

  loadOrders() {
    this.setData({ loadingOrders: true })
    api
      .orderList()
      .then((list) => {
        this.setData({
          orders: (list || []).map(normalizeOrder),
          loadingOrders: false
        })
      })
      .catch(() => this.setData({ loadingOrders: false }))
  },

  refreshAll() {
    this.loadCredits()
    this.loadPackages()
    this.loadOrders()
  },

  createOrder(e) {
    const packageId = e.currentTarget.dataset.id
    wx.showLoading({ title: '创建订单' })
    api
      .createOrder(packageId)
      .then((res) => {
        wx.hideLoading()
        // 兼容后端返回 { order, paymentUrl } 或直接返回订单
        const order = res && res.order ? res.order : res
        this.setData({
          pending: normalizeOrder(order),
          payVisible: true
        })
        this.loadOrders()
      })
      .catch(() => wx.hideLoading())
  },

  openPay(e) {
    const index = e.currentTarget.dataset.index
    this.setData({
      pending: this.data.orders[index],
      payVisible: true
    })
  },

  closePay() {
    if (this.data.paying) return
    this.setData({ payVisible: false, pending: null })
  },

  confirmPay() {
    const orderNo = this.data.pending && this.data.pending.orderNo
    if (!orderNo) return
    this.setData({ paying: true })
    api
      .sandboxPay(orderNo)
      .then(() => {
        this.setData({
          paying: false,
          payVisible: false,
          pending: null
        })
        wx.showToast({ title: '支付成功，点数已到账', icon: 'success' })
        this.loadCredits()
        this.loadOrders()
      })
      .catch(() => this.setData({ paying: false }))
  },

  cancelOrder(e) {
    const orderNo = e.currentTarget.dataset.no
    wx.showModal({
      title: '取消订单',
      content: '确定取消该待支付订单吗？',
      confirmText: '取消订单',
      confirmColor: '#D70015',
      success: (res) => {
        if (!res.confirm) return
        wx.showLoading({ title: '处理中' })
        api
          .cancelOrder(orderNo)
          .then(() => {
            wx.hideLoading()
            wx.showToast({ title: '订单已取消' })
            this.loadOrders()
          })
          .catch(() => wx.hideLoading())
      }
    })
  },

  copyOrderNo(e) {
    wx.setClipboardData({ data: e.currentTarget.dataset.no })
  }
})
