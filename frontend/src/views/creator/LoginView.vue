<template>
  <div class="auth-page">
    <div class="auth-card">
      <div class="auth-logo">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
          <path d="M12 3l2.6 6.4L21 12l-6.4 2.6L12 21l-2.6-6.4L3 12l6.4-2.6L12 3z" />
        </svg>
      </div>

      <div class="auth-header">
        <h1>AI-Design 创意工坊</h1>
        <p>新用户注册即赠 20 创意点数</p>
      </div>

      <div class="apple-segmented full mode-switch">
        <button type="button" :class="{ active: mode === 'login' }" @click="mode = 'login'">登录</button>
        <button type="button" :class="{ active: mode === 'register' }" @click="mode = 'register'">注册账号</button>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="3-32 位字母、数字或下划线" maxlength="32" size="large" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="6-32 位密码"
            show-password
            maxlength="32"
            size="large"
          />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" size="large" class="submit-btn">
          {{ mode === 'login' ? '立即登录' : '注册并领取 20 点数' }}
        </el-button>
      </el-form>

      <div class="auth-footer">
        <router-link to="/gallery" class="primary-link">先逛逛灵感画廊 →</router-link>
        <router-link to="/admin/login" class="muted-link">管理员入口</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import { extractErrorMessage } from '@/api/client'

const router = useRouter()
const route = useRoute()
const auth = useCreatorAuthStore()

const mode = ref<'login' | 'register'>('login')
const loading = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  username: '',
  password: ''
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 32, message: '用户名长度需为 3-32 位', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '仅支持字母、数字和下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度需为 6-32 位', trigger: 'blur' }
  ]
}

async function onSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    if (mode.value === 'login') {
      await auth.login(form.username, form.password)
      ElMessage.success('登录成功')
    } else {
      await auth.register(form.username, form.password)
      ElMessage.success('注册成功，已赠送 20 点数')
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/workspace'
    router.push(redirect)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at 50% 0%, #ffffff 0%, #f5f5f7 68%);
  padding: 24px;
}

.auth-card {
  width: 100%;
  max-width: 416px;
  background: var(--bg-surface);
  border-radius: 24px;
  padding: 36px 34px 30px;
  box-shadow: 0 18px 50px rgba(0, 0, 0, 0.07), 0 0 0 1px rgba(0, 0, 0, 0.05);
}

.auth-logo {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: var(--ink-primary);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto 18px;
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.14);
}

.auth-header {
  text-align: center;
  margin-bottom: 24px;
}

.auth-header h1 {
  margin: 0 0 6px;
  font-size: 23px;
  font-weight: 600;
  letter-spacing: -0.025em;
  color: var(--ink-primary);
}

.auth-header p {
  margin: 0;
  color: var(--ink-secondary);
  font-size: 13.5px;
}

.mode-switch {
  margin-bottom: 22px;
}

.submit-btn {
  width: 100%;
  margin-top: 8px;
  height: 44px;
  font-size: 15px !important;
  font-weight: 600 !important;
}

.auth-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 22px;
  padding-top: 16px;
  border-top: 1px solid var(--border-hairline);
  font-size: 13px;
}

.primary-link {
  color: var(--accent);
  text-decoration: none;
  font-weight: 500;
}

.primary-link:hover {
  text-decoration: underline;
}

.muted-link {
  color: var(--ink-secondary);
  text-decoration: none;
}

.muted-link:hover {
  color: var(--ink-primary);
}
</style>
