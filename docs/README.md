# 项目文档索引

| 项 | 内容 |
|---|---|
| 项目 | 驾轻 · 驾考刷题助手（ai-knowledge-quiz） |
| 文档版本 | v0.2（简化版） |
| 更新日期 | 2026-12-09 |
| 编写 | B |
| 评审 | A、C |
| 状态 | 待评审 |

## 1. 文档清单

| 编号 | 文档 | 文件 | 负责人 | 状态 |
|---|---|---|---|---|
| 06 | 数据要求说明书 | [06-数据要求说明书.md](06-数据要求说明书.md) | B | v0.2 待评审 |
| 07 | 概要设计说明书 | [07-概要设计说明书.md](07-概要设计说明书.md) | B | v0.2 待评审 |
| 08 | 详细设计说明书 | [08-详细设计说明书.md](08-详细设计说明书.md) | B | v0.2 待评审 |
| 09 | 模块开发卷宗 | [09-模块开发卷宗.md](09-模块开发卷宗.md) | B | 模板 + 现有模块，持续更新 |

> 本版按 PR #10 的实际实现重写：**Vue 3 + Spring Boot 3.5 + Spring Security/JWT + MyBatis-Plus + 默认 H2 / 可切换 MySQL 8**。范围收敛为“知识点驱动的 AI 刷题助手”，删除了错因诊断/错因图谱、课件导入与分块、复杂复习计划、多选/填空/独立判断等内容。

## 2. 建议阅读顺序

1. **07 概要设计**：先看范围、架构、模块边界、API 与数据流。
2. **06 数据要求**：再看表字段、AI 输入输出、导入约束与质量要求。
3. **08 详细设计**：最后看后端/前端模块、AI 实现、数据库与测试。
4. **09 模块卷宗**：开发记录，随 PR 更新；未发生记录标“待补”。

## 3. 术语表

| 术语 | 说明 |
|---|---|
| 题库 | 一组题目的集合，分公共题库和个人题库 |
| 知识点 | 题目所属的考点，树形结构，可人工维护或 AI 自动创建 |
| 掌握度 | 0–100 分，`M = 0.5A + 0.3R + 0.2C`，按用户 + 知识点计算 |
| AI 归类 | 从候选知识点中选主知识点，必要时自动建点 |
| AI 解析 | 生成正确答案解释、逐项辨析、记忆口诀，写入 `question_analysis` |
| 降级 | DeepSeek 调用失败时自动切到本地规则 `MockAiService` |
| 推荐 | 按掌握度/错题/遗忘/新题生成题目，`S=0.4W+0.3E+0.2T+0.1N` |
| 单题练习 | 只练一道题，用于错题重做/收藏进入 |

## 4. 范围

**核心闭环**：题库导入 → AI 知识点归类与解析 → 单选练习 → 当前题追问 → 按知识点推荐练习。

**保留但不展开**：模拟考试、错题本、收藏、学习报告、个人中心/头像。

**明确不做**：错因诊断、错因图谱、课件导入/分块、多选、填空、独立判断题型、多选部分得分、复杂复习计划、多课程/多租户、教师端班级管理、流式答疑、向量检索、主观题/图片题 OCR。

## 5. 技术栈

| 层 | 选型 |
|---|---|
| 前端 | Vue 3.5 + Vite 6 + Vue Router + Element Plus + ECharts + Axios |
| 后端 | Spring Boot 3.5.5 + Spring Security + JWT + MyBatis-Plus 3.5.12 |
| 数据库 | 默认 H2（MODE=MySQL）；可切换 MySQL 8 |
| AI | DeepSeek Chat API（OpenAI 兼容）；无 Key 时 `MockAiService` |
| 导入 | Apache POI（xlsx/xls）+ CSV 解析 |
| 运行 | JDK 21+、Maven、Node.js 20+ |

## 6. 追溯矩阵（初稿）

| 需求 ID | 需求 | 设计章节 | 主要模块 | 测试 |
|---|---|---|---|---|
| FR-01 | 题库导入（xlsx/xls/csv） | 07 §3.3 / 08 §3.4 | `question/ImportService` | 待补 |
| FR-02 | AI 知识点归类 | 07 §3.4 / 08 §6.1 | `knowledge/KnowledgeService`、`ai/AiService` | 待补 |
| FR-03 | AI 解析生成 | 07 §3.4 / 08 §6.2 | `question/QuestionService.analyze`、`ai/AiService` | 待补 |
| FR-04 | 单选练习与判分 | 07 §3.5 / 08 §3.6 | `practice/PracticeService` | 待补 |
| FR-05 | 当前题追问 | 07 §3.6 / 08 §6.3 | `ai/ChatService`、`ai/AiController` | 待补 |
| FR-06 | 掌握度计算 | 07 §2.7 / 08 §3.7 | `analysis/MasteryService` | `MasteryServiceTest` |
| FR-07 | 按知识点推荐 | 07 §2.7 / 08 §3.8 | `recommendation/RecommendService` | 待补 |
| FR-08 | 用户/权限 | 07 §7 / 08 §3.2 | `user/`、`common/security` | 待补 |
| NFR-01 | AI 失败降级 | 07 §6.2 / 08 §6.4 | `ai/DeepSeekAiService`、`MockAiService` | 待补 |
| NFR-02 | 判分确定性 | 07 §2.3 / 08 §3.6 | `practice/PracticeService` | 待补 |
| NFR-03 | 安全与隐私 | 07 §7 / 06 §8 | `common/security`、`FileController` | 待补 |

## 7. 文档约定

- 需求编号：`FR-xx` / `NFR-xx`；测试用例 `TC-xx`。
- 代码路径以 `backend/src/main/java/com/knowpoint/` 和 `frontend/src/` 为准。
- 数据库以 `backend/src/main/resources/db/schema.sql` 为准；MySQL 脚本见 PR #10 分支的 `docs/sql/schema-mysql.sql`。
- 接口以 PR #10 的 `docs/03-API契约.md` 和 Controller 实际代码为准；本文档只列核心契约。
- 待补记录统一标注“待补”，不虚构测试/评审结果。

## 8. 变更记录

| 版本 | 日期 | 作者 | 变更 |
|---|---|---|---|
| v0.1 | 2026-12-07 | B | 初版（错因图谱方向） |
| v0.2 | 2026-12-09 | B | 按 PR #10 简化：单选题、AI 归类/解析/追问、掌握度推荐；改为 Spring Boot 3.5 + Vue 3 + H2/MySQL |
