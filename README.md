# Nura Baby

Android 婴儿睡眠与育儿 App（Kotlin + Jetpack Compose + Room）。产品与工程规格见
`docs/开发文档.md`，埋点与充值推送的接口契约见 `docs/APPdata数据后台埋点接口对接文档.md`，
竞品（Napper）分析资料见 `docs/Napper _20261224-1209.docx`。

当前状态：**P0 本地睡眠记录里程碑已完成**，第 2 阶段"睡眠核心补全"、第 3 阶段"预测与趋势"主体、第 4 阶段的喂养/护理记录已完成；已按接口契约接入埋点客户端（`install / register / active`）与 Google 登录（Credential Manager），尚未接入云同步。

## 已实现（P0）

- 宝宝档案：创建 / 修改单个本地档案（昵称、出生日期、校验）
- 睡眠计时：开始 / 结束，进程重启后可恢复未结束记录与已计时长
- 睡眠补录：手动输入起止时间，支持跨日，不允许重叠、不允许未来结束时间
- 睡眠记录列表：编辑、软删除 + Snackbar「Undo」撤销
- 今日概览：按本地时区统计当天睡眠总时长（跨日记录只累计当天部分）
- 夜间深色模式（跟随系统）、主操作按钮 ≥56dp
- 数据模型与文档 6.1/6.2 对齐（Room schema 已演进到 v3，迁移见下方各阶段；schema 导出在 `app/schemas/`）

## 已实现（第 2 阶段）

- 夜醒记录（`NIGHT_WAKE`）与睡眠状态衔接：睡眠中「Night wake」结束本次睡眠并开始夜醒计时，夜醒中「Back to sleep」结束夜醒并开始新的睡眠
- 今日概览只统计睡眠（不含夜醒时长）；记录卡片显示类型标签（Nap / Night sleep / Night wake）
- 睡眠日历：记录页月历标记有记录的日期，点选某天筛选记录列表，可切月、可回全部
- 编辑记录不再改写其睡眠类型
- 计时通知：持久通知 + 系统 Chronometer（不启动前台服务），带「End sleep / Back to sleep」快捷操作；`POST_NOTIFICATIONS` 只在首次开始计时时请求，拒绝不影响计时

## 已实现（第 3 阶段）

- 唤醒窗口规则引擎（`SleepPredictor`，规则版本 `1.0`）：月龄区间（0–3 月 45–90min、4–6 月 90–150min、7–12 月 120–180min、13–24 月 150–300min、≥25 月 300–360min）+ 最近一次醒来时间 → 输出建议**区间**
- 置信度按近 7 天有效数据天数（<2 低 / 2–6 中 / 7 高）；无近期参考（>24h）或数据不足时只给月龄区间参考；睡眠进行中不产生建议；异常记录不参与
- Today 页「Next sleep」卡片：建议区间、醒后时长 vs 唤醒窗口、置信度、数据依据、非医疗建议声明
- 时间表页（Schedule）：今日计划 = 下一次睡眠建议卡 + 今日实际记录时间线（按时间排序）；数据不足 / 计时进行中时给出明确提示
- 趋势页（Trends）：7 天 / 30 天切换；区间总睡眠、小睡次数、夜醒次数与每日睡眠柱状图（跨夜记录按天切分，夜醒不计入睡眠）
- 底部导航扩展为 5 个 Tab：Today / Records / Schedule / Trends / Baby

## 已实现（第 4 阶段 · 进行中）

- 喂养 / 护理记录（`CareRecord`，文档 6.3）：5 种类型（Feeding / Diaper / Solids / Temperature / Medicine）+ 时间 + 数值/单位（按类型给默认单位）+ 备注
- Today 页快捷入口「Feeding」「Care」打开编辑弹窗；今日「Feeding & care today」列表，软删 + Snackbar「Undo」撤销
- 校验：时间不可为未来、数值 ≥ 0；记录时间可手动修改（补录）
- Room schema v3 + `MIGRATION_2_3`（新增 `care_record` 表），迁移测试覆盖 2→3 与 1→3

## 已实现（埋点客户端 · 按 `docs/APPdata数据后台埋点接口对接文档.md`）

- `analytics/` 模块：只允许 `install` / `register` / `active` 三个事件；7 字段 payload（`app` 取 `BuildConfig.APPLICATION_ID`、`eid` 每次新 UUID、`aid` 本地持久化、`uid` 未登录为空串、`name` 仅 register 且截断 64 字符、`ts` 13 位毫秒）
- 上报时机：`NuraApplication.onCreate` → 首次生成 aid 时报一次 `install`；`MainActivity.onResume` → 冷启动与每次回前台报 `active`；`trackRegister(uid, name)` 已留好，接入 Google 登录后调用
- 网络：OkHttp，连接/读/写 3 秒超时，协程 `Dispatchers.IO`，从不主线程；`HTTP 恒 200`，只按 body `code` 判断；`code=500` 或网络失败**重试 1 次（复用同一 eid）**，`400/401` 不重试；失败只 `Log.w`，不落队列、不影响业务
- 隐私：`aid` 为本地随机的 UUID（SharedPreferences），**不采集任何设备标识**（无 AD_ID/IMEI/OAID/AndroidID/MAC/机型/系统版本等）
- Track Key 不进仓库：在 `local.properties` 写 `stats.track.key=<32位 key>`，或设环境变量 `NURA_STATS_TRACK_KEY`，构建时写入 `BuildConfig.STATS_TRACK_KEY`；**key 为空时客户端跳过一切上报**
- Manifest 新增 `INTERNET` 权限（P0 阶段"零权限离线"到此结束）与 `android:name=".NuraApplication"`

