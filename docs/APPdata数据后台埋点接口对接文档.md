- 管理台登录地址和管理员凭据通过独立安全渠道管理，禁止将凭据写入此文档。
- 埋点接口：`POST https://appdata.sharkai.club/api/track`
- 充值推送：`POST https://appdata.sharkai.club/api/recharge/push`

# APP 数据上报对接文档

> 版本 v2.0 ｜ 2026-12-18 ｜ 对应服务端 stats-server 1.0.0
> 对接方：各 APP 客户端（Android）开发、各 APP 服务端开发
> 维护方：数据后台（本文档末尾有联调与上线检查项）

---

## 0. 先看这一页

整套体系只有 **两个接口**：

| 接口 | 谁调用 | 干什么 | 鉴权 |
| --- | --- | --- | --- |
| `POST /api/track` | APP 客户端 | 上报 安装 / 注册 / 活跃 | Header `X-Track-Key` |
| `POST /api/recharge/push` | APP **服务端** | 推送充值订单 | Header `X-Push-Key` + IP 白名单 |

谁看哪几节：

- **客户端开发**：第 1、2、3、4、6、7 节 + 第 9 节客户端部分
- **APP 服务端开发**：第 1、2、5、6、7 节 + 第 9 节服务端部分
- **测试/QA**：第 7 节（照抄 curl 就能跑通）
- **合规/发行**：第 8 节（Google Play 数据安全表单怎么填）

三条硬约束，先记住：

1. 客户端**只报 3 个事件**：`install`、`register`、`active`，不要自己发明事件名。
2. **充值绝不由客户端上报**，只由 APP 服务端推送，客户端不参与。
3. 不采集任何系统设备标识（GAID / IMEI / OAID / AndroidID / MAC / 机型 / 系统版本 / 时区 / 网络类型），只用 APP 自己生成的 `aid`。

---

## 1. 基础信息

### 1.1 地址

| 环境 | 地址 |
| --- | --- |
| 生产 | `https://appdata.sharkai.club`（统一入口，页面、埋点接口、充值推送同域；客户端请使用域名，不要硬编码 IP） |
| 测试 | 同上（联调在管理台新建一个单独的 APP 拿它自己的密钥，不要用正式 APP 的密钥） |

### 1.2 通用约定

- 方法：全部 `POST`，`Content-Type: application/json; charset=utf-8`
- 编码：UTF-8；时间戳：13 位毫秒
- 网络：客户端请用 HTTPS；明文 HTTP 可能被运营商劫持
- 响应包体结构固定：

```json
{ "code": 0, "msg": "ok", "data": null }
```

**注意：HTTP 状态码恒为 200，业务成功与否看响应体里的 `code`。** 不要用 HTTP 状态码判断成功。

| code | 含义 | 客户端/服务端该怎么做 |
| --- | --- | --- |
| `0` | 成功（重复事件也算成功） | 什么都不用做 |
| `400` | 参数不合法 | 修代码，不要重试 |
| `401` | 密钥错、APP 未登记或被停用、事件名非法 | 修配置，不要重试，找数据后台确认 |
| `403` | 充值推送来源 IP 不在白名单 | 找数据后台加 IP |
| `500` | 服务端异常 | 可重试 1 次 |

### 1.3 密钥怎么拿

找我（数据后台维护方）按包名登记 APP，会给你两把 32 位密钥：

- `X-Track-Key`：给**客户端**，打进 APP（建议放在 `BuildConfig` 或 native 层，不要明文写死在 Java 常量里）
- `X-Push-Key`：**只给 APP 服务端**，绝对不要下发到客户端

密钥泄漏时告诉我，我会立即轮换，旧密钥同时失效。

---

## 2. 身份规则（必读，决定数据准不准）

后台所有「用户」维度的指标（注册数、付费人数、留存）都按一个**统计主体**计算：

```
subject_id = uid 非空 ? uid : aid
```

| 字段 | 谁生成 | 说明 |
| --- | --- | --- |
| `aid` | APP 本地 | 首次启动生成 UUID，存本地（SharedPreferences / DataStore），之后一直复用。卸载重装会重新生成 |
| `uid` | 业务系统 | 你自己账号体系里的用户 ID；未登录、未注册、免注册 APP 一律传空串 `""` |

两类 APP：

