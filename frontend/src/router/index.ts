import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import { useAdminAuthStore } from '@/stores/adminAuth'

export const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'CreatorLogin',
    component: () => import('@/views/creator/LoginView.vue'),
    meta: { portal: 'creator', guestOnly: true }
  },
  {
    path: '/',
    component: () => import('@/layouts/CreatorLayout.vue'),
    children: [
      {
        path: '',
        redirect: '/studio'
      },
      {
        path: 'studio',
        name: 'Studio',
        component: () => import('@/views/creator/StudioView.vue'),
        meta: { portal: 'creator', requiresAuth: true }
      },
      {
        path: 'text-workshop',
        name: 'TextWorkshop',
        component: () => import('@/views/creator/TextWorkshopView.vue'),
        meta: { portal: 'creator', requiresAuth: true }
      },
      {
        path: 'whiteboard',
        name: 'Whiteboard',
        component: () => import('@/views/creator/WhiteboardView.vue'),
        meta: { portal: 'creator', requiresAuth: true }
      },
      {
        path: 'gallery',
        name: 'Gallery',
        component: () => import('@/views/creator/GalleryView.vue'),
        meta: { portal: 'creator', requiresAuth: false }
      },
      {
        path: 'works',
        name: 'MyWorks',
        component: () => import('@/views/creator/MyWorksView.vue'),
        meta: { portal: 'creator', requiresAuth: true }
      },
      {
        path: 'recharge',
        name: 'Recharge',
        component: () => import('@/views/creator/RechargeView.vue'),
        meta: { portal: 'creator', requiresAuth: true }
      }
    ]
  },
  {
    path: '/admin/login',
    name: 'AdminLogin',
    component: () => import('@/views/admin/AdminLoginView.vue'),
    meta: { portal: 'admin', guestOnly: true }
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { portal: 'admin', requiresAdmin: true },
    children: [
      {
        path: '',
        redirect: '/admin/dashboard'
      },
      {
        path: 'dashboard',
        name: 'AdminDashboard',
        component: () => import('@/views/admin/AdminDashboardView.vue'),
        meta: { portal: 'admin', requiresAdmin: true }
      },
      {
        path: 'users',
        name: 'AdminUsers',
        component: () => import('@/views/admin/AdminUsersView.vue'),
        meta: { portal: 'admin', requiresAdmin: true }
      },
      {
        path: 'works',
        name: 'AdminWorksReview',
        component: () => import('@/views/admin/AdminWorksReviewView.vue'),
        meta: { portal: 'admin', requiresAdmin: true }
      },
      {
        path: 'styles',
        name: 'AdminStyles',
        component: () => import('@/views/admin/AdminStylesView.vue'),
        meta: { portal: 'admin', requiresAdmin: true }
      },
      {
        path: 'orders',
        name: 'AdminOrders',
        component: () => import('@/views/admin/AdminOrdersView.vue'),
        meta: { portal: 'admin', requiresAdmin: true }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  if (to.meta.portal === 'admin') {
    const adminAuth = useAdminAuthStore()
    if (to.meta.requiresAdmin && !adminAuth.isAuthenticated) {
      return { path: '/admin/login', query: { redirect: to.fullPath } }
    }
    if (to.meta.guestOnly && adminAuth.isAuthenticated) {
      return { path: '/admin/dashboard' }
    }
    return true
  }

  const creatorAuth = useCreatorAuthStore()
  if (creatorAuth.isAuthenticated && !creatorAuth.user) {
    await creatorAuth.fetchProfile()
  }
  if (to.meta.requiresAuth && !creatorAuth.isAuthenticated) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.guestOnly && creatorAuth.isAuthenticated) {
    return { path: '/studio' }
  }
  return true
})

export default router
