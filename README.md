# Nura Baby

Android 婴儿睡眠与育儿 App（Kotlin + Jetpack Compose + Room）。产品与工程规格见
`docs/开发文档.md`，埋点与充值推送的接口契约见 `docs/APPdata数据后台埋点接口对接文档.md`，
竞品（Napper）分析资料见 `docs/Napper _20261224-1209.docx`。

当前状态：**P0 本地睡眠记录里程碑已完成**（离线、无网络权限、无登录），正在推进文档第 2 阶段"睡眠核心补全"。

## 已实现（P0）

- 宝宝档案：创建 / 修改单个本地档案（昵称、出生日期、校验）
- 睡眠计时：开始 / 结束，进程重启后可恢复未结束记录与已计时长
- 睡眠补录：手动输入起止时间，支持跨日，不允许重叠、不允许未来结束时间
- 睡眠记录列表：编辑、软删除 + Snackbar「Undo」撤销
- 今日概览：按本地时区统计当天睡眠总时长（跨日记录只累计当天部分）
- 夜间深色模式（跟随系统）、主操作按钮 ≥56dp
- 数据模型与文档 6.1/6.2 对齐，Room schema v2 + `MIGRATION_1_2`（schema 导出在 `app/schemas/`）

## 已实现（第 2 阶段 · 进行中）

- 夜醒记录（`NIGHT_WAKE`）与睡眠状态衔接：睡眠中「Night wake」结束本次睡眠并开始夜醒计时，夜醒中「Back to sleep」结束夜醒并开始新的睡眠
- 今日概览只统计睡眠（不含夜醒时长）；记录卡片显示类型标签（Nap / Night sleep / Night wake）
- 睡眠日历：记录页月历标记有记录的日期，点选某天筛选记录列表，可切月、可回全部
- 编辑记录不再改写其睡眠类型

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
└── ui/              # Compose 界面、ViewModel、主题与配色、格式化工具、错误文案映射
app/src/test/        # JVM 单元测试（校验、格式化、睡眠类型）
app/src/androidTest/ # 仪器测试（Room 迁移回归）
app/schemas/         # Room schema JSON（2.json 由 Room 导出；1.json 依据 v1 实体手工补录，勿删，迁移测试依赖）
```

## 后续（未开始）

- 睡眠核心补全：前后台切换与计时通知（前台服务/持久通知）、更多跨夜与时区边界测试
- 预测与趋势：月龄唤醒窗口规则引擎、今日时间表、7 天 / 30 天趋势
- 账号与数据：Google 登录、云同步、埋点（install / register / active）
- 订阅与上架：Play Billing、隐私政策、Data Safety、本地化