| 场景 | 客户端怎么做 |
| --- | --- |
| 有账号体系 | `install`、`active`、`register` 三个事件都发；登录后 `active` 带 `uid` |
| 免注册（打开即玩） | 只发 `install`、`active`，`uid` 永远传 `""`，**永远不发 `register`** |

四条纪律：

1. 免注册 APP **不要伪造 uid**（比如把 `aid` 当 `uid` 传），否则后台会把游客算成注册用户，注册量直接变假数。
2. `uid` 字段永远要传，只是可以是空串。**不要传 `null`、不要传字符串 `"null"`、不要传 `"0"`**。
3. `uid` 一旦变化（比如换绑账号），按新 `uid` 重新发一次 `register` 是允许的，后台按 `(app, uid)` 唯一记录。
4. 同一个 `uid` 在多台设备登录：`aid` 不同，但 `subject_id` 相同，后台按 `uid` 去重，不会重复计注册。

---

## 3. 客户端接口：`POST /api/track`

```
POST https://appdata.sharkai.club/api/track
Content-Type: application/json; charset=utf-8
X-Track-Key: <该 APP 的 trackKey>
```

### 3.1 请求字段（7 个，三个事件共用）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `app` | string | 是 | 包名，取 `BuildConfig.APPLICATION_ID` |
| `event` | string | 是 | 只允许 `install` / `register` / `active` |
| `eid` | string | 是 | 事件唯一 ID，UUID，每次上报新生成，服务端靠它去重 |
| `aid` | string | 是 | APP 本地生成的 UUID（见第 2 节） |
| `uid` | string | 是（可空串） | 未登录/免注册传 `""` |
| `name` | string | 否 | **仅 `register` 填**：注册用户名（显示名），最长 64 字符；其他事件传 `""` |
| `ts` | long | 是 | `System.currentTimeMillis()`，13 位毫秒；与服务端相差超过 7 天时会以服务端时间为准 |

示例（已登录用户的一次活跃）：

```json
{
  "app": "com.xxx.game1",
  "event": "active",
  "eid": "8f14e45f-ce74-4c1f-b1b5-2f1c0b3f9a11",
  "aid": "3b7d1c92-5a40-4e88-9d21-77ee0c4b6a02",
  "uid": "1000231",
  "name": "",
  "ts": 1766035000000
}
```

成功响应：

```json
{ "code": 0, "msg": "ok", "data": null }
```

### 3.2 三个事件什么时候发

| 事件 | 触发时机 | 关键要求 |
| --- | --- | --- |
| `install` | **首次启动时**（本地没有 `aid`，生成了新 `aid` 的那一次） | 每个 `aid` 只上报一次；服务端对 `(app, aid, install)` 建了唯一键，重复上报也只算一次 |
| `register` | **注册/首次登录成功之后**（账号体系里创建出 uid 的时刻） | 必须带 `uid`；`name` 传注册用户名；老用户登录**不要**发这个事件 |
| `active` | 冷启动上报一次；从后台回前台每次上报一次 | 不需要节流，服务端按 `subject_id + 天` 去重，同一天多次只算一个活跃 |

补充规则：

- `install` 的 `uid` 一定是 `""`（此时还没登录）。
- `register` 之后建议立刻补一条 `active`（带 `uid`），这样当天活跃与注册都能对上。
- 时间统一用设备时间即可，不用信任到秒级精度。

### 3.3 失败怎么处理（很重要，别把主线程卡住）

- 超时时间 **3 秒**；异步线程 / 协程上报，**绝不能在主线程同步调用**。
- 失败（超时、网络错误、`code=500`）**重试 1 次**即可；仍失败就**丢弃**，不做本地队列、不做持久化。
- `400` / `401` 不要重试，这是配置错了，重试只会刷错误日志。
- 上报失败**不能影响**任何业务逻辑（登录、支付、进入游戏）。
- `eid` 每次上报都**新生成**；只有「同一条事件的重试」才复用同一个 `eid`。

### 3.4 参考实现（Kotlin，OkHttp）

