# Phase 0 Research: 统一 AI 创意共创工作台、多轮智能体与灵感画廊

**Feature**: `002-agent-collab-workspace` | **Date**: 2026-12-14 | **Spec**: [spec.md](./spec.md)

---

## 1. Agent 框架选型：AgentScope Java (`agentscope-java`)

- **Decision**: 引入官方 AgentScope Java 2.0.x 模块化依赖（`io.agentscope:agentscope-core:2.0.5` 与 `io.agentscope:agentscope-extensions-model-openai:2.0.5`），基于 Java 17 + Spring Boot 3.3.5 构建多轮多模态 ReAct 智能体。
- **Rationale**:
  1. **原生 ReAct 引擎与工具调用**：`io.agentscope.core.ReActAgent` 内置 Reasoning → Acting → Observation 循环与 `maxIters(5)` 步数上限控制（直接满足 `FR-010`），配合 `Toolkit` 与 `@Tool` 注解可清晰声明 `list_style_templates`、`generate_image`、`publish_copy_version` 三个业务工具（`FR-008`）。
  2. **OpenAI 兼容多模态模型支持**：`io.agentscope.extensions.model.openai.OpenAIChatModel` 原生支持自定义 `.baseUrl(...)`（无缝对接 DeepSeek Flash 等 OpenAI 兼容多模态网关）、`.stream(true)` 流式输出，以及通过 `ImageBlock`（`Base64Source`）+ `TextBlock` 构造多模态 `Msg`（直接满足 `FR-007` 与 `FR-018`）。
  3. **响应式流式事件与观测 Hook**：`agent.stream(inputMsgs, StreamOptions)` 返回 Project Reactor `Flux<Event>`，可实时捕获推理文本增量与 `EventType.TOOL_RESULT`；同时通过 `Hook`（`PreActingEvent` / `PostReasoningEvent` / `PostActingEvent`）能够精准捕获每步工具开始/结束事件以及每步 LLM 响应的 `ChatUsage`（输入/输出/总 Token 数），完整满足 `FR-009`、`FR-027` 与 `FR-029`。
  4. **按需引入最小依赖**：仅引入 `agentscope-core` 与 `agentscope-extensions-model-openai`，不引入全量包（避免拖入未使用的 MCP/A2A/额外厂商 SDK），严格遵循项目宪法第二条「最小可用与不做额外扩展」。
- **Alternatives Considered**:
  - *Spring AI*：需要额外升级/对齐 Spring AI BOM 且用户明确要求采用 AgentScope4j（AgentScope Java）。
  - *自研原生 RestClient Function Calling 循环*：工具参数 JSON Schema 反射生成、流式 tool_call 拼装与多步 ReAct 状态维护成本高，且违背用户指定框架。

---

## 2. 多轮对话记忆与群聊上下文装载策略

- **Decision**: 每次 Agent 运行按需构建会话作用域的 `ReActAgent` 实例，从数据库 `session_messages` 加载最近窗口（默认最近 30 条用户/助手消息，含普通群聊发言）注入 AgentScope `InMemoryMemory`；协作房间消息统一以 `[发言人昵称]: 消息内容` 格式化，当前触发消息携带的上传参考图与白板快照通过 `ImageBlock` + 附件元信息注入。
- **Rationale**:
  1. 避免在 JVM 堆中长期常驻大量有状态的 `ReActAgent` 内存对象，服务重启后历史会话上下文 100% 从 MySQL 恢复（`US1-4`）。
  2. 多人协作房间中普通群聊消息不触发 AI，但持久化在 `session_messages` 中；当某成员 `@AI` 时，近期群聊讨论自然进入记忆窗口，使 Agent 理解团队共识（`FR-013`）。
  3. 仅对当前轮及最近关键图片（最多保留当前轮附带的参考图与白板快照，历史消息保留附件 ID 与文字摘要）发送 Base64 `ImageBlock`，防止多轮历史图片重复传输导致 Token 爆炸与延迟飙升。
- **Alternatives Considered**:
  - *长期内存持有每个会话的 `ReActAgent`*：重启丢失记忆且易内存泄漏，不适合持久化历史会话场景。

