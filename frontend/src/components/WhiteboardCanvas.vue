<template>
  <div class="canvas-wrapper">
    <div class="canvas-toolbar">
      <el-radio-group v-model="tool" size="small">
        <el-radio-button value="PEN">画笔</el-radio-button>
        <el-radio-button value="ERASER">橡皮擦</el-radio-button>
      </el-radio-group>

      <div class="color-picker-wrap">
        <span>颜色</span>
        <input v-model="color" type="color" :disabled="tool === 'ERASER'" />
      </div>

      <div class="width-slider">
        <span>粗细: {{ lineWidth }}px</span>
        <el-slider v-model="lineWidth" :min="1" :max="40" style="width: 120px" />
      </div>

      <el-button size="small" @click="emit('undo')">撤销</el-button>
      <el-button size="small" type="danger" plain @click="emit('clear')">清屏</el-button>
    </div>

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
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import type { WsPoint, WsStroke } from '@/utils/whiteboardReducer'

const props = defineProps<{
  strokes: WsStroke[]
}>()

const emit = defineEmits<{
  (e: 'commitStroke', payload: { tool: 'PEN' | 'ERASER'; color: string; lineWidth: number; points: WsPoint[] }): void
  (e: 'undo'): void
  (e: 'clear'): void
}>()

const canvasRef = ref<HTMLCanvasElement | null>(null)
const tool = ref<'PEN' | 'ERASER'>('PEN')
const color = ref('#1E293B')
const lineWidth = ref(4)

let drawing = false
let activePoints: WsPoint[] = []

onMounted(redrawAll)
watch(() => props.strokes, redrawAll, { deep: true })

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
  return new Promise((resolve) => {
    if (!canvasRef.value) {
      resolve(null)
      return
    }
    canvasRef.value.toBlob((blob) => resolve(blob), 'image/png')
  })
}

defineExpose({ exportPngBlob })
</script>

<style scoped>
.canvas-wrapper {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.canvas-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
  padding: 10px 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
}
.color-picker-wrap,
.width-slider {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}
.board-canvas {
  width: 100%;
  max-width: 960px;
  aspect-ratio: 16 / 9;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #ffffff;
  cursor: crosshair;
  touch-action: none;
}
</style>