```kotlin
object StatsTracker {
    private const val URL = "https://appdata.sharkai.club/api/track"
    private const val TRACK_KEY = BuildConfig.STATS_TRACK_KEY
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    fun track(context: Context, event: String, uid: String, name: String = "") {
        val app = context.packageName
        val aid = DeviceId.getAid(context)      // 自己实现：UUID 存 SharedPreferences
        val payload = JSONObject()
            .put("app", app)
            .put("event", event)
            .put("eid", UUID.randomUUID().toString())
            .put("aid", aid)
            .put("uid", uid)
            .put("name", if (event == "register") name.take(64) else "")
            .put("ts", System.currentTimeMillis())
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder().url(URL).header("X-Track-Key", TRACK_KEY).post(body).build()

        fun send(retry: Boolean) {
            client.newCall(req).enqueue(object : Callback {
                override fun onFailure(c: Call, e: IOException) {
                    if (retry) send(false)      // 只重试 1 次
                }
                override fun onResponse(c: Call, r: Response) {
                    r.use {
                        val code = JSONObject(it.body?.string() ?: "{}").optInt("code", -1)
                        if (code == 500 && retry) send(false)
                    }
                }
            })
        }
        send(true)
    }
}
```

调用位置：

```kotlin
// Application.onCreate 或首个 Activity 启动时
if (DeviceId.ensureAid(this)) StatsTracker.track(this, "install", "")
// 注册成功回调里
StatsTracker.track(this, "register", user.id, user.nickname)
StatsTracker.track(this, "active", user.id)
// 冷启动 / 回前台
StatsTracker.track(this, "active", Session.uidOrEmpty())
```

---

## 4. 免注册 APP 怎么接（和上一节只有两处不同）

| 点 | 做法 |
| --- | --- |
| `uid` | 永远传 `""` |
| `register` | 永远不发 |
| 报表表现 | 该 APP 的注册列显示 `—`，转化率不计算，不是 0% |

服务端在 `app_info.has_account` 里标了 0，报表层据此隐藏注册相关指标，所以**一定要在登记 APP 时说明「这个 APP 没有账号体系」**。

免注册模式的精度上限：卸载重装会生成新 `aid`，会被算成新用户。这是没有可信身份时固有的限制。如果某款 APP 接了 Google Play Games 登录，那它应该按「有账号 APP」接，`uid` 用 Google 的 player id。

---
## 5. 充值推送接口：`POST /api/recharge/push`（APP 服务端调用）

```
POST https://appdata.sharkai.club/api/recharge/push
Content-Type: application/json; charset=utf-8
X-Push-Key: <该 APP 的 pushKey>
```

### 5.1 什么时候推

在 **Google Play 服务端校验通过、道具已发货** 之后立即推送（就是你服务端确认这笔订单真实有效的那一刻）。不要等客户端回执，客户端可能杀进程、断网。

### 5.2 请求字段

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `app` | string | 是 | 包名，与客户端上报的 `app` 完全一致 |
| `orderId` | string | 是 | **Google Play 的 orderId**（形如 `GPA.3312-1234-5678-90123`），一单一个，唯一 |
| `uid` | string | 二选一 | 业务用户 ID；免注册 APP 传 `""` |
| `aid` | string | 二选一 | 客户端上报过的 `aid`；有 `uid` 时也建议带上，便于归因 |
| `amount` | int | 是 | 实付金额，单位 **分**（6.99 美元传 `699`） |
| `currency` | string | 是 | ISO 4217 三位币种码，如 `USD`、`JPY`、`EGP` |
| `paidAt` | long | 否 | 支付时间，13 位毫秒；不传用接收时间 |

`uid` 与 `aid` **不能同时为空**。有账号体系传 `uid`；免注册 APP 传 `aid`。

示例：

```json
{
  "app": "com.xxx.game1",
  "orderId": "GPA.3312-1234-5678-90123",
  "uid": "1000231",
  "aid": "3b7d1c92-5a40-4e88-9d21-77ee0c4b6a02",
  "amount": 699,
  "currency": "USD",
  "paidAt": 1766035000000
}
```

响应：

```json
{ "code": 0, "msg": "ok", "data": null }
```

### 5.3 幂等与补推（一定要做）

- 后台对 `(app, orderId)` 建了唯一键：**同一笔订单重复推送只算一次**，不会重复计钱，也不会报错。
- 所以补推策略很简单：推送失败就把 `orderId` 记到本地待推表，定时任务每 5～10 分钟重推一次，直到成功；**全量重推历史订单也是安全的**。
- 建议顺带做一次「日对账」：每天把当天 Play 订单列表整体重推一遍，防止漏推。
- 金额必须是**实际支付金额**（含税、扣掉优惠后的实收），不要传道具标价。

