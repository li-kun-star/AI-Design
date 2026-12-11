# AI-Design 环境配置与依赖说明

本文档面向项目协作开发者，汇总了 **AI-Design 智能创意设计与实时协作平台** 所需的运行环境、软件版本、依赖清单、环境变量、基础设施及本地启动步骤。

---

## 1. 技术架构与目录结构

| 模块 | 目录 | 技术栈 | 默认端口 |
| --- | --- | --- | --- |
| 后端服务 | `backend/` | Java 17 + Spring Boot 3.3.5 + Maven + JPA + Flyway + WebSocket + JWT | `8080` |
| 前端应用 | `frontend/` | Vue 3.5 + Vite 5.4 + TypeScript 5.6 + Pinia + Vue Router + Element Plus + ECharts | `5173` |
| 基础设施 | `monitoring/` | Docker Compose（MySQL 8.0） | `3306` |
| 本地上传目录 | `uploads/` | 服务端本地文件存储（已在 `.gitignore` 中忽略） | — |
| 规范与契约 | `specs/` | OpenAPI、WebSocket 契约与快速验证指南 | — |

---

## 2. 必备软件与版本要求

| 软件 | 最低/要求版本 | 说明 | 当前开发环境实测参考 |
| --- | --- | --- | --- |
| **JDK** | **17** | 后端 `pom.xml` 指定 `java.version=17` | Eclipse Temurin `17.0.21` |
| **Maven** | **3.9+** | 后端依赖管理、构建与测试 | `3.9.6` |
| **Node.js** | **20+** | 前端依赖安装与 Vite 构建 | `v24.22.1` |
| **npm** | 随 Node.js 附带 | 前端包管理（仓库包含 `package-lock.json`） | `11.19.1` |
| **Docker & Docker Compose** | 支持 `docker compose` v2+ | 一键启动 MySQL 8.0；后端集成测试依赖 Testcontainers | Docker `29.9.2` / Compose `v5.6.1` |
| **Git** | 任意现代版本 | 代码协作 | — |

---

## 3. 项目依赖清单

### 3.1 后端依赖（`backend/pom.xml`）

- **父工程**：`org.springframework.boot:spring-boot-starter-parent:3.3.5`
- **Web 与安全**：
  - `spring-boot-starter-web`
  - `spring-boot-starter-validation`
  - `spring-boot-starter-security`
  - `io.jsonwebtoken:jjwt-api` / `jjwt-impl` / `jjwt-jackson` (`0.12.6`)
- **数据与迁移**：
  - `spring-boot-starter-data-jpa`
  - `org.flywaydb:flyway-core`、`flyway-mysql`
  - `com.mysql:mysql-connector-j`（runtime）
- **实时通信**：
  - `spring-boot-starter-websocket`
- **健康检查**：
  - `spring-boot-starter-actuator`
- **测试依赖**：
  - `spring-boot-starter-test`
  - `spring-security-test`
  - `com.h2database:h2`
  - `org.testcontainers:mysql`、`org.testcontainers:junit-jupiter`（`1.21.3`，注意 `maven-surefire-plugin` 已配置 `api.version=1.44`）

### 3.2 前端依赖（`frontend/package.json`）

- **运行时依赖 (`dependencies`)**：
  - `vue`: `^3.5.12`
  - `vue-router`: `^4.4.5`
  - `pinia`: `^2.2.6`
  - `element-plus`: `^2.8.7`
  - `echarts`: `^5.5.1`
  - `axios`: `^1.7.7`
- **开发依赖 (`devDependencies`)**：
  - `vite`: `^5.4.10`
  - `@vitejs/plugin-vue`: `^5.1.4`
  - `typescript`: `^5.6.3`
  - `vue-tsc`: `^2.1.10`
  - `vitest`: `^2.1.4`
  - `@vue/test-utils`: `^2.4.6`
  - `jsdom`: `^25.0.1`

---

## 4. 环境变量配置

项目根目录提供模板文件 `.env.example`。**请勿将 `.env` 或 `.env.local` 提交到 Git**（已在 `.gitignore` 中排除）。

```bash
cp .env.example .env.local
# 然后编辑 .env.local，填入本地配置与第三方 AI API Key
```

### 环境变量明细

| 变量名 | 默认值（`application.yml` / Compose） | 必填 | 说明 |
| --- | --- | --- | --- |
| `MYSQL_HOST` | `127.0.0.1` | 是 | MySQL 主机地址 |
| `MYSQL_PORT` | `3306` | 是 | MySQL 端口 |
| `MYSQL_DATABASE` | `ai_design` | 是 | 数据库名（字符集 `utf8mb4`） |
| `MYSQL_USER` | `ai_design` | 是 | 数据库用户名 |
| `MYSQL_PASSWORD` | `ai_design_pass` | 是 | 数据库密码 |
| `MYSQL_ROOT_PASSWORD` | `root_pass` | Docker 时 | Docker MySQL 容器 `root` 密码 |
| `JWT_SECRET` | 示例占位符 | **生产必填** | HS256 签名密钥，长度必须 **>= 32 字符** |
| `ADMIN_INIT_USERNAME` | `admin` | 否 | 管理员初始化用户名 |
| `ADMIN_INIT_PASSWORD` | `Admin@123456` | 否 | 管理员初始化密码 |
| `STORAGE_UPLOAD_DIR` | `./uploads` | 否 | 本地文件上传目录 |
| `AI_TEXT_BASE_URL` | `https://api.deepseek.com/v1` | 调用 AI 时 | OpenAI 兼容文本生成 API Base URL |
| `AI_TEXT_API_KEY` | 空 | 调用 AI 时 | 文本模型 API Key |
| `AI_TEXT_MODEL` | `deepseek-chat` | 否 | 文本模型名称 |
| `AI_IMAGE_PROTOCOL` | `OPENAI` | 否 | 图像风格迁移协议：`OPENAI`（OpenAI 兼容 `/images/generations`）、`GEMINI`（Gemini `generateContent`）或 `CUSTOM`（自定义契约） |
| `AI_IMAGE_BASE_URL` | 空 | 调用 AI 时 | 图像风格迁移接口 URL |
| `AI_IMAGE_API_KEY` | 空 | 调用 AI 时 | 图像模型 API Key |
| `AI_IMAGE_MODEL` | `qwen-image-3.0` | 否 | 图像模型名称 |
| `AI_IMAGE_TIMEOUT_MS` | `180000` | 否 | 图像接口超时时间（毫秒） |
| `PAYMENT_MODE` | `sandbox` | 否 | 支付模式：`sandbox`（沙箱）或 `live` |
| `PAYMENT_CALLBACK_SECRET` | `sandbox-payment-hmac-secret` | 否 | 支付回调 HMAC 验签密钥 |
| `PAYMENT_GATEWAY_URL` | `http://localhost:5173/recharge`（`.env.example` 为示例地址） | 否 | 支付网关跳转地址 |

