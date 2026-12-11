<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <div class="auth-header">
        <h2>AI-Design 创作者中心</h2>
        <p>新用户注册即赠 20 创意点数</p>
      </div>

      <el-tabs v-model="mode" stretch>
        <el-tab-pane label="登录" name="login" />
        <el-tab-pane label="注册" name="register" />
      </el-tabs>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="3-32位字母、数字或下划线" maxlength="32" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="6-32位密码" show-password maxlength="32" />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%; margin-top: 8px">
          {{ mode === 'login' ? '立即登录' : '注册并领取 20 点数' }}
        </el-button>
      </el-form>

      <div class="auth-footer">
        <router-link to="/gallery">先逛逛灵感画廊</router-link>
        <router-link to="/admin/login">管理员入口</router-link>
      </div>
    </el-card>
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
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/studio'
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
  background: linear-gradient(135deg, #eef2ff 0%, #e0f2fe 100%);
  padding: 20px;
}
.auth-card {
  width: 100%;
  max-width: 420px;
}
.auth-header {
  text-align: center;
  margin-bottom: 16px;
}
.auth-header h2 {
  margin: 0 0 6px;
}
.auth-header p {
  margin: 0;
  color: #64748b;
  font-size: 14px;
}
.auth-footer {
  display: flex;
  justify-content: space-between;
  margin-top: 16px;
  font-size: 13px;
}
.auth-footer a {
  color: #4f46e5;
  text-decoration: none;
}
</style>