---

## 3. 生图工具（`generate_image`）与现有 `AiImageClient` 演进

- **Decision**: 保留并扩展现有 `AiImageClient`（继续支持 `OPENAI` / `GEMINI` / `CUSTOM` 三种协议及 `qwen-image-3.0` 默认模型），新增统一方法 `generateImage(String prompt, byte[] referenceImageBytes, String referenceExtension, String aspectRatio)`，支持**纯文生图**（无参考图）与**图生图 / 风格迁移 / 白板草图重绘**（传入参考图或白板快照）。
- **Rationale**:
  1. 原 `AiImageClient.applyStyleTransfer` 强制要求源图，无法支持对话式文生图；扩展为可选参考图后，单工具即可覆盖文生图、参考图改图、风格模板迁移、白板圈画局部重绘四类高频场景。
  2. 对 `OPENAI` 协议：无参考图时发送 `{model, prompt, size?}` 至 `/images/generations`；有参考图时附加 `image: dataUri` 走图生图/重绘；对 `GEMINI` 协议：有参考图时附带 `inline_data`，无参考图时仅发送 `text` part。
  3. 保持 `toPng` 标准化输出与 `prepareInputImage`（最长边 1024px、≤2MB）预处理逻辑，保障稳定性与导出兼容性。
- **Alternatives Considered**:
  - *拆分 `text_to_image` 与 `image_to_image` 两个工具*：增加 Agent 选择负担，单工具配合可选 `referenceImageId` 与 `styleTemplateId` 参数更简洁可靠。

---

## 4. 统一实时通信协议与单房间 FIFO `@AI` 队列

- **Decision**: 用统一 WebSocket 端点 `/ws/sessions/{sessionId}?token={jwt}` 取代原 `/ws/whiteboard/{roomCode}`，基于 Spring `TextWebSocketHandler` 与内存运行时注册表 `SessionRuntimeRegistry` 统一承载单人流式推送、多人实时群聊、白板笔迹同步与每会话串行 FIFO `@AI` 队列。
- **Rationale**:
  1. **一套通道覆盖单人与多人**：单人会话打开即连 `/ws/sessions/{sessionId}`，享受打字机流式推送、可折叠工具步骤事件与白板同步；点击「开启协作」后仅更新 `creative_sessions` 协作状态并生成 `room_code`，房主无需断线重连即可无缝接纳其他成员加入（`FR-011`）。
  2. **无阻塞 FIFO 队列（上限 3）**：每个活跃会话的 `SessionRuntimeState` 维护一个线程安全的待处理队列（`ArrayDeque<AgentRunTask>`，容量上限 `3`）及 `running` 状态标记。提交 `@AI` 时在房间锁内检查：若无正在运行的任务则直接投递至专用虚拟/异步线程池执行；若正在运行且待处理队列 `< 3` 则入队并广播 `AGENT_QUEUE_UPDATED`；若待处理队列已达 `3` 则立即返回 `QUEUE_FULL` 错误（`FR-014`）。普通群聊与白板消息直接广播，零阻塞。
  3. **零额外中间件**：沿用单节点模块化单体架构，不引入 Redis / RabbitMQ / STOMP，符合宪法第二条。
- **Alternatives Considered**:
  - *单人走 HTTP SSE、多人走 WebSocket*：需维护两套流式事件协议与前端状态机，升级协作时还需切换连接，复杂度翻倍。

---

## 5. 多模态附件与白板快照引用机制

- **Decision**: 新增 `session_attachments` 表统一登记会话内上传的参考图、历史成品引用与白板快照，为每个附件生成会话内简短唯一标识 `attachmentKey`（如 `img_1`、`wb_2`）。用户发消息触发 Agent 时，服务端按 `attachmentKey` 读取本地文件转 Base64 注入 `ImageBlock`；Agent 调用 `generate_image(referenceImageId="wb_2")` 时，服务端严格按 `(sessionId, attachmentKey)` 查库定位物理文件。
- **Rationale**:
  1. 彻底杜绝 LLM 幻觉伪造路径或跨会话越权访问他人图片的隐患（严格边界安全 + 宪法第一条清晰数据约束）。
  2. 白板底图与合成快照分离存储：底图 URL 持久化在 `creative_sessions.whiteboard_bg_url`（支持重连同步），白板实时笔迹序列保存在内存 `SessionRuntimeState` 中；用户勾选「附带当前白板」触发 AI 时，前端将底图 + 笔迹合成导出 PNG 通过附件上传接口生成 `wb_N` 快照随消息提交（`FR-018`），天然保留每轮对话当时的白板历史画面。
