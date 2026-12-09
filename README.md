# 驾轻 · 驾考刷题助手（ai-knowledge-quiz）

> 知识点驱动的 AI 刷题助手：导入带标准答案的题库 → AI 归类知识点并生成解析 → 单题练习 → 当前题追问 → 按知识点作答情况推荐相关练习。

## 当前范围

**核心闭环（06–09 号文档重点）**

1. 带标准答案的题库导入（xlsx / xls / csv）。
2. AI 知识点归类与解析生成。
3. 单选题练习与确定性判分。
4. 当前题目追问（多轮会话）。
5. 按知识点掌握度推荐相关练习（新题、已做题均可）。

**现有实现中保留但非本次文档重点**

- 模拟考试、错题本、收藏、学习报告、个人中心/头像。
- 这些功能已在 PR #10 中实现；06–09 只做简要说明，不展开成独立体系。

**明确不做**

- 错因诊断、错因图谱、E01–E08 错因分类。
- 课件导入与分块。
- 多选、填空、独立判断题型、多选部分得分。
- 复杂复习计划（SM-2 等）。
- 多课程/多租户、教师端班级管理、流式答疑、向量检索、主观题/图片题 OCR。

## 技术栈

| 层 | 选型 |
|---|---|
| 前端 | Vue 3.5 + Vite 6 + Vue Router + Element Plus + ECharts + Axios |
| 后端 | Spring Boot 3.5.5 + Spring Security + JWT（jjwt 0.12）+ MyBatis-Plus 3.5.12 |
| 数据库 | 默认 H2（MODE=MySQL，免安装）；可切换 MySQL 8 |
| AI | DeepSeek Chat API（OpenAI 兼容）；未配置 Key 时自动降级为本地规则引擎 `MockAiService` |
| 导入 | Apache POI（xlsx/xls）+ 内置 CSV 解析 |
| 运行环境 | JDK 21+、Maven、Node.js 20+ |

## 快速开始

```bash
cd backend
mvn -DskipTests package
java -jar target/knowpoint-backend-1.0.0.jar
```

打开 <http://localhost:8080>：

| 账号 | 密码 | 角色 |
|---|---|---|
| `demo` | `demo123` | 普通用户 |
| `admin` | `admin123` | 管理员 |

H2 数据文件在 `backend/data/knowpoint.mv.db`；删除 `backend/data` 可恢复初始状态。

切换 MySQL 8：

```bash
mysql -u root -p < docs/sql/schema-mysql.sql   # 该脚本在 PR #10 分支
java -jar target/knowpoint-backend-1.0.0.jar \
  --spring.profiles.active=mysql \
  --MYSQL_PASSWORD=你的密码 \
  --KNOWPOINT_SQL_INIT=always
```

## 文档

| 编号 | 文档 | 说明 |
|---|---|---|
| — | [文档索引](docs/README.md) | 术语、阅读顺序、追溯矩阵 |
| 06 | [数据要求说明书](docs/06-数据要求说明书.md) | 数据范围、表字段、AI 输入输出、导入约束、质量与隐私 |
| 07 | [概要设计说明书](docs/07-概要设计说明书.md) | 架构、模块、API、数据、降级、安全 |
| 08 | [详细设计说明书](docs/08-详细设计说明书.md) | 目录、后端/前端模块、AI、数据库、测试 |
| 09 | [模块开发卷宗](docs/09-模块开发卷宗.md) | 模块卡、PR/测试/评审记录（持续更新） |

> 06–09 以 **PR #10 的实际实现** 为准：Vue 3 + Spring Boot 3.5 + Spring Security/JWT + MyBatis-Plus + H2/MySQL 8。文档只描述当前准备交付的刷题系统，不再围绕“错因图谱”。

## 核心设计原则

1. **AI 不参与确定性判分**：判分只比较 `selected_answer` 与 `standard_answer`，AI 不改标准答案。
2. **AI 不阻塞主流程**：DeepSeek 超时/异常自动降级 `MockAiService`；导入时 AI 归类失败只记 `aiFailed`，题目照常入库。
3. **只有单选题**：判断题入库时转成 `A.正确 / B.错误` 两个选项，前端和判分只有一套逻辑。
4. **规则可解释**：掌握度 `M=0.5A+0.3R+0.2C`；推荐 `S=0.4W+0.3E+0.2T+0.1N`，每条推荐带理由。
5. **不虚构记录**：测试、评审、覆盖率没有发生就写“待补”。

## 目录

```text
ai-knowledge-quiz/
├─ backend/                 # Spring Boot 后端
│  ├─ src/main/java/com/knowpoint/
│  │  ├─ common/            # 统一响应、异常、JWT、安全、配置、种子数据
│  │  ├─ user/ bank/ question/ knowledge/
│  │  ├─ practice/ analysis/ recommendation/ ai/ exam/
│  │  └─ KnowPointApplication.java
│  └─ src/main/resources/
│     ├─ application.yml / application-dev.yml / application-mysql.yml
│     ├─ db/schema.sql      # H2/MySQL 双兼容建表
│     └─ static/            # 前端构建产物
├─ frontend/                # Vue 3 前端
│  ├─ src/views/            # 登录、概览、题库、练习、考试、知识点、错题、报告、个人中心
│  ├─ src/components/ChatDrawer.vue
│  └─ src/api.js / router.js / store.js
├─ docs/                    # 文档与 SQL
└─ .github/workflows/ci.yml # 后端测试 + 前端构建
```

## 状态

- [x] 06 数据要求说明书（v0.2 简化版）
- [x] 07 概要设计说明书（v0.2 简化版）
- [x] 08 详细设计说明书（v0.2 简化版）
- [x] 09 模块开发卷宗（模板 + 现有模块）
- [ ] 补全单元/集成测试
- [ ] 补全评审记录

## 协作方式

GitHub Issue → 功能分支 → PR → 审查 + CI → 合并；不直接推 `main`。文档与代码同仓库，文档 PR 也走评审。