## 已实现（Google 登录 · 文档 8）

- `auth/` 模块：`GoogleAuthClient`（Credential Manager + `GetGoogleIdOption`，取 Google 账号唯一 id 作为 `uid`，异常分为 成功 / 取消 / 失败）；`SessionStore`（SharedPreferences 存 `uid` + 显示名 + 已上报 `register` 的 uid 集合）；`RegistrationRules`（**同一 uid 只报一次 `register`**、空 uid 永不报）
- Profile 页（Baby tab）新增「Google account」卡片：未登录显示 **Sign in with Google**，已登录显示 `Signed in as …` + **Sign out**；登录完全可选，未登录时记录照常保存在本机
- 与埋点联动（文档 9.3 / 17.9）：登录成功后首次见到的 uid 上报 `register`（`name` 取 Google 显示名）并立刻补一条带 uid 的 `active`；之后每次 `active` 的 uid 来自 `SessionStore`，**退出登录后自动回到 `""`**
- 云同步与"登录后合并/新建云端档案"（文档 8.3）在云同步落地时实现；当前登录仅存会话与埋点身份
- 配置：`local.properties` 写 `google.web.client.id=<Web 客户端 ID>`（或环境变量 `NURA_GOOGLE_WEB_CLIENT_ID`）→ `BuildConfig.GOOGLE_WEB_CLIENT_ID`；**未配置时登录按钮禁用并提示**

## 构建与测试

环境要求：JDK 17、Android SDK（`compileSdk / targetSdk 36`，`minSdk 26`）、Gradle wrapper 自带。

```powershell
# 单元测试（JVM）
.\gradlew.bat :app:testDebugUnitTest

# 构建 Debug APK
.\gradlew.bat :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 迁移测试（需要连接设备或模拟器）
.\gradlew.bat :app:connectedDebugAndroidTest
```

## 签名（debug 与 release 共用同一个 keystore）

- 密钥库：`keystore/nura-baby.jks`（PKCS12，alias `nurababy`，RSA 2048，有效期 10000 天）
- 口令与路径：`key.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`）
- **两者都在 `.gitignore` 中，不进仓库**；请离线妥善备份（丢失后无法覆盖更新已上架应用，除非启用 Play App Signing）
- `app/build.gradle.kts` 里的 `signingConfigs.shared` 同时用于 `debug` 与 `release`；缺少 `key.properties` 时自动回退（默认 debug 签名 / 未签名 release）
- 证书指纹（Google Cloud 的 Android OAuth 客户端填这个 SHA-1）：
  - SHA-1：`C9:3A:CC:B5:C8:DD:13:F4:B6:47:BF:BE:F8:F0:5E:16:F6:21:E5:6B`
  - SHA-256：`2A:4B:6A:3C:A7:6E:83:F3:26:10:44:7B:E6:68:14:EF:9C:E1:0D:E0:84:39:E8:16:20:32:EE:1F:15:55:06:7B`

## 代码结构

```text
app/src/main/java/com/nurababy/app/
├── MainActivity.kt
├── NuraApplication.kt
├── analytics/       # 埋点客户端（install / register / active，不采集设备标识）
├── auth/            # Google 登录（Credential Manager）、会话存储、register 上报规则
├── data/            # Room entities / DAO / 数据库与迁移 / 仓储 / 校验 / 领域错误
├── notification/    # 计时持久通知与通知动作广播接收器
├── prediction/      # 唤醒窗口规则引擎（可回归测试，无 Android 依赖）
└── ui/              # Compose 界面、ViewModel、主题与配色、日历/格式化工具、文案映射
app/src/test/        # JVM 单元测试（校验、格式化、睡眠类型、日历、趋势、预测、护理、埋点）
app/src/androidTest/ # 仪器测试（Room 迁移回归：1→2、2→3、1→3）
app/schemas/         # Room schema JSON（2/3 由 Room 导出；1.json 依据 v1 实体手工补录，勿删，迁移测试依赖）
```

## 后续（未开始）

- 预测细化：趋势页日历模式、预测反馈"不准"、可解释依据的展开查看
- 第 4 阶段剩余：云端同步、照护者共享、白噪音、数据导出（需先定接口契约）
- 账号与数据：云同步与冲突处理（文档 17.4）、登录后合并/新建云端档案（8.3）、账号删除（8.1）、服务端登录令牌校验（8.4）
- 订阅与上架：Play Billing、隐私政策、Data Safety、本地化
