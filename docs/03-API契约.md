# 驾轻 · 前后端 API 契约 v1.0

## 1. 通用约定

| 项 | 约定 |
|---|---|
| Base URL | `http://localhost:8080/api/v1` |
| 认证 | `Authorization: Bearer <JWT>`，除 `/auth/**` 外全部需要 |
| 请求体 | `application/json`（文件导入为 `multipart/form-data`） |
| 时间格式 | `yyyy-MM-dd HH:mm:ss`（Jackson 全局配置） |
| 统一响应 | `{ "code": 200, "message": "success", "data": ... }` |
| 分页响应 | `{ "records": [], "total": 0, "page": 1, "size": 10 }` |
| 错误码 | 400 参数/业务错误、401 未登录、403 越权、404 不存在、500 服务器异常 |

## 2. 用户与认证

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/auth/register` | 注册，返回 `{token, user}` |
| POST | `/auth/login` | 登录，返回 `{token, user}` |
| GET | `/auth/me` | 当前用户 |
| PUT | `/users/me` | 修改邮箱/头像 |
| PUT | `/users/password` | 修改密码（`oldPassword` / `newPassword`） |

```json
POST /auth/login
{ "username": "demo", "password": "demo123" }

200
{ "code": 200, "message": "success",
  "data": { "token": "eyJ...", "user": { "id": 2, "username": "demo", "role": "USER" } } }
```

## 3. 题库与题目

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/banks?visibility=&keyword=&page=&size=` | 可访问题库（公共 + 自己） |
| GET | `/banks/{id}` | 题库详情（含题量） |
| POST | `/banks` | 创建题库 |
| PUT | `/banks/{id}` | 修改（仅创建者/管理员） |
| DELETE | `/banks/{id}` | 逻辑删除 |
| GET | `/banks/{id}/questions?page=&size=` | 题库内题目 |
| POST | `/banks/{id}/import` | 导入 xlsx/xls/csv，`multipart/form-data`，字段名 `file` |
| GET | `/banks/{id}/coverage` | 知识点覆盖统计 |
| GET | `/subjects` / POST `/subjects` | 学科列表 / 新建 |
| GET | `/questions/{id}` | 题目详情；有题库访问权限即可预览答案和解析 |
| POST | `/questions` | 新建题目 |
| PUT | `/questions/{id}` | 修改题目 |
| DELETE | `/questions/{id}` | 删除题目 |
| POST | `/questions/{id}/analyze` | 触发 AI 解析生成 |
| POST | `/knowledge/analyze` | 触发 AI 知识点归类，body `{questionId}` |

**导入请求示例**

```
POST /api/v1/banks/1/import
Content-Type: multipart/form-data; boundary=...
file=@题库.xlsx
```

**导入响应示例**

```json
{ "code": 200, "data": {
  "taskId": 8, "total": 4, "success": 2, "fail": 1, "duplicate": 1,
  "aiClassified": 2, "aiFailed": 0,
  "errors": ["第 4 行：标准答案「E」不在选项中", "第 5 行：与本批次前面的题目重复，已跳过"] } }
```

## 4. 知识点

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/knowledge/tree?subjectId=` | 知识树，节点含题量与我的掌握度 |
| GET | `/knowledge/{id}` | 知识点详情 |
| GET | `/knowledge/{id}/questions?page=&size=` | 关联题目 |
| GET | `/knowledge/{id}/mastery` | 我的掌握度（无记录返回 null） |
| POST | `/knowledge` / PUT `/knowledge/{id}` | 管理员维护知识点 |

**知识树节点结构**

```json
{ "id": 1, "name": "交通法规", "level": 1, "examWeight": 5,
  "questionCount": 12, "masteryScore": 62.5, "masteryStatus": "CONSOLIDATING",
  "children": [ { "id": 2, "name": "驾驶证管理", "questionCount": 3 } ] }
```

## 5. 刷题

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/practice/sessions` | 创建练习，body `{mode, bankId, knowledgeId, size}` |
| GET | `/practice/sessions/{id}` | 恢复会话、题目顺序、当前位置及逐题作答状态 |
| GET | `/practice/sessions/{id}/next?index=` | 取第 index 题（不含答案） |
| POST | `/practice/answers` | 提交答案 |
| GET | `/practice/sessions/{id}/summary` | 交卷统计 |
| GET | `/practice/history?page=&size=` | 答题历史 |

`mode` 取值：`SEQUENTIAL` / `RANDOM` / `KNOWLEDGE` / `WRONG` / `SMART`

```json
POST /practice/sessions
{ "mode": "SEQUENTIAL", "bankId": 1, "size": 10 }

200
{ "code": 200, "data": {
  "sessionId": "0ecfd158...", "mode": "SEQUENTIAL", "total": 10,
  "first": { "id": 1, "content": "...", "options": [{"key":"A","content":"..."}],
             "knowledgePoints": [{"id": 2, "name": "驾驶证管理"}] } } }
```

