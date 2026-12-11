<!--
Sync Impact Report
- Version change: uninitialized template → 1.0.0 (initial ratification)
- Modified principles:
  - Template Principle 1 → I. 清晰的数据约束 (Clear Data Constraints)
  - Template Principle 2 → II. 最小可用与不做额外扩展 (Minimal Viable & No Speculative Extensions)
  - Template Principle 3 → III. 不做过度防御性设计 (No Over-Defensive Design)
  - Template Principles 4–5 → omitted (scoped to the 3 user-defined principles)
- Added sections:
  - 工程约束 (populated from template section 2)
  - 开发流程与评审门禁 (populated from template section 3)
- Removed sections: None
- Follow-up TODOs: None
-->

# AI-Design Constitution

## Core Principles

### I. 清晰的数据约束 (Clear Data Constraints)
所有数据结构、接口载荷与持久化模型 MUST 具备明确、唯一且可验证的约束定义（包括字段名称、类型、必填/可选边界与取值范围）。输入与输出契约 MUST 在数据进入或离开系统的边界处清晰声明，MUST NOT 依赖隐式约定、未声明字段或模糊的宽容类型转换。

**理由**：清晰的数据约束是系统可预测性与低维护成本的基础，使调用方与实现方共享同一份明确契约，避免因数据形态不清导致后续补丁式防御代码扩散。

### II. 最小可用与不做额外扩展 (Minimal Viable & No Speculative Extensions)
数据模型、接口能力、模块划分与抽象层 MUST 严格服务于当前已确认的最小可用需求（MVP），遵循 YAGNI 原则。严禁（MUST NOT）为尚未确认的“未来可能需求”预先添加冗余字段、预留扩展位、未使用的配置开关、通用插件框架或过度抽象层；任何新增字段或扩展能力 MUST 对应当前明确的功能规格条目。

**理由**：提前扩展会引入无业务价值的复杂度、维护负担和契约膨胀；保持最小可用能够让设计与实现始终聚焦于当前目标，待真实需求出现时再按需演进。

### III. 不做过度防御性设计 (No Over-Defensive Design)
校验与容错 MUST 仅在明确的系统外部边界（如用户输入、外部接口响应、文件/存储读取）执行。在已经过边界校验或受类型系统约束的内部可信调用链中，MUST NOT 编写重复的空值判断、多余的类型兜底、多层回退逻辑（fallback）或静默吞错（silent catch）。当内部代码遇到违反契约的状态时，MUST 快速失败（Fail-Fast）并直接暴露清晰错误。

**理由**：过度防御性代码会掩盖真实缺陷、增加不可达分支与阅读成本；通过边界校验 + 内部信任契约 + 快速失败，代码更简洁且缺陷更易定位。

## 工程约束

- **单一数据定义源**：核心数据结构的约束与类型定义 MUST 保持单一可信来源（Single Source of Truth），避免在多个层级手写重复且易漂移的校验规则。
- **边界显式校验**：仅对外部不可信输入做显式验证与错误返回；内部函数间传递已验证的数据对象时，MUST 直接信任其数据约束。
- **零预测性设计**：禁止引入当前任务未使用的字段（如无明确需求的 `metadata`、`ext`、`reserved` 通用桶字段）、空接口实现或单实现的冗余抽象层，除非规格文档明确说明其必要性。
- **失败可见性**：错误处理 MUST 保持最小且明确，禁止使用宽泛异常捕获将错误静默转换为默认值继续执行。

## 开发流程与评审门禁

- **规格与设计阶段（Spec / Plan）**：每项数据模型字段与接口参数 MUST 能追溯到具体功能需求；评审时 MUST 剔除无直接需求支撑的扩展字段与冗余抽象。
- **实现与代码评审（Implementation / Review）**：所有变更 MUST 通过以下宪法核查：
  1. 数据约束是否清晰、无歧义且仅在边界校验？
  2. 是否存在未被当前需求使用的字段、配置、分支或预留扩展？
  3. 是否存在内部可信路径上的冗余防御性检查、兜底回退或静默吞错？
- **偏离审批**：若某项特殊场景确需引入额外防御机制或预留扩展，MUST 在设计文档中明确记录原因与触发条件，否则不得合入。

## Governance

本宪法高于项目内的其他开发习惯与临时约定，适用于 `AI-Design` 仓库的所有规格设计、计划制定与代码实现。

- **修订流程**：任何对本宪法的修改 MUST 通过明确的变更提交完成，并说明修订动机与对既有设计或代码的影响。
- **版本策略**：本宪法采用语义化版本号（`MAJOR.MINOR.PATCH`）：
  - `MAJOR`：移除或以不兼容方式重新定义核心原则或治理规则。
  - `MINOR`：新增核心原则、章节或实质性扩展强制约束。
  - `PATCH`：措辞澄清、排版修正或非语义性优化。
- **合规检查**：在规格评审、计划检查（Constitution Check）与代码评审阶段 MUST 核对本宪法条款；任何违反最小可用或引入过度防御的设计 MUST 在合入前简化或给出书面合理性说明。

**Version**: 1.0.0 | **Ratified**: 2026-12-11 | **Last Amended**: 2026-12-11
