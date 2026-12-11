<template>
  <div class="text-workshop">
    <el-row :gutter="20">
      <el-col :xs="24" :lg="10">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>AI 文本创意坊</span>
              <el-tag type="info">每次生成消耗 1 点数</el-tag>
            </div>
          </template>

          <el-form label-position="top">
            <el-form-item label="创作类型">
              <el-radio-group v-model="category">
                <el-radio-button value="STORY">创意故事 (STORY)</el-radio-button>
                <el-radio-button value="COPYWRITING">社媒文案 (COPYWRITING)</el-radio-button>
              </el-radio-group>
            </el-form-item>

            <el-form-item label="关键词 (1-5 个，单个不超过 20 字)">
              <div class="keyword-input-row">
                <el-input
                  v-model="keywordInput"
                  placeholder="输入关键词后按回车或点击添加"
                  maxlength="20"
                  @keyup.enter="addKeyword"
                />
                <el-button @click="addKeyword">添加</el-button>
              </div>
              <div class="tag-list">
                <el-tag
                  v-for="(kw, idx) in keywords"
                  :key="kw + idx"
                  closable
                  @close="removeKeyword(idx)"
                >
                  {{ kw }}
                </el-tag>
              </div>
            </el-form-item>

            <el-form-item label="补充说明（可选，最多 100 字）">
              <el-input
                v-model="contextNote"
                type="textarea"
                :rows="3"
                maxlength="100"
                show-word-limit
                placeholder="例如：面向年轻设计师群体的温暖治愈风格"
              />
            </el-form-item>

            <el-button
              type="primary"
              :loading="generating"
              :disabled="keywords.length === 0"
              style="width: 100%"
              @click="handleGenerate"
            >
              生成创意内容 (1 点数)
            </el-button>
          </el-form>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="14">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>生成结果</span>
              <div v-if="generatedText" class="result-actions">
                <el-button size="small" @click="handleGenerate" :loading="generating">重新生成</el-button>
                <el-button size="small" @click="copyText">复制内容</el-button>
                <el-button size="small" type="success" @click="openSaveModal">保存到我的作品</el-button>
              </div>
            </div>
          </template>

          <el-input
            v-if="generatedText"
            v-model="generatedText"
            type="textarea"
            :rows="14"
            maxlength="5000"
            show-word-limit
          />
          <el-empty v-else description="输入关键词并点击生成，AI 将为您创作故事或社媒文案" />
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="saveOpen" title="保存文本作品" width="420px">
      <el-form label-position="top">
        <el-form-item label="作品标题">
          <el-input v-model="saveTitle" maxlength="100" placeholder="请输入作品标题" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="saveOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">确认保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { generateTextCreative } from '@/api/studio'
import { saveTextWork } from '@/api/works'
import { extractErrorMessage } from '@/api/client'
import { useCreatorAuthStore } from '@/stores/creatorAuth'
import type { TextCategory } from '@/types/api'

const auth = useCreatorAuthStore()

const category = ref<TextCategory>('STORY')
const keywordInput = ref('')
const keywords = ref<string[]>([])
const contextNote = ref('')
const generatedText = ref('')
const generating = ref(false)

const saveOpen = ref(false)
const saveTitle = ref('')
const saving = ref(false)

function addKeyword() {
  const kw = keywordInput.value.trim()
  if (!kw) return
  if (kw.length > 20) {
    ElMessage.warning('单个关键词长度不能超过 20 字')
    return
  }
  if (keywords.value.length >= 5) {
    ElMessage.warning('最多添加 5 个关键词')
    return
  }
  if (!keywords.value.includes(kw)) {
    keywords.value.push(kw)
  }
  keywordInput.value = ''
}

function removeKeyword(idx: number) {
  keywords.value.splice(idx, 1)
}

async function handleGenerate() {
  if (keywords.value.length < 1 || keywords.value.length > 5) {
    ElMessage.warning('请先添加 1-5 个关键词')
    return
  }
  generating.value = true
  try {
    const res = await generateTextCreative({
      category: category.value,
      keywords: keywords.value,
      contextNote: contextNote.value.trim() || undefined
    })
    generatedText.value = res.textContent
    auth.updateCredits(res.remainingCredits)
    ElMessage.success('生成完成')
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '生成失败'))
  } finally {
    generating.value = false
  }
}

async function copyText() {
  if (!generatedText.value) return
  try {
    await navigator.clipboard.writeText(generatedText.value)
    ElMessage.success('已复制到剪贴板')
  } catch {
    ElMessage.warning('浏览器不支持剪贴板写入，请手动复制')
  }
}

function openSaveModal() {
  saveTitle.value = keywords.value.join(' · ') || '创意文本作品'
  saveOpen.value = true
}

async function handleSave() {
  const title = saveTitle.value.trim()
  if (!title) {
    ElMessage.warning('请输入作品标题')
    return
  }
  saving.value = true
  try {
    await saveTextWork({
      title,
      category: category.value,
      keywords: keywords.value,
      textContent: generatedText.value
    })
    ElMessage.success('已保存至我的作品')
    saveOpen.value = false
  } catch (err) {
    ElMessage.error(extractErrorMessage(err, '保存失败'))
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}
.keyword-input-row {
  display: flex;
  gap: 8px;
  width: 100%;
}
.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}
.result-actions {
  display: flex;
  gap: 8px;
}
</style>