### 5.4 参考实现（Java / Spring）

```java
public void pushRecharge(String app, String orderId, String uid, String aid, int amountMinor, String currency, long paidAt) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("app", app);
    body.put("orderId", orderId);
    body.put("uid", uid == null ? "" : uid);
    body.put("aid", aid == null ? "" : aid);
    body.put("amount", amountMinor);
    body.put("currency", currency);
    body.put("paidAt", paidAt);

    HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://appdata.sharkai.club/api/recharge/push"))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("X-Push-Key", pushKey)          // 配置项，不要硬编码
            .timeout(Duration.ofSeconds(5))
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
            .build();

    HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    int code = objectMapper.readTree(resp.body()).path("code").asInt(-1);
    if (code != 0) {
        // 记入待推表，定时重推；不要抛异常影响发货流程
        log.warn("recharge push failed, orderId={}, code={}, body={}", orderId, code, resp.body());
    }
}
```

要点：**推送失败不要影响发货**，只记录待重推。

---

## 6. 错误码与排查

| 场景 | 响应 | 处理 |
| --- | --- | --- |
| 成功 / 重复上报 | `{"code":0}` | 正常，无需处理 |
| 包名没登记 / 被停用 | `{"code":401,"msg":"app not registered"}` | 找数据后台登记或启用该 APP |
| 密钥不对 | `{"code":401,"msg":"bad track key"}` / `"bad push key"` | 检查是不是拿错了 `pushKey` 当 `trackKey` |
| 事件名写错 | `{"code":401,"msg":"bad event name"}` | 只能是 `install/register/active` |
| 缺 eid 或 aid | `{"code":400,"msg":"eid and aid required"}` | 补字段 |
| register 没带 uid | `{"code":400,"msg":"register requires uid"}` | 有账号 APP 才发 register，且必须带 uid |
| 缺 app | `{"code":400,"msg":"app required"}` | 补包名 |
| 推送 IP 不在白名单 | `{"code":403,"msg":"ip not allowed"}` | 提供服务器出口 IP，加到该 APP 的白名单 |
| 充值缺 orderId | `{"code":400,"msg":"orderId required"}` | 补 Play orderId |
| uid 与 aid 都空 | `{"code":400,"msg":"uid and aid cannot both be empty"}` | 至少传一个 |
| 金额缺失/负数 | `{"code":400,"msg":"amount required"}` | 传正整数（分） |
| 币种不是三位 | `{"code":400,"msg":"currency should be 3 letters"}` | 用 ISO 4217，如 `USD` |
| 服务端异常 | `{"code":500,"msg":"server error"}` | 重试 1 次；持续失败联系数据后台 |

> 所有错误 **HTTP 状态码都是 200**，只看响应体的 `code` 和 `msg`。

---

## 7. 联调用例（拿到密钥后照抄执行）

把下面的 `appdata.sharkai.club`、`<APP>`、`<TRACK_KEY>`、`<PUSH_KEY>`、`com.xxx.game1` 换成你自己的。

### 7.1 健康检查

```bash
curl -s https://appdata.sharkai.club/api/health
# 期望: {"code":0,"msg":"ok","data":"up"}
```

### 7.2 安装上报

```bash
curl -s -X POST https://appdata.sharkai.club/api/track \
  -H "Content-Type: application/json; charset=utf-8" \
  -H "X-Track-Key: <TRACK_KEY>" \
  -d '{"app":"com.xxx.game1","event":"install","eid":"11111111-1111-1111-1111-111111111111","aid":"aaaaaaaa-1111-2222-3333-444444444444","uid":"","name":"","ts":1766035000000}'
# 期望: {"code":0,"msg":"ok","data":null}
```

### 7.3 同一台设备重复上报安装（应幂等，不重复计数）

```bash
curl -s -X POST https://appdata.sharkai.club/api/track \
  -H "Content-Type: application/json; charset=utf-8" \
  -H "X-Track-Key: <TRACK_KEY>" \
  -d '{"app":"com.xxx.game1","event":"install","eid":"22222222-1111-1111-1111-111111111111","aid":"aaaaaaaa-1111-2222-3333-444444444444","uid":"","name":"","ts":1766035001000}'
# 期望: {"code":0,...}
```

