<template>
  <div class="canvas-stage">
    <div class="canvas-surface">
      <canvas
        ref="canvasRef"
        width="960"
        height="540"
        class="board-canvas"
        @pointerdown="startDrawing"
        @pointermove="moveDrawing"
        @pointerup="endDrawing"
        @pointerleave="endDrawing"
      />
      <div class="dot-grid-overlay" aria-hidden="true" />
    </div>

    <!-- Floating Apple Freeform-inspired Bottom Dock -->
    <div class="freeform-dock">
      <div class="apple-segmented pill">
        <button type="button" :class="{ active: tool === 'PEN' }" @click="tool = 'PEN'">画笔</button>
        <button type="button" :class="{ active: tool === 'ERASER' }" @click="tool = 'ERASER'">橡皮擦</button>
      </div>

      <span class="dock-sep" />

      <div class="color-dots">
        <button
          v-for="preset in presetColors"
          :key="preset.hex"
          type="button"
          class="color-dot"
          :class="{ active: tool === 'PEN' && color.toLowerCase() === preset.hex.toLowerCase() }"
          :style="{ backgroundColor: preset.hex }"
          :title="preset.label"
          @click="selectPresetColor(preset.hex)"
        />
        <label class="custom-color-wrap" title="自定义颜色">
          <input v-model="color" type="color" :disabled="tool === 'ERASER'" @input="tool = 'PEN'" />
        </label>
      </div>

      <span class="dock-sep" />

      <div class="width-control">
        <span class="width-label">粗细</span>
        <input v-model.number="lineWidth" type="range" min="1" max="40" class="range-slider" />
        <span class="width-val tabular">{{ lineWidth }}px</span>
      </div>

      <span class="dock-sep" />

      <div class="dock-actions">
        <button type="button" class="apple-btn apple-btn-xs apple-btn-ghost" @click="emit('undo')">撤销</button>
        <button type="button" class="apple-btn apple-btn-xs apple-btn-danger-soft" @click="emit('clear')">清屏</button>
        <button
          v-if="backgroundUrl"
          type="button"
          class="apple-btn apple-btn-xs apple-btn-secondary"
          @click="emit('clearBackground')"
        >
          移除底图
        </button>
        <button
          type="button"
          class="apple-btn apple-btn-xs apple-btn-success-soft"
          @click="emit('saveSnapshot')"
        >
          保存快照
        </button>
      </div>
    </div>

    <p class="canvas-hint">
      在右侧成品上点击「载入到白板修改」即可直接圈画批注；画布有内容时发送给 AI 会自动附带白板画面作为多模态上下文。
    </p>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { WsPoint, WsStroke } from '@/utils/whiteboardReducer'

const props = defineProps<{
  strokes: WsStroke[]
  backgroundUrl: string | null
}>()

const emit = defineEmits<{
  (e: 'commitStroke', payload: { tool: 'PEN' | 'ERASER'; color: string; lineWidth: number; points: WsPoint[] }): void
  (e: 'undo'): void
  (e: 'clear'): void
  (e: 'clearBackground'): void
  (e: 'saveSnapshot'): void
}>()

const presetColors = [
  { hex: '#FF3B30', label: '珊瑚红（圈画推荐）' },
  { hex: '#1D1D1F', label: '石墨黑' },
  { hex: '#0071E3', label: '系统蓝' },
  { hex: '#34C759', label: '青翠绿' },
  { hex: '#FF9500', label: '琥珀橙' }
]

const canvasRef = ref<HTMLCanvasElement | null>(null)
const tool = ref<'PEN' | 'ERASER'>('PEN')
const color = ref('#FF3B30')
const lineWidth = ref(5)

const hasContent = computed(() => props.strokes.length > 0 || Boolean(props.backgroundUrl))

let drawing = false
let activePoints: WsPoint[] = []
let loadedBgImage: HTMLImageElement | null = null
let loadedBgSrc: string | null = null

onMounted(() => loadBackgroundAndRedraw(props.backgroundUrl))
watch(() => props.strokes, redrawAll, { deep: true })
watch(
  () => props.backgroundUrl,
  (nextUrl) => loadBackgroundAndRedraw(nextUrl)
)

function loadBackgroundAndRedraw(url: string | null) {
  if (!url) {
    loadedBgImage = null
    loadedBgSrc = null
    redrawAll()
    return
  }
  if (loadedBgSrc === url && loadedBgImage?.complete) {
    redrawAll()
    return
  }
  const img = new Image()
  img.crossOrigin = 'anonymous'
  img.onload = () => {
    loadedBgImage = img
    loadedBgSrc = url
    redrawAll()
  }
  img.onerror = () => {
    loadedBgImage = null
    loadedBgSrc = null
    redrawAll()
  }
  img.src = url
}

function selectPresetColor(hex: string) {
  color.value = hex
  tool.value = 'PEN'
}

function getCoords(event: PointerEvent): WsPoint {
  const canvas = canvasRef.value!
  const rect = canvas.getBoundingClientRect()
  const scaleX = canvas.width / rect.width
  const scaleY = canvas.height / rect.height
  return {
    x: Number(((event.clientX - rect.left) * scaleX).toFixed(2)),
    y: Number(((event.clientY - rect.top) * scaleY).toFixed(2))
  }
}

function startDrawing(event: PointerEvent) {
  drawing = true
  activePoints = [getCoords(event)]
}

