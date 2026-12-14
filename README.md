# 驾轻 · 驾考刷题助手（JIAQING）

[![CI](https://github.com/Kimixbb/ai-knowledge-quiz/actions/workflows/ci.yml/badge.svg)](https://github.com/Kimixbb/ai-knowledge-quiz/actions/workflows/ci.yml)

> 驾轻就熟，逢考必过。面向驾考科目一的刷题平台：导入题库 → 智能拆解知识点并生成解析 → 按知识点练习 → 围绕题目追问 → 按掌握度推荐 → 形成学习闭环。

当前仓库为 **V1.0 可运行版本**：前后端已打通，内置 43 道驾考科目一示例题，一条命令即可启动。

## 界面预览

| 学习概览 | 答题与解析 |
|---|---|
| ![dashboard](docs/assets/dashboard.png) | ![practice](docs/assets/practice-result.png) |

| 题库中心 | 学习报告 |
|---|---|
| ![banks](docs/assets/banks.png) | ![stats](docs/assets/stats.png) |

| 模拟考试 | 考试成绩 |
|---|---|
| ![exam](docs/assets/exam-running.png) | ![exam-result](docs/assets/exam-result.png) |


---

## 1. 已实现功能

| 模块 | 能力 | 状态 |
|---|---|---|
| 用户与权限 | 注册、登录、JWT、角色（USER/ADMIN）、个人资料、头像上传、改密 | ✅ |
| 题库管理 | 公共/个人题库、创建/编辑/删除、题库详情、知识点覆盖 | ✅ |
| 题目导入 | xlsx / xls / csv，字段自动映射、答案校验、批内/库内去重、导入报告 | ✅ |
| AI 知识点归类 | 受控候选召回 + LLM 判定 + 置信度 + 自动建点 + 人工可改 | ✅ |
| AI 解析生成 | 正确答案解析、逐项辨析、记忆口诀、解析版本化 | ✅ |
| 智能刷题 | 顺序 / 随机 / 知识点专项 / 错题 / 智能推荐 五种模式 | ✅ |
| 模拟考试 | 按科目一规则组卷（100 题 / 45 分钟 / 90 分及格），交卷统一判分，出分 + 知识点得分 + 错题回顾 + 历史成绩 | ✅ |
| AI 追问 | 携带题目上下文、多轮会话、快捷问法、历史保存 | ✅ |
| 掌握度 | 按用户 + 知识点独立计算（`M=0.5A+0.3R+0.2C`），答题不足 3 次封顶 60 分 | ✅ |
| 错题本 / 收藏 | 自动收录、错误次数、连续答对 2 次自动移出、收藏 | ✅ |
| 学习报告 | 概览、7 天趋势、知识点掌握度条形图、薄弱排名 | ✅ |
| 智能推荐 | `S=0.4W+0.3E+0.2T+0.1N`，含推荐理由与多样性约束 | ✅ |
| 管理端 | 知识点树维护（管理员）、数据看板 | ⏳ V1.1 |

## 2. 技术栈

| 层 | 选型 |
|---|---|
| 前端 | Vue 3 + Vue Router + Element Plus + ECharts + Axios（Vite 构建） |
| 后端 | Spring Boot 3.5 + Spring Security + JWT + MyBatis-Plus 3.5 |
| 数据库 | 默认 H2（MODE=MySQL，免安装直接跑）；生产可切换 MySQL 8 |
| AI | DeepSeek Chat API（OpenAI 兼容）；无 Key 时自动降级为本地规则引擎 |
| 文件导入 | Apache POI |

## 3. 目录结构

```
ai-knowledge-quiz/
├── backend/                        # Spring Boot 后端
│   ├── src/main/java/com/knowpoint/
│   │   ├── common/                 # 统一响应、异常、JWT、安全、种子数据
│   │   ├── user/  bank/  question/ knowledge/
│   │   ├── practice/  analysis/  recommendation/  ai/  exam/
│   │   └── KnowPointApplication.java
│   ├── src/test/java/              # 单元测试（掌握度阈值等）
│   ├── src/main/resources/
│   │   ├── application.yml         # 主配置
│   │   ├── application-dev.yml     # H2 开发配置
│   │   ├── application-mysql.yml   # MySQL 配置
│   │   ├── db/schema.sql           # 建表（H2/MySQL 双兼容）
│   │   ├── db/seed-bank.json       # 43 道科目一示例题
│   │   └── static/                 # 前端构建产物（已随仓库提交，打包进 jar）
│   └── pom.xml
├── frontend/                       # Vue 3 前端
│   ├── src/views/                  # 登录、概览、题库、练习、考试、知识点、错题、报告、个人中心
│   ├── src/components/ChatDrawer.vue
│   ├── e2e/smoke.mjs               # 冒烟测试（可选，需先启动后端）
│   └── vite.config.js
├── docs/                           # 设计文档与 SQL
│   ├── 01-功能方案.md
│   ├── 02-数据库设计.md
│   ├── 03-API契约.md
│   ├── 04-部署与验收.md
│   ├── 05-团队协作指南.md
│   ├── sql/schema-mysql.sql
│   └── templates/题库导入模板.csv
├── .github/workflows/ci.yml        # CI：后端测试 + 前端构建
└── scripts/                        # 一键启动 / 构建脚本
```

## 4. 快速开始（单端口，2 分钟）

**环境要求**：JDK 21+（本机用 JDK 25 验证通过）。无需安装 MySQL、Redis、Node。

```bash
# 1. 打包（首次会下载依赖）
cd backend
mvn -DskipTests package

# 2. 启动
java -jar target/knowpoint-backend-1.0.0.jar
```

或直接双击 `scripts/start.bat`。

打开 <http://localhost:8080>，使用内置账号登录：

| 账号 | 密码 | 角色 |
|---|---|---|
| `demo` | `demo123` | 普通用户 |
| `admin` | `admin123` | 管理员 |

> 数据库文件在 `backend/data/knowpoint.mv.db`，重启数据不丢；删除该目录即可恢复初始状态。

## 5. 开发模式（前后端分离）

```bash
# 后端
cd backend && mvn spring-boot:run

# 前端（另开终端）
cd frontend
npm install
npm run dev      # http://localhost:5173 ，/api 已代理到 8080
```

修改前端后重新构建并复制到后端：

```bash
cd frontend && npm run build
# 将 frontend/dist/* 复制到 backend/src/main/resources/static/
```

## 6. 接入 DeepSeek

```bash
# Windows PowerShell
$env:DEEPSEEK_API_KEY="sk-xxxx"
$env:KNOWPOINT_AI_PROVIDER="deepseek"     # 或 auto：有 Key 即用 DeepSeek
java -jar target/knowpoint-backend-1.0.0.jar
```

未配置 Key 时使用 `MockAiService`：基于关键词匹配的知识点归类 + 模板解析，**功能完整、可离线演示**。

## 7. 切换到 MySQL

```bash
mysql -u root -p < docs/sql/schema-mysql.sql
java -jar target/knowpoint-backend-1.0.0.jar \
  --spring.profiles.active=mysql \
  --MYSQL_PASSWORD=你的密码 \
  --KNOWPOINT_SQL_INIT=always    # 首次自动建表
```

已有 `answer_record` 数据的 MySQL 数据库升级前，先备份并执行幂等迁移；脚本会保留每个会话题目的首次作答并添加唯一索引：

```bash
mysql -u root -p knowpoint_ai < docs/sql/migration-20261209-answer-record-idempotency.sql
```

练习提交与历史记录均按“每个会话题目保留首次作答”统计；重复提交不会生成新的流水。

## 8. 核心设计

**掌握度模型**

```
A = 最近 20 次正确率    R = 历史正确率    C = 连续答对（上限 5 次）
M = 0.5A + 0.3R + 0.2C，答题数 < 3 时 M ≤ 60
< 60 薄弱 / 60-79 待巩固 / ≥ 80 已掌握
```

**推荐排序**

```
S = 0.4W(薄弱度) + 0.3E(错误程度) + 0.2T(距上次练习) + 0.1N(是否新题)
约束：同一知识点占比 ≤ 40%，避免推荐结果同质化
```

**AI 兜底**：DeepSeek 调用失败自动降级本地规则，接口结构不变；AI 只写 `question_analysis`，永远不改标准答案。

## 9. 文档

- [功能方案](docs/01-功能方案.md)
- [数据库设计](docs/02-数据库设计.md)
- [API 契约](docs/03-API契约.md)
- [部署与验收](docs/04-部署与验收.md)
- [团队协作指南](docs/05-团队协作指南.md)（分支、提交规范、模块归属、PR 清单）
- [文档索引](docs/README.md)
- [数据要求说明书](docs/06-数据要求说明书.md)
- [概要设计说明书](docs/07-概要设计说明书.md)
- [详细设计说明书](docs/08-详细设计说明书.md)
- [模块开发卷宗](docs/09-模块开发卷宗.md)
- [MySQL 建表脚本](docs/sql/schema-mysql.sql)
- [题库导入模板](docs/templates/题库导入模板.csv)

## 10. 后续路线（V1.1）

- 管理端审核队列（低置信归类、解析冲突、导入冲突）
- 间隔复习计划（SM-2）与每日目标
- 题目图片与公式渲染
- Redis 缓存 + 推荐结果复用
- 学习报告导出 PDF / 分享卡片

## 11. 已知限制与声明

| 项 | 说明 |
|---|---|
| 题库来源 | 内置 43 题仅为课程演示用途，题目与解析由团队整理；公开传播前请自行确认版权与授权 |
| AI 内容 | 解析、知识点归类由模型生成，页面已标注「仅供参考」；标准答案始终以题库为准 |
| 规模 | 单机 H2 + 单实例，适合课程演示与中小规模题库；生产化需换 MySQL、加缓存与任务队列 |
| 安全 | 演示用 JWT 密钥写在配置默认值里，部署到公网前必须用 `KNOWPOINT_JWT_SECRET` 覆盖 |
| 移动端 | 仅做响应式适配，未针对手机做专门布局 |
| 数据持久化 | 练习会话、题目顺序和逐题作答进度均保存在数据库中，可恢复进行中的练习 |

## 12. 提交前自检

```bash
cd backend && mvn -B test          # 单元测试
cd frontend && npm run build       # 前端构建
git status --short                 # 不应出现 target/、node_modules/、data/、*.log、.env
```

CI（`.github/workflows/ci.yml`）会在 push / PR 时自动跑「后端测试 + 前端构建」。