### 7.4 活跃上报

```bash
curl -s -X POST https://appdata.sharkai.club/api/track \
  -H "Content-Type: application/json; charset=utf-8" \
  -H "X-Track-Key: <TRACK_KEY>" \
  -d '{"app":"com.xxx.game1","event":"active","eid":"33333333-1111-1111-1111-111111111111","aid":"aaaaaaaa-1111-2222-3333-444444444444","uid":"","name":"","ts":1766035002000}'
```

### 7.5 注册上报（带用户名）

```bash
curl -s -X POST https://appdata.sharkai.club/api/track \
  -H "Content-Type: application/json; charset=utf-8" \
  -H "X-Track-Key: <TRACK_KEY>" \
  -d '{"app":"com.xxx.game1","event":"register","eid":"44444444-1111-1111-1111-111111111111","aid":"aaaaaaaa-1111-2222-3333-444444444444","uid":"1000231","name":"测试玩家","ts":1766035003000}'
# 期望: {"code":0,...}
```

### 7.6 反向用例：注册不带 uid（应被拒）

```bash
curl -s -X POST https://appdata.sharkai.club/api/track \
  -H "Content-Type: application/json" \
  -H "X-Track-Key: <TRACK_KEY>" \
  -d '{"app":"com.xxx.game1","event":"register","eid":"55555555-1111-1111-1111-111111111111","aid":"aaaaaaaa-1111-2222-3333-444444444444","uid":"","name":"x","ts":1766035004000}'
# 期望: {"code":400,"msg":"register requires uid"}
```

### 7.7 反向用例：密钥错（应被拒）

```bash
curl -s -X POST https://appdata.sharkai.club/api/track \
  -H "Content-Type: application/json" \
  -H "X-Track-Key: wrong-key" \
  -d '{"app":"com.xxx.game1","event":"active","eid":"66666666-1111-1111-1111-111111111111","aid":"aaaaaaaa-1111-2222-3333-444444444444","uid":"","name":"","ts":1766035005000}'
# 期望: {"code":401,"msg":"bad track key"}
```

### 7.8 充值推送

```bash
curl -s -X POST https://appdata.sharkai.club/api/recharge/push \
  -H "Content-Type: application/json; charset=utf-8" \
  -H "X-Push-Key: <PUSH_KEY>" \
  -d '{"app":"com.xxx.game1","orderId":"GPA.TEST-0001","uid":"1000231","aid":"aaaaaaaa-1111-2222-3333-444444444444","amount":699,"currency":"USD","paidAt":1766035006000}'
# 期望: {"code":0,...}
```

### 7.9 重复推送同一笔订单（应幂等）

再执行一次 7.8，期望仍是 `{"code":0,...}`，后台订单数不会变。

### 7.10 到管理台核对

用 `admin` 账号登录管理台：

1. 大盘总览：当天 安装 1、注册 1、活跃 1、充值 $6.99
2. APP 详情：按日表里当天一行，注册率 100%
3. 用户明细：能看到 `1000231 / 测试玩家`
4. 充值订单：能看到 `GPA.TEST-0001 / 6.99 USD`

数字对得上，联调就算通过。

---

## 8. 合规与隐私（Google Play 上架必看）

后台只收集三类数据，全部是 APP 自己产生的，**不碰系统设备标识**：

| 收集内容 | 用途 | 说明 |
| --- | --- | --- |
| APP 自生成 `aid`（UUID） | 统计装机与活跃 | 不读 GAID / IMEI / OAID / AndroidID / MAC |
| 业务 `uid` 与注册用户名 | 统计注册与用户明细 | 用户名仅做展示，最长 64 字符，请勿传手机号/邮箱/密码 |
| 充值订单（金额、币种、orderId） | 统计收入 | 由 APP 服务端推送，客户端不参与 |

对 Google Play「数据安全」表单的影响：

1. **不要**在 Manifest 里声明 `com.google.android.gms.permission.AD_ID`，本方案完全不需要广告 ID。
2. 数据安全表单中需要勾选「用户 ID」与「应用内操作」被收集，用途选「分析」，并勾选「传输中加密」（HTTPS）。
3. 隐私政策里加一句：本应用会收集设备上随机生成的匿名标识、账号 ID 及购买记录，仅用于产品运营分析，不用于广告投放，不共享给第三方。
4. 面向儿童的 APP（Families 计划）：`aid` 属于匿名标识，但仍建议在隐私政策中写明；不要把用户名用于任何个性化展示。
5. 后台保留期：事件明细默认长期保留，如需按政策清理，告诉我加定期清理任务。