function moveDrawing(event: PointerEvent) {
  if (!drawing) return
  const pt = getCoords(event)
  activePoints.push(pt)
  drawSegment(activePoints[activePoints.length - 2], pt, tool.value, color.value, lineWidth.value)
}

function endDrawing() {
  if (!drawing) return
  drawing = false
  if (activePoints.length > 0) {
    emit('commitStroke', {
      tool: tool.value,
      color: tool.value === 'ERASER' ? '#FFFFFF' : color.value,
      lineWidth: lineWidth.value,
      points: activePoints.slice(0, 2000)
    })
  }
  activePoints = []
}

function drawSegment(
  from: WsPoint,
  to: WsPoint,
  strokeTool: 'PEN' | 'ERASER',
  strokeColor: string,
  width: number
) {
  const ctx = canvasRef.value?.getContext('2d')
  if (!ctx) return
  ctx.save()
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
  ctx.strokeStyle = strokeTool === 'ERASER' ? '#FFFFFF' : strokeColor
  ctx.lineWidth = width
  ctx.beginPath()
  ctx.moveTo(from.x, from.y)
  ctx.lineTo(to.x, to.y)
  ctx.stroke()
  ctx.restore()
}

function redrawAll() {
  const canvas = canvasRef.value
  const ctx = canvas?.getContext('2d')
  if (!canvas || !ctx) return

  ctx.fillStyle = '#FFFFFF'
  ctx.fillRect(0, 0, canvas.width, canvas.height)

  if (loadedBgImage && loadedBgImage.naturalWidth > 0 && loadedBgImage.naturalHeight > 0) {
    const scale = Math.min(
      canvas.width / loadedBgImage.naturalWidth,
      canvas.height / loadedBgImage.naturalHeight
    )
    const drawW = loadedBgImage.naturalWidth * scale
    const drawH = loadedBgImage.naturalHeight * scale
    const dx = (canvas.width - drawW) / 2
    const dy = (canvas.height - drawH) / 2
    ctx.drawImage(loadedBgImage, dx, dy, drawW, drawH)
  }

  for (const stroke of props.strokes) {
    if (stroke.points.length === 0) continue
    ctx.save()
    ctx.lineCap = 'round'
    ctx.lineJoin = 'round'
    ctx.strokeStyle = stroke.tool === 'ERASER' ? '#FFFFFF' : stroke.color
    ctx.lineWidth = stroke.lineWidth
    ctx.beginPath()
    ctx.moveTo(stroke.points[0].x, stroke.points[0].y)
    if (stroke.points.length === 1) {
      ctx.lineTo(stroke.points[0].x + 0.1, stroke.points[0].y + 0.1)
    } else {
      for (let i = 1; i < stroke.points.length; i++) {
        ctx.lineTo(stroke.points[i].x, stroke.points[i].y)
      }
    }
    ctx.stroke()
    ctx.restore()
  }
}

function exportPngBlob(): Promise<Blob | null> {
  redrawAll()
  return new Promise((resolve) => {
    if (!canvasRef.value) {
      resolve(null)
      return
    }
    canvasRef.value.toBlob((blob) => resolve(blob), 'image/png')
  })
}

defineExpose({ exportPngBlob, hasContent })
</script>

<style scoped>
.canvas-stage {
  position: relative;
  background: #ffffff;
  padding-bottom: 8px;
}

.canvas-surface {
  position: relative;
  width: 100%;
  overflow: hidden;
  border-radius: 14px;
  border: 1px solid var(--border-hairline);
}

.board-canvas {
  width: 100%;
  aspect-ratio: 16 / 9;
  display: block;
  background: #ffffff;
  cursor: crosshair;
  touch-action: none;
}

.dot-grid-overlay {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image: radial-gradient(rgba(0, 0, 0, 0.08) 1px, transparent 1px);
  background-size: 20px 20px;
}

.freeform-dock {
  margin: 12px auto 0;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 7px 14px;
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: saturate(180%) blur(20px);
  -webkit-backdrop-filter: saturate(180%) blur(20px);
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.09), 0 0 0 1px rgba(0, 0, 0, 0.06);
  width: fit-content;
  max-width: 100%;
}

.dock-sep {
  width: 1px;
  height: 18px;
  background: var(--border-subtle);
}

.color-dots {
  display: flex;
  align-items: center;
  gap: 6px;
}

.color-dot {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
  transition: transform 0.15s;
  padding: 0;
}

.color-dot:hover {
  transform: scale(1.15);
}

.color-dot.active {
  box-shadow: 0 0 0 2px #ffffff, 0 0 0 3.5px var(--accent);
}

.custom-color-wrap {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.custom-color-wrap input {
  width: 28px;
  height: 28px;
  border: none;
  padding: 0;
  background: transparent;
  cursor: pointer;
}

.width-control {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ink-secondary);
}

.range-slider {
  -webkit-appearance: none;
  appearance: none;
  width: 72px;
  height: 4px;
  border-radius: 99px;
  background: rgba(0, 0, 0, 0.12);
  outline: none;
}

.range-slider::-webkit-slider-thumb {
  -webkit-appearance: none;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  background: #ffffff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.25), 0 0 0 1px rgba(0, 0, 0, 0.06);
  cursor: pointer;
}

.width-val {
  min-width: 30px;
  font-weight: 600;
  color: var(--ink-primary);
}

.dock-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.canvas-hint {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--ink-tertiary);
  text-align: center;
}
</style>
