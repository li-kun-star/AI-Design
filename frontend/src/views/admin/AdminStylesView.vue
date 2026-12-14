<template>
  <div class="admin-styles-page">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">艺术风格模板</h1>
        <p class="apple-page-desc">管理创作者风格迁移工坊可见的模板列表、排序权重与风格提示词。</p>
      </div>
      <el-button type="primary" @click="openCreate">+ 新增风格模板</el-button>
    </div>

    <div class="apple-card-table">
      <el-table v-loading="loading" :data="styles" stripe>
        <el-table-column prop="id" label="ID" width="72">
          <template #default="{ row }">
            <span class="tabular muted-text">#{{ row.id }}</span>
          </template>
        </el-table-column>
        <el-table-column label="封面" width="96">
          <template #default="{ row }">
            <div class="cover">
              <img v-if="row.coverImageUrl" :src="row.coverImageUrl" :alt="row.name" />
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="140">
          <template #default="{ row }">
            <strong>{{ row.name }}</strong>
          </template>
        </el-table-column>
        <el-table-column prop="stylePrompt" label="风格描述" min-width="260" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="muted-text">{{ row.stylePrompt }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="80">
          <template #default="{ row }">
            <span class="tabular">{{ row.sortOrder }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="105">
          <template #default="{ row }">
            <span class="apple-pill" :class="row.status === 'ENABLED' ? 'apple-pill-green' : 'apple-pill-neutral'">
              <span class="status-dot" :class="row.status === 'ENABLED' ? 'dot-green' : 'dot-gray'" />
              {{ row.status === 'ENABLED' ? '启用' : '停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" min-width="175">
          <template #default="{ row }">
            <span class="tabular muted-text">{{ new Date(row.updatedAt).toLocaleString() }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right" align="right">
          <template #default="{ row }">
            <button type="button" class="apple-btn apple-btn-xs apple-btn-secondary" @click="openEdit(row)">
              编辑
            </button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && styles.length === 0" description="暂无风格模板" />
    </div>

    <el-dialog v-model="dialogOpen" :title="form.id ? '编辑风格模板' : '新增风格模板'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="模板名称" prop="name">
          <el-input v-model="form.name" maxlength="64" show-word-limit placeholder="例如：赛博霓虹" />
        </el-form-item>
        <el-form-item label="封面图地址" prop="coverImageUrl">
          <el-input v-model="form.coverImageUrl" maxlength="255" placeholder="/api/files/covers/cyber-neon.svg" />
        </el-form-item>
        <el-form-item label="风格描述 Prompt" prop="stylePrompt">
          <el-input
            v-model="form.stylePrompt"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="用于 AI 风格迁移的风格提示指引"
          />
        </el-form-item>
        <div class="inline-fields">
          <el-form-item label="排序权重" prop="sortOrder">
            <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
          </el-form-item>
          <el-form-item label="启用状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio-button value="ENABLED">启用</el-radio-button>
              <el-radio-button value="DISABLED">停用</el-radio-button>
            </el-radio-group>
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSubmit">保存模板</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import {
  createAdminStyle,
  fetchAdminStyles,
  updateAdminStyle,
  type StyleTemplatePayload
} from '@/api/admin'
import { extractErrorMessage, isSessionExpiredError } from '@/api/client'
import type { StyleStatus, StyleTemplate } from '@/types/api'

interface StyleForm {
  id: number | null
  name: string
  coverImageUrl: string
  stylePrompt: string
  sortOrder: number
  status: StyleStatus
}

const loading = ref(false)
const saving = ref(false)
const styles = ref<StyleTemplate[]>([])
const dialogOpen = ref(false)
const formRef = ref<FormInstance>()

const form = reactive<StyleForm>({
  id: null,
  name: '',
  coverImageUrl: '',
  stylePrompt: '',
  sortOrder: 0,
  status: 'ENABLED'
})

const rules: FormRules = {
  name: [
    { required: true, message: '请输入名称', trigger: 'blur' },
    { max: 64, message: '名称不能超过 64 字', trigger: 'blur' }
  ],
  coverImageUrl: [{ required: true, message: '请输入封面图地址', trigger: 'blur' }],
  stylePrompt: [{ required: true, message: '请输入风格描述', trigger: 'blur' }],
  sortOrder: [{ required: true, message: '请输入排序权重', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

onMounted(loadStyles)

async function loadStyles() {
  loading.value = true
  try {
    styles.value = await fetchAdminStyles()
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '加载风格模板失败'))
    }
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.id = null
  form.name = ''
  form.coverImageUrl = ''
  form.stylePrompt = ''
  form.sortOrder = styles.value.length
  form.status = 'ENABLED'
  formRef.value?.clearValidate()
}

function openCreate() {
  resetForm()
  dialogOpen.value = true
}

function openEdit(style: StyleTemplate) {
  form.id = style.id
  form.name = style.name
  form.coverImageUrl = style.coverImageUrl
  form.stylePrompt = style.stylePrompt
  form.sortOrder = style.sortOrder
  form.status = style.status
  formRef.value?.clearValidate()
  dialogOpen.value = true
}

async function handleSubmit() {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  const payload: StyleTemplatePayload = {
    name: form.name.trim(),
    coverImageUrl: form.coverImageUrl.trim(),
    stylePrompt: form.stylePrompt.trim(),
    sortOrder: form.sortOrder,
    status: form.status
  }

  saving.value = true
  try {
    if (form.id) {
      await updateAdminStyle(form.id, payload)
      ElMessage.success('风格模板已更新')
    } else {
      await createAdminStyle(payload)
      ElMessage.success('风格模板已创建')
    }
    dialogOpen.value = false
    await loadStyles()
  } catch (err) {
    if (!isSessionExpiredError(err)) {
      ElMessage.error(extractErrorMessage(err, '保存风格模板失败'))
    }
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.cover {
  width: 60px;
  height: 38px;
  border-radius: 8px;
  overflow: hidden;
  background: var(--bg-surface-secondary);
}

.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.muted-text {
  color: var(--ink-secondary);
}

.inline-fields {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
</style>