---

## 9. 上线前检查清单

**客户端开发**

- [ ] `aid` 只在首次启动生成一次，且存本地；杀进程、升级版本后保持不变
- [ ] `install` 只在生成新 `aid` 的那次启动上报
- [ ] `register` 只在注册/首次创建账号成功时上报，带 `uid` 和 `name`
- [ ] `active` 冷启动 + 回前台都上报
- [ ] 上报异步、超时 3 秒、失败重试 1 次后丢弃，不影响业务
- [ ] `app` 用 `BuildConfig.APPLICATION_ID`，不要写死字符串
- [ ] 密钥不打印到日志，不在崩溃上报里带出去
- [ ] 用正式包在真机上跑一遍第 7 节的用例

**APP 服务端开发**

- [ ] Play 服务端校验通过、发货成功后调 `/api/recharge/push`
- [ ] `orderId` 用 Play 的 orderId，`amount` 单位是分，`currency` 三位码
- [ ] 推送失败记待推表，定时重推（可全量重推）
- [ ] `pushKey` 放配置/密钥管理，不进代码仓库
- [ ] 提供服务器出口 IP（需要加白名单时）

**数据后台（我方）**

- [ ] 按包名登记 APP，标记是否有账号体系，发放两把密钥
- [ ] 配好充值推送 IP 白名单
- [ ] 域名 + HTTPS 就绪，管理台账号分配（发数据的同事用 VIEWER）
- [ ] 联调当天在管理台核对数字，确认无误后通知各 APP 发版

---

## 10. FAQ

**Q：能不能一条请求批量上报多个事件？**
A：当前是单事件接口。客户端按事件逐条发即可，单 APP 日活 1500 的量级完全够用；真到了每秒几百条再找我加批量接口。

**Q：用户断网时的事件要不要补发？**
A：不需要。这套指标体系看的是趋势，丢几条不影响判断，做本地队列反而容易在恢复网络时集中打爆接口、也会把过期活跃算到错误日期。

**Q：同一天多次打开 APP，活跃会不会算很多次？**
A：不会。服务端按 `subject_id + 自然日` 去重，一天只算一个活跃；你随便报。

**Q：客户端时间不准会怎样？**
A：与服务端相差 7 天以内按客户端时间归日，超过就用服务端时间。设备时间明显错误（比如 1970 年）会被纠正。

**Q：我们 APP 既有游客又有账号，怎么算？**
A：游客阶段 `uid=""`，活跃按 `aid` 算；登录后带 `uid`，活跃按 `uid` 算。同一天游客转登录，可能被算成 2 个活跃——这是可接受的，别为了凑数去改逻辑。

**Q：免注册 APP 想看「注册」怎么办？**
A：看不了，也不该看。免注册场景下「注册」这个动作不存在，报表里显示 `—`。

**Q：充值金额能不能传小数（6.99）？**
A：不能，必须传整数分（`699`）。传小数会被当成非法参数。

**Q：一个 APP 能不能申请多个 trackKey？**
A：一个包名一把。多渠道包如果包名不同，按不同 APP 登记；如果只是同一包名的不同分发渠道，先按一个 APP 统计。

**Q：数据多久能看到？**
A：管理台大盘和详情**当天实时**（含刚才上报的数据）；「按日数据」宽表由每天 02:00 的聚合任务生成，也可以让后台手动补跑。

**Q：接口地址会不会变？**
A：域名固定后不会变；如需换域名会提前一周通知，并保留旧域名 301。

---

## 附：需要向数据后台提供的信息（一次性）

| 项 | 示例 |
| --- | --- |
| APP 名称 + 包名 | 消消乐 / `com.xxx.match3` |
| 是否有账号体系 | 有 / 无 |
| 客户端负责人 | 姓名 + 联系方式 |
| 服务端负责人（充值推送） | 姓名 + 联系方式 |
| 充值推送的服务器出口 IP | `1.2.3.4`（没有固定 IP 可先不加白名单） |
| 计划上线时间 | 用于安排联调 |