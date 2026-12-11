<template>
  <div class="admin-auth-page">
    <el-card class="admin-auth-card">
      <div class="auth-header">
        <h2>AI-Design 管理后台</h2>
        <p>请使用管理员账号登录</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="管理员账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入管理员用户名" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%">
          登录后台
        </el-button>
      </el-form>

      <div class="auth-footer">
        <router-link to="/login">返回创作者登录</router-link>
      </div>
    </el-card>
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
  background: #0f172a;
  padding: 20px;
}
.admin-auth-card {
  width: 100%;
  max-width: 400px;
}
.auth-header {
  text-align: center;
  margin-bottom: 20px;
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
  margin-top: 16px;
  text-align: center;
  font-size: 13px;
}
.auth-footer a {
  color: #4f46e5;
  text-decoration: none;
}
</style>
