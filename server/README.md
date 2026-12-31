# Nura Baby 服务端（最小版）

最小可用的业务后端，只实现 **Google ID Token 校验与令牌交换**（`docs/开发文档.md` 8.4）。

- 技术栈：Node.js（>= 20）+ 原生 `node:http`，仅依赖 [`jose`](https://github.com/panva/jose) 做 JWT/JWKS 验签。
- 会话存储在内存中：进程重启后所有会话失效；后续接数据库时替换 `src/sessions.js`。
- 响应包体统一 `{ code, msg, data }`，**HTTP 状态码恒为 200**，与数据后台约定一致。

## 接口

### `POST /api/auth/google`

把 Google 登录拿到的 ID Token 换成会话令牌。

```json
// 请求
{ "idToken": "<Google ID token JWT>" }

// 成功
{ "code": 0, "msg": "ok", "data": { "uid": "<sub>", "sessionToken": "...", "expiresAt": 1766035000000 } }
```

校验步骤见 `docs/开发文档.md` 8.4.2：JWKS 验签、`iss`、`aud`、`exp`，通过后取 `sub` 作为 `uid`。

### `GET /api/auth/me`

带 `Authorization: Bearer <sessionToken>`，返回 `{ uid, displayName }`；无效或过期返回 `code=401`。

### `POST /api/auth/signout`

带 `Authorization: Bearer <sessionToken>`，撤销当前会话。

### `GET /api/health`

返回 `{ "code": 0, "msg": "ok", "data": "up" }`。

### `POST /api/sync/push`

带 `Authorization: Bearer <sessionToken>`，批量上传本地变更（文档 11.3 / 17.4）。

```json
// 请求
{
  "babies": [ { "id": "...", "name": "Mia", "birthDate": "2026-01-01", "sex": "FEMALE",
                "profileImageUrl": null, "createdAt": 1, "updatedAt": 1, "deletedAt": null } ],
  "sleepRecords": [ { "id": "...", "babyId": "...", "type": "NAP", "startedAt": 2, "endedAt": 3,
                      "source": "MANUAL", "note": null, "isDeleted": false,
                      "createdAt": 2, "updatedAt": 2 } ],
  "careRecords": [ { "id": "...", "babyId": "...", "type": "FEEDING", "startedAt": 4, "endedAt": null,
                     "value": 120, "unit": "ml", "note": null, "isDeleted": false,
                     "createdAt": 4, "updatedAt": 4 } ]
}

// 成功
{ "code": 0, "msg": "ok", "data": {
    "results": {
      "babies": [ { "id": "...", "status": "applied", "updatedAt": 1 } ],
      "sleepRecords": [ { "id": "...", "status": "conflict", "updatedAt": 9 } ],
      "careRecords": []
    },
    "serverTime": 1798703410679
} }
```

- 冲突规则：`updatedAt` 大者胜；服务端版本更新时返回 `status: "conflict"`，客户端保留服务端版本。
- 幂等：同一 `id` + 同一 `updatedAt` 重复推送只应用一次。
- 归属隔离：`uid` 由会话决定，一个账号不能覆盖另一个账号的记录。
- 软删除：`isDeleted` / `deletedAt` 作为墓碑同步。

### `GET /api/sync/pull?since=<cursor>`

带 `Authorization: Bearer <sessionToken>`，增量拉取 `updatedAt > since` 的记录。

```json
{ "code": 0, "msg": "ok", "data": {
    "cursor": 1798703410679,
    "babies": [ ... ], "sleepRecords": [ ... ], "careRecords": [ ... ]
} }
```

`cursor` 为服务端时间戳，客户端保存后作为下次的 `since`。

### `GET /api/credits/balance`

带 `Authorization: Bearer <sessionToken>`，返回当前积分余额（文档 10.6）。
请求时会**懒发**当日积分（定时任务漏跑时的兜底）。

```json
{ "code": 0, "msg": "ok", "data": { "credits": 12 } }
```

### `POST /api/ai/ask`

带 `Authorization: Bearer <sessionToken>`，向 AI 助手提问；每次回答消耗 **2 积分**（文档 10.6.4）。

```json
// 请求
{ "requestId": "<UUID>", "question": "Why does my baby wake at night?" }

// 成功
{ "code": 0, "msg": "ok", "data": { "answer": "...", "credits": 4 } }

// 积分不足
{ "code": 402, "msg": "not enough credits", "data": { "credits": 1 } }
```

- `requestId` 作为幂等键（`ref_id = ai:<requestId>`），同一请求不会重复扣分。
- AI 调用失败会**退还积分**（`reason = ai_refund`）。
- 未配置 AI 提供方时 `answer` 为空串，接口仍然扣分（用于联调）。

### `GET /api/sessions`（可选）

需要环境变量 `ADMIN_TOKEN`，且请求带 `Authorization: Bearer <ADMIN_TOKEN>`；返回当前会话数量。

## 错误码

| code | 含义 |
| --- | --- |
| `0` | 成功 |
| `400` | 参数不合法（缺 `idToken`、JSON 不合法、未知路由） |
| `401` | 令牌无效 / 过期 / `aud` 不匹配 / 会话无效 |
| `402` | 积分不足 |
| `500` | 服务端异常 |

## 配置

复制 `.env.example` 为 `.env` 并填写：

| 变量 | 必填 | 说明 |
| --- | --- | --- |
| `GOOGLE_WEB_CLIENT_ID` | 是 | 与客户端 `local.properties` 的 `google.web.client.id` 一致 |
| `GOOGLE_ALLOWED_AUDIENCES` | 否 | 额外接受的 `aud`，逗号分隔 |
| `PORT` | 否 | 监听端口，默认 `8080` |
| `SESSION_TTL_HOURS` | 否 | 会话有效期，默认 `24` |
| `ADMIN_TOKEN` | 否 | 保护 `/api/sessions`，留空则禁用 |
| `SYNC_DB_PATH` | 否 | 云同步 SQLite 文件，默认 `./data/nura.db` |

## 运行

```powershell
cd server
npm install
node --env-file=.env src/server.js
```

没有 `.env` 时也可以直接用环境变量：

```powershell
$env:GOOGLE_WEB_CLIENT_ID = 'xxxx.apps.googleusercontent.com'
npm start
```

## 测试

```powershell
cd server
npm test
```

测试覆盖：令牌校验的本地失败路径、会话存储、HTTP 路由（用假 verifier，不联网）。
真实 Google ID Token 的端到端校验需要设备上有 Google 账号登录后取得 token。

## Docker 部署

```bash
# 构建
docker build -t nura-baby-server:latest .

# 运行（只绑定本机端口，由 nginx 做 HTTPS 反向代理）
docker run -d --name nura-baby-server \
  --restart unless-stopped \
  --memory=256m \
  -p 127.0.0.1:19080:8080 \
  -v /opt/nura-baby-server/data:/app/data \
  --env-file .env \
  nura-baby-server:latest

# 验证
curl http://127.0.0.1:19080/api/health
```

`.env` 必须包含 `GOOGLE_WEB_CLIENT_ID`（见 `.env.example`）。容器内监听 `8080`，
宿主机映射到 `127.0.0.1:19080`，再由 nginx 在 `443` 上终止 TLS 并反向代理。

## 与客户端的对接

客户端 `app/src/main/java/com/nurababy/app/auth/GoogleAuthApi.kt` 已按本契约预留接口。
后端部署后：

1. 在 `local.properties` 配置 `auth.base.url=http://<host>:<port>`（或环境变量 `NURA_AUTH_BASE_URL`）。
2. 实现 `GoogleAuthApi` 的 HTTP 版本（OkHttp 调用 `POST /api/auth/google`）。
3. 把 `MainViewModel.Factory` 的 `authApi` 从 `UnconfiguredGoogleAuthApi` 换成真实实现。

> 注意：**上线前必须使用 HTTPS**，不要在公网用明文 HTTP 传输 ID Token。
