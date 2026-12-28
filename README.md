# Nura Baby

Android 婴儿睡眠与育儿 App（Kotlin + Jetpack Compose + Room）。产品与工程规格见
`docs/开发文档.md`，埋点与充值推送的接口契约见 `docs/APPdata数据后台埋点接口对接文档.md`，
竞品（Napper）分析资料见 `docs/Napper _20261224-1209.docx`。

当前状态：**P0 本地睡眠记录里程碑已完成**（离线、无网络权限、无登录），第 2 阶段"睡眠核心补全"与第 3 阶段主体已完成，正在推进第 4 阶段"扩展记录与共享"。

## 已实现（P0）

- 宝宝档案：创建 / 修改单个本地档案（昵称、出生日期、校验）
- 睡眠计时：开始 / 结束，进程重启后可恢复未结束记录与已计时长
- 睡眠补录：手动输入起止时间，支持跨日，不允许重叠、不允许未来结束时间
- 睡眠记录列表：编辑、软删除 + Snackbar「Undo」撤销
- 今日概览：按本地时区统计当天睡眠总时长（跨日记录只累计当天部分）
- 夜间深色模式（跟随系统）、主操作按钮 ≥56dp
- 数据模型与文档 6.1/6.2 对齐，Room schema v2 + `MIGRATION_1_2`（schema 导出在 `app/schemas/`）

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

## 代码结构

```text
app/src/main/java/com/nurababy/app/
├── MainActivity.kt
├── data/            # Room entities / DAO / 数据库与迁移 / 仓储 / 校验 / 领域错误
├── notification/    # 计时持久通知与通知动作广播接收器
├── prediction/      # 唤醒窗口规则引擎（可回归测试，无 Android 依赖）
└── ui/              # Compose 界面、ViewModel、主题与配色、日历/格式化工具、文案映射
app/src/test/        # JVM 单元测试（校验、格式化、睡眠类型、日历、趋势、预测、护理）
app/src/androidTest/ # 仪器测试（Room 迁移回归：1→2、2→3、1→3）
app/schemas/         # Room schema JSON（2/3 由 Room 导出；1.json 依据 v1 实体手工补录，勿删，迁移测试依赖）
```

## 后续（未开始）

- 预测细化：趋势页日历模式、预测反馈"不准"、可解释依据的展开查看
- 第 4 阶段剩余：云端同步、照护者共享、白噪音、数据导出（需先定接口契约）
- 账号与数据：Google 登录、云同步、埋点（install / register / active）
- 订阅与上架：Play Billing、隐私政策、Data Safety、本地化