```json
POST /practice/answers
{ "sessionId": "0ecf...", "questionId": 1, "selectedAnswer": "B",
  "durationSeconds": 8, "mode": "SEQUENTIAL" }

200
{ "code": 200, "data": {
  "correct": false, "standardAnswer": "A", "selectedAnswer": "B",
  "question": { "...": "含 analysis 与 standardAnswer" },
  "masteryScore": 0.0, "masteryStatus": "WEAK" } }
```

## 6. AI 助手

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/ai/questions/{id}/explain` | 生成/重新生成解析 |
| POST | `/ai/questions/{id}/similar` | 生成同知识点变式题（返回 JSON 字符串，需人工校验） |
| POST | `/ai/chat` | 追问，body `{sessionId?, questionId?, message, practiceSessionId?}`；练习中传当前练习会话 |
| GET | `/ai/chat/sessions` | 我的会话列表 |
| GET | `/ai/chat/sessions/{id}/messages` | 会话消息 |

```json
POST /ai/chat
{ "questionId": 1, "message": "为什么不是 B？" }

200
{ "code": 200, "data": { "sessionId": 1, "messageId": 2, "answer": "结合当前题目来看：..." } }
```

> 未配置 `DEEPSEEK_API_KEY` 时由本地规则引擎回答，接口结构完全一致，便于离线演示。

## 7. 文件（头像）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/files/avatar` | 上传头像，`multipart/form-data`，字段名 `file`；支持 png/jpg/webp/gif，≤ 2MB |
| GET | `/files/avatar/{name}` | 读取头像（**无需登录**，便于 `<img>` 直接引用） |

```json
POST /files/avatar
200 → { "code": 200, "data": { "url": "/api/v1/files/avatar/2bb9....png", "size": "7383" } }

PUT /users/me
{ "avatar": "/api/v1/files/avatar/2bb9....png" }
```

> 文件保存在 `knowpoint.upload.dir`（默认 `./data/upload/avatar`），数据库只存 URL；
> 文件名使用 32 位随机串 + 白名单后缀，读取前做正则校验，防止路径穿越。

## 8. 模拟考试

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/exams` | 开始考试，body `{bankId?, count?, minutes?}`，默认 100 题 / 45 分钟；题目**不含答案** |
| POST | `/exams/{examId}/submit` | 交卷，body `{answers:[{questionId,selectedAnswer}], durationSeconds}` |
| GET | `/exams/records?limit=` | 历史成绩 |
| GET | `/exams/records/{id}` | 单次考试详情：分数、知识点得分、每题我的答案/正确答案 |

```json
POST /exams
{ "count": 100, "minutes": 45 }

200
{ "code": 200, "data": {
  "examId": "9f2c...", "total": 45, "minutes": 45,
  "startedAt": "2026-12-08 11:58:00",
  "questions": [ { "id": 1, "content": "...", "options": [{"key":"A","content":"..."}] } ] } }
```

```json
POST /exams/{examId}/submit
{ "answers": [{"questionId": 1, "selectedAnswer": "A"}], "durationSeconds": 300 }

200
{ "code": 200, "data": {
  "recordId": 3, "score": 20, "total": 45, "correct": 9, "wrong": 36, "passed": false,
  "durationSeconds": 300,
  "kpStats": [{"knowledgeId": 7, "name": "禁令标志", "total": 2, "correct": 0, "accuracy": 0.0}],
  "wrongQuestionIds": [1, 2, 3] } }
```

> 判分规则：每题 1 分，`score = 四舍五入(答对 / 总题 × 100)`，≥ 90 为及格；未作答按错误计。
> 交卷后会批量写入 `answer_record`（mode=EXAM）、**未作答的题也一并计入错题本**、统一重算涉及知识点的掌握度，并落库 `exam_record`。

## 9. 学情与推荐

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/learning/overview` | 累计/今日/正确率/连续天数/薄弱数 |
| GET | `/learning/mastery` | 知识点掌握度列表 |
| GET | `/learning/trend?days=` | 趋势（日期、题量、正确率） |
| GET | `/learning/report` | 报告聚合（overview + trend + mastery） |
| GET | `/learning/plan` | 今日学习目标与完成进度（首次访问自动创建 20 题目标） |
| PUT | `/learning/plan` | 修改每日目标，body `{targetCount}`，范围 1-200 |
| GET | `/recommendations?size=` | 生成推荐（含理由、类别、优先级） |
| GET | `/recommendations/pending` | 当前待完成推荐 |
| POST | `/recommendations/{id}/complete` | 标记推荐完成 |
| GET | `/wrong-questions?knowledgeId=&page=&size=` | 错题列表 |
| POST | `/wrong-questions/{id}/master` | 标记已掌握 |
| DELETE | `/wrong-questions/{questionId}` | 移出错题本 |
| GET/POST | `/favorites` | 收藏列表 / 收藏 |
| DELETE | `/favorites/{questionId}` | 取消收藏 |