- **Alternatives Considered**:
  - *直接让 LLM 传递 URL 字符串*：存在 URL 拼写幻觉与 SSRF/路径穿越风险，不如会话内短 ID 查库安全简洁。

---

## 6. 按 Token 折算整数点数与生图固定计费

- **Decision**: 沿用 `users.credits`（`INT`, `CHECK >= 0`）整数点数体系与现有充值套餐，采用「对话按 Token 折算 + 生图工具固定加扣」双段式计费，并通过可配置项 `app.ai.billing.tokens-per-credit=1000`、`app.ai.billing.image-tool-credits=2` 控制。
- **Rationale**:
  1. **事前校验**：触发 Agent 前校验发起者 `credits >= 1`（协作模式下仅校验 `@AI` 触发者），余额不足拒绝入队并引导充值（`FR-027`）。
  2. **工具内原子扣/退点**：`generate_image` 执行前通过 `UserCreditService.deductCredits(triggerUserId, 2)` 原子扣减 2 点；余额不足时返回结构化工具错误（告知 Agent 用户额度不足，不抛致命中断）；生图失败/超时立即 `refundCredits(triggerUserId, 2)` 并记 `FAILED` 审计日志。
  3. **轮末 Token 结算**：通过 AgentScope `Hook` 累加本轮所有推理步骤的 `prompt_tokens` 与 `completion_tokens`（若上游代理流式响应缺失 `usage`，按文本字符数近似估算 `max(1, chars / 2)` 兜底并记录）。计算 `chatCredits = totalTokens > 0 ? Math.ceil((double) totalTokens / tokensPerCredit) : 1`，调用原子防负扣减 `deductCreditsUpToAvailable(triggerUserId, chatCredits)`（保证 `credits >= 0`），记录 `ai_call_logs`（`capability = AGENT_CHAT`，含精确 Token 字段）并通过 WebSocket 定向推送 `CREDITS_UPDATED`。
- **Alternatives Considered**:
  - *每步流式边扣边算*：高频更新数据库行锁且失败难以准确核算；轮末一次结算对话 Token + 工具级原子预扣/退还生图费兼顾精确与性能。

---

## 7. 旧代码清理与代码库 `.gitignore` 缺陷修复

- **Decision**:
  1. 按规格决策彻底移除旧版单轮创作接口（`AiController`、`/api/ai/style-transfer`、`/api/ai/design-advice`、`/api/ai/text-creative`、`AiStudioService`、`AiTextCreativeService`、`AiTextClient`）、独立白板接口（`WhiteboardController`、`WhiteboardWebSocketHandler`、`whiteboard_rooms` 表）及前端旧页（`StudioView.vue`、`TextWorkshopView.vue`、`WhiteboardView.vue`），路由 `/studio`、`/text-workshop`、`/whiteboard` 重定向至 `/workspace`。
  2. **重要发现修复**：现有 `.gitignore` 第 14 行使用宽泛模式 `storage/`，导致 `backend/src/main/java/com/aidesign/common/storage/` 下的 `StorageService` 与 `FileController` 在 git 工作树中被忽略缺失。需将 `.gitignore` 中 `storage/` 修正为根目录限定 `/storage/`，并在本次重构中补全并纳入版本控制 `com.aidesign.common.storage.StorageService` 与 `FileController`（覆盖本地上传校验 JPG/PNG/WEBP ≤10MB、`/api/files/**` 静态读取及封面图读取），确保任意新工作树均可直接编译通过测试。
- **Rationale**: 解决发现的构建隐患并避免新旧两套 AI/白板接口并存造成维护漂移与安全缺口。