> **重要提示**：Spring Boot 不会自动读取 `.env.local`。启动后端前请在当前 Shell 中导出环境变量（或在 IDE 运行配置中注入）：
> ```bash
> set -a
> source .env.local
> set +a
> ```

---

## 5. 数据库基础设施启动

### 方式一：使用 Docker Compose（推荐）

在项目根目录执行：

```bash
docker compose -f monitoring/docker-compose.yml up -d
```

该 Compose 文件会启动以下服务：
- `ai-design-mysql`（`mysql:8.0`，端口 `3306`，`utf8mb4` / `utf8mb4_unicode_ci`）

查看服务状态：

```bash
docker compose -f monitoring/docker-compose.yml ps
```

停止并保留数据卷：

```bash
docker compose -f monitoring/docker-compose.yml down
```

### 方式二：使用本地已安装的 MySQL 8.0

如不使用 Docker MySQL，需自行创建数据库与账号（确保字符集为 `utf8mb4`），并在 `.env.local` 中配置对应的 `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` / `MYSQL_USER` / `MYSQL_PASSWORD`：

```sql
CREATE DATABASE ai_design CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'ai_design'@'%' IDENTIFIED BY 'ai_design_pass';
GRANT ALL PRIVILEGES ON ai_design.* TO 'ai_design'@'%';
FLUSH PRIVILEGES;
```

### 数据库自动迁移（Flyway）

后端启动时会自动执行 `backend/src/main/resources/db/migration/` 下的迁移脚本：
- `V1__init_schema.sql`：初始化全部表结构
- `V2__seed_defaults.sql`：写入默认风格模板（5 条）与充值套餐（3 档）

JPA 配置为 `ddl-auto: validate`，时区统一使用 `Asia/Shanghai`。

---

## 6. 本地启动步骤

### 6.1 启动后端

在项目根目录：

```bash
set -a && source .env.local && set +a
cd backend
mvn spring-boot:run
```

> 文件上传限制：`spring.servlet.multipart.max-file-size` 与 `max-request-size` 均为 `15MB`（业务校验层对创作者上传图片另有 `<= 10MB` 限制）。

### 6.2 启动前端

打开新终端，在项目根目录：

```bash
cd frontend
npm install
npm run dev
```

`frontend/vite.config.ts` 已配置开发代理，前端无需额外配置跨域：
- `/api` → `http://localhost:8080`
- `/ws` → `ws://localhost:8080`（WebSocket 协同白板）

---

## 7. 访问地址汇总

| 服务 | 地址 | 备注 |
| --- | --- | --- |
| 创作者端门户 | `http://localhost:5173/` | 注册默认赠送 `20` 积分 |
| 管理后台登录 | `http://localhost:5173/admin/login` | 使用 `ADMIN_INIT_USERNAME` / `ADMIN_INIT_PASSWORD` |
| 后端 API | `http://localhost:8080/api/...` | 见 `specs/001-ai-creative-platform/contracts/openapi.yaml` |
| 协同白板 WebSocket | `ws://localhost:8080/ws/whiteboard/{roomCode}?token=...` | 见 `specs/001-ai-creative-platform/contracts/whiteboard-ws.md` |
| 健康检查 | `http://localhost:8080/actuator/health` | — |

---

## 8. 常用测试与构建命令

```bash
# 后端单元测试与集成测试
cd backend && mvn test

# 后端打包（产出 target/ai-design-backend-0.1.0-SNAPSHOT.jar）
cd backend && mvn clean package -DskipTests

# 前端单元测试（Vitest）
cd frontend && npm test

# 前端类型检查与生产构建（产出 frontend/dist/）
cd frontend && npm run build
```

---

## 9. 协作开发注意事项

1. **密钥与敏感配置**：不要提交 `.env`、`.env.local`、`PWD.md`，团队内请通过安全渠道同步 `AI_TEXT_API_KEY`、`AI_IMAGE_API_KEY` 与数据库/支付密钥。
2. **本地生成文件**：`uploads/`、`backend/target/`、`frontend/node_modules/`、`frontend/dist/` 均在 `.gitignore` 中，不要强行提交。
3. **端到端验证**：环境搭好后，可参考 [specs/001-ai-creative-platform/quickstart.md](specs/001-ai-creative-platform/quickstart.md) 中的 6 个验证场景逐一核对核心功能。
4. **当前未使用的服务**：本仓库代码当前不依赖 Redis；如本地 `.env.local` 中保留了 `REDIS_*` 等变量，仅作预留，不影响项目运行。
