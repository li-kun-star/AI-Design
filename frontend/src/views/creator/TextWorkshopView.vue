<template>
  <div class="text-workshop">
    <div class="apple-page-header">
      <div>
        <h1 class="apple-page-title">文本创意坊</h1>
        <p class="apple-page-desc">输入 1–5 个灵感关键词，快速创作温润的创意故事或高转化社媒文案。</p>
      </div>
      <span class="apple-pill apple-pill-neutral">每次生成消耗 1 点数</span>
    </div>

    <div class="workshop-grid">
      <div class="apple-card">
        <div class="field">
          <div class="field-label"><span>创作类型</span></div>
          <div class="apple-segmented full">
            <button type="button" :class="{ active: category === 'STORY' }" @click="category = 'STORY'">
              创意故事
            </button>
            <button
              type="button"
              :class="{ active: category === 'COPYWRITING' }"
              @click="category = 'COPYWRITING'"
            >
              社媒文案
            </button>
          </div>
        </div>

        <div class="field">
          <div class="field-label">
            <span>灵感关键词</span>
            <span class="field-hint tabular">{{ keywords.length }} / 5 个（单个 ≤ 20 字）</span>
          </div>
          <div class="keyword-input-row">
            <el-input
              v-model="keywordInput"
              placeholder="输入关键词后按回车或点击添加"
              maxlength="20"
              @keyup.enter="addKeyword"
            />
            <button type="button" class="apple-btn apple-btn-secondary add-kw-btn" @click="addKeyword">
              添加
            </button>
          </div>
          <div v-if="keywords.length > 0" class="tag-list">
            <span v-for="(kw, idx) in keywords" :key="kw + idx" class="kw-pill">
              {{ kw }}
              <button type="button" aria-label="移除关键词" @click="removeKeyword(idx)">×</button>
            </span>
          </div>
          <div class="preset-kw-row">
            <span class="preset-label">灵感推荐：</span>
            <button
              v-for="preset in quickPresets"
              :key="preset"
              type="button"
              class="sample-chip"
              @click="quickAddKeyword(preset)"
            >
              + {{ preset }}
            </button>
          </div>
        </div>

        <div class="field">
          <div class="field-label">
            <span>补充语境（可选）</span>
            <span class="field-hint tabular">{{ contextNote.length }} / 100</span>
          </div>
          <el-input
            v-model="contextNote"
            type="textarea"
            :rows="3"
            maxlength="100"
            placeholder="例如：面向年轻设计师群体的克制温暖叙事风格"
          />
        </div>

        <el-button
          type="primary"
          size="large"
          :loading="generating"
          :disabled="keywords.length === 0"
          class="generate-btn"
          @click="handleGenerate"
        >
          生成创意内容 · 消耗 1 点数
        </el-button>
      </div>

      <div class="apple-card paper-card">
        <div class="apple-card-header paper-header">
          <div>
            <h2 class="apple-card-title">创作稿纸</h2>
            <p class="apple-card-subtitle">支持直接润色编辑，满意后可保存至个人作品库</p>
          </div>
          <div v-if="generatedText" class="result-actions">
            <button
              type="button"
              class="apple-btn apple-btn-sm apple-btn-secondary"
              :disabled="generating"
              @click="handleGenerate"
            >
              重新生成
            </button>
            <button type="button" class="apple-btn apple-btn-sm apple-btn-secondary" @click="copyText">
              复制
            </button>
            <button type="button" class="apple-btn apple-btn-sm apple-btn-primary" @click="openSaveModal">
              保存到作品
            </button>
          </div>
        </div>

        <template v-if="generatedText">
          <textarea
            v-model="generatedText"
            class="paper-editor"
            maxlength="5000"
            placeholder="在这里继续润色你的内容…"
          />
          <div class="paper-footer">
            <span>类型：{{ category === 'STORY' ? '创意故事' : '社媒文案' }}</span>
            <span class="tabular">{{ generatedText.length }} / 5000 字</span>
          </div>
        </template>

        <div v-else class="empty-paper">
          <div class="empty-icon">
            <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">
              <path d="M12 20h9" />
              <path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z" />
            </svg>
          </div>
          <div class="empty-title">空白稿纸已就绪</div>
          <p class="empty-desc">在左侧添加 1–5 个灵感关键词并点击生成，AI 将为你撰写故事或社媒文案</p>
        </div>
      </div>
    </div>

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

const quickPresets = ['晨雾', '独立书店', '极简美学', '老式电车']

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

function quickAddKeyword(kw: string) {
  if (keywords.value.length >= 5) {
    ElMessage.warning('最多添加 5 个关键词')
    return
  }
  if (!keywords.value.includes(kw)) {
    keywords.value.push(kw)
  }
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
.workshop-grid {
  display: grid;
  grid-template-columns: 420px 1fr;
  gap: 22px;
  align-items: start;
}

.field {
  margin-bottom: 20px;
}

.field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-primary);
  margin-bottom: 8px;
}

.field-hint {
  font-size: 12px;
  font-weight: 400;
  color: var(--ink-tertiary);
}

.keyword-input-row {
  display: flex;
  gap: 8px;
}

.add-kw-btn {
  border-radius: var(--radius-sm);
  padding: 0 16px;
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 10px;
}

.kw-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 9px 5px 12px;
  background: var(--bg-surface-secondary);
  border-radius: var(--radius-pill);
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-primary);
}

.kw-pill button {
  border: none;
  background: rgba(0, 0, 0, 0.08);
  color: var(--ink-secondary);
  width: 17px;
  height: 17px;
  border-radius: 50%;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  padding: 0;
}

.kw-pill button:hover {
  background: rgba(0, 0, 0, 0.16);
  color: var(--ink-primary);
}

.preset-kw-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px;
  margin-top: 12px;
}

.preset-label {
  font-size: 12px;
  color: var(--ink-tertiary);
}

.sample-chip {
  border: 1px solid var(--border-hairline);
  background: var(--bg-surface);
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  font-size: 12px;
  color: var(--ink-secondary);
  cursor: pointer;
  transition: all 0.16s;
}

.sample-chip:hover {
  color: var(--ink-primary);
  border-color: var(--border-subtle);
}

.generate-btn {
  width: 100%;
  height: 44px;
  margin-top: 4px;
}

.paper-header {
  flex-wrap: wrap;
}

.result-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.paper-editor {
  width: 100%;
  min-height: 360px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-md);
  background: #fcfcfe;
  padding: 22px 24px;
  font-size: 15px;
  line-height: 1.85;
  color: var(--ink-primary);
  outline: none;
  resize: vertical;
  transition: all 0.18s var(--ease-apple);
}

.paper-editor:focus {
  border-color: var(--accent);
  background: var(--bg-surface);
  box-shadow: 0 0 0 3.5px rgba(0, 113, 227, 0.1);
}

.paper-footer {
  display: flex;
  justify-content: space-between;
  margin-top: 10px;
  font-size: 12px;
  color: var(--ink-tertiary);
}

.empty-paper {
  border-radius: var(--radius-md);
  border: 1px solid var(--border-hairline);
  background: var(--bg-surface-tertiary);
  padding: 82px 24px;
  text-align: center;
}

.empty-icon {
  width: 56px;
  height: 56px;
  border-radius: 16px;
  background: var(--bg-surface);
  color: var(--ink-secondary);
  box-shadow: var(--shadow-card);
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto 14px;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ink-primary);
}

.empty-desc {
  font-size: 13.5px;
  color: var(--ink-secondary);
  margin: 6px 0 0;
}

@media (max-width: 1024px) {
  .workshop-grid {
    grid-template-columns: 1fr;
  }
}
</style>
