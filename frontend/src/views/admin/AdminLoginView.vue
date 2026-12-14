<template>
  <div class="admin-auth-page">
    <div class="admin-auth-card">
      <div class="auth-logo">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
          <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" />
        </svg>
      </div>

      <div class="auth-header">
        <h1>运营管理中心</h1>
        <p>请使用管理员凭据登录 AI-Design 后台</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="管理员账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入管理员用户名" size="large" />
        </el-form-item>
        <el-form-item label="安全密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            show-password
            size="large"
          />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" size="large" class="submit-btn">
          进入管理后台
        </el-button>
      </el-form>

      <div class="auth-footer">
        <router-link to="/login">← 返回创作者登录</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAdminAuthStore } from '@/stores/adminAuth'
import { extractErrorMessage } from '@/api/client'

const router = useRouter()
const route = useRoute()
const adminAuth = useAdminAuthStore()

const loading = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  password: ''
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入管理员账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function onSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await adminAuth.login(form.username, form.password)
    ElMessage.success('后台登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/admin/dashboard'
    router.push(redirect)
  } catch (err) {
    ElMessage.error(extractErrorMessage(err))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.admin-auth-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at 50% 0%, #ffffff 0%, #f5f5f7 68%);
  padding: 24px;
}

.admin-auth-card {
  width: 100%;
  max-width: 410px;
  background: var(--bg-surface);
  border-radius: 24px;
  padding: 36px 34px 30px;
  box-shadow: 0 18px 50px rgba(0, 0, 0, 0.07), 0 0 0 1px rgba(0, 0, 0, 0.05);
}

.auth-logo {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: var(--bg-surface-secondary);
  color: var(--ink-primary);
  box-shadow: inset 0 0 0 1px var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto 18px;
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

.submit-btn {
  width: 100%;
  margin-top: 8px;
  height: 44px;
  background-color: var(--ink-primary) !important;
  border-color: var(--ink-primary) !important;
  font-size: 15px !important;
  font-weight: 600 !important;
}

.submit-btn:hover {
  background-color: #2c2c2e !important;
  border-color: #2c2c2e !important;
}

.auth-footer {
  margin-top: 22px;
  padding-top: 16px;
  border-top: 1px solid var(--border-hairline);
  text-align: center;
  font-size: 13px;
}

.auth-footer a {
  color: var(--accent);
  text-decoration: none;
  font-weight: 500;
}

.auth-footer a:hover {
  text-decoration: underline;
}
</style>
