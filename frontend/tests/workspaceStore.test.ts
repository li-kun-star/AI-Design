import { describe, expect, it } from 'vitest'
import {
  applyAgentStreamEvent,
  createInitialRuntimeState,
  detectAiMention
} from '@/composables/useWorkspaceSocket'

describe('workspaceSocket helpers', () => {
  it('detects @AI mentions accurately across solo/group messages', () => {
    expect(detectAiMention('@AI 帮我生成一张海报')).toBe(true)
    expect(detectAiMention('大家觉得可以 @ai 改一下配色吗')).toBe(true)
    expect(detectAiMention('@AI助手 写一段小红书文案')).toBe(true)
    expect(detectAiMention('我发一个普通群聊消息讨论一下')).toBe(false)
    expect(detectAiMention('联系邮箱 test@ai-design.com')).toBe(false)
  })

  it('accumulates streaming text deltas, collapsible tool steps, and queue state', () => {
    const state = createInitialRuntimeState()

    applyAgentStreamEvent(state, {
      type: 'AGENT_QUEUE_UPDATED',
      agentRunning: true,
      pendingQueueSize: 2,
      maxQueueSize: 3
    })
    expect(state.agentRunning).toBe(true)
    expect(state.pendingQueueSize).toBe(2)

    applyAgentStreamEvent(state, {
      type: 'AGENT_RUN_STARTED',
      runId: 'run-1',
      triggerUserId: 1,
      triggerNickname: 'Alice'
    })
    expect(state.streamingRun?.runId).toBe('run-1')

    applyAgentStreamEvent(state, {
      type: 'AGENT_TOOL_START',
      runId: 'run-1',
      stepIndex: 1,
      toolName: 'generate_image',
      label: '正在调用生图模型...'
    })
    expect(state.streamingRun?.toolSteps).toHaveLength(1)
    expect(state.streamingRun?.toolSteps[0].status).toBe('RUNNING')

    applyAgentStreamEvent(state, {
      type: 'AGENT_TOOL_RESULT',
      runId: 'run-1',
      stepIndex: 1,
      toolName: 'generate_image',
      status: 'SUCCESS',
      summary: '已生成图片成品 v1',
      durationMs: 2100,
      artifactVersion: 1
    })
    expect(state.streamingRun?.toolSteps[0].status).toBe('SUCCESS')
    expect(state.streamingRun?.toolSteps[0].artifactVersion).toBe(1)

    applyAgentStreamEvent(state, {
      type: 'AGENT_TEXT_DELTA',
      runId: 'run-1',
      delta: '已为你生成'
    })
    applyAgentStreamEvent(state, {
      type: 'AGENT_TEXT_DELTA',
      runId: 'run-1',
      delta: '赛博风格海报 v1。'
    })
    expect(state.streamingRun?.content).toBe('已为你生成赛博风格海报 v1。')

    applyAgentStreamEvent(state, {
      type: 'AGENT_RUN_COMPLETED',
      runId: 'run-1'
    })
    expect(state.streamingRun).toBeNull()
  })
})
