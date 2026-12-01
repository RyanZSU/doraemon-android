# doraemon-android

「叮当百宝箱」的 Android 客户端（个人及少量亲友使用）。原生 Kotlin + Jetpack Compose，
当前已实现注册 / 登录 / 首页 / 我的，以及「WIO Tracker（回办公室统计）」「日记（零知识加密）」
「每日打卡（儿童任务与积分换游戏时间）」「番茄钟（专注计时）」四个工具。

后端在兄弟目录 `../doraemon-be`，接口为客户端无关的手机号 + 密码：

- `POST /api/auth/register`（邀请码 + 手机号 + 密码）
- `POST /api/auth/password-login`
- `GET /api/users/me`（Bearer JWT）
- `GET /api/attendance/{month}`、`PUT|DELETE /api/attendance/{date}`（出勤日历，Bearer JWT）
- `GET|PUT /api/checkin`（每日打卡的云端快照备份，Bearer JWT）
- `GET|PUT /api/pomodoro`（番茄钟设置与专注记录的云端备份，Bearer JWT）
- `GET /api/diary`、`PUT /api/diary/vault`、`PUT /api/diary/entries[/{clientId}]`、`DELETE /api/diary/entries/{clientId}`（加密日记，Bearer JWT）

## WIO Tracker（Work In Office Tracker）

首页「WIO Tracker」进入月历，点击任意日期选择当天状态，选择后立即保存到服务器（切换月份时先显示本地缓存，再在后台刷新）：

- 绿色 `office`：办公室（整天）
- 蓝色 `home`：居家办公（整天）；工作日默认值，未被改动的日子按蓝色计算
- 灰色 `holiday`：周末 / 节假日；周末默认值，也可手动把工作日标为假期、把周末标为调休上班
- 灰色 `leave_full`：请假全天
- 黄色 `leave_half_*`：请假半天；需要再选择另半天在办公室（`leave_half_office`）还是居家（`leave_half_home`）

统计卡显示「WIO比例」与「WIO X / 工作日 Y 天」。日历中的状态文字：`司` = 办公室，`家` = 居家，
`休` = 周末/节假日，`假` = 请假全天；黄色格里的 `司` / `家` 表示请假半天，且另半天在办公室 / 居家。

统计按**整个自然月**计算：工作日 = 办公室整天 + 居家整天 + 0.5 × 请假半天；
**WIO**（即办公室等效天数）= 办公室整天 + 0.5 ×（半天请假且另半天在办公室）；
WIO 比例 = WIO / 工作日。后端返回整月每一天的有效状态与统计结果，客户端只负责展示和提交修改。

每月数据会缓存在 App 私有目录的 `attendance-cache.json`（按用户 + 月份隔离，最多保留 24 个月）：
打开页面先显示缓存，再请求后端刷新；后端变慢或暂时不可用时也能先看到数据，并提示当前为本地缓存。

## 每日打卡（儿童任务 + 积分换游戏时间）

首页「每日打卡」进入，底部四个标签：**今日打卡 / 换游戏 / 记录 / 管理**。

- 小朋友档案、任务、每日打卡、积分流水和兑换记录都保存在 App 私有目录的
  `checkin-data.json`（按登录用户隔离）。每个小朋友的任务和积分互相独立；
  兑换规则默认每 10 积分 = 15 分钟游戏时间，可在「管理」中修改。
- **本地优先**：每次打卡、撤销、兑换或修改都先写本机，再自动把整份账号快照上传到
  `PUT /api/checkin`。换机或重装且本机没有数据时，登录后自动从 `GET /api/checkin`
  恢复；本机已有数据时以本机为准，不会用云端旧数据覆盖。
- 首次启动如果离线，会先建立本地默认档案并标记“待对账”，确认云端状态前不会上传，
  避免覆盖已有的真实备份。
- 「管理 → 数据备份」显示云端备份状态，可手动「立即备份」；也支持复制备份到剪贴板 /
  从剪贴板恢复。备份 JSON 与旧微信小程序「小谭打卡」的 `kid-checkin` 导出格式兼容。
- 在「今日打卡」的「宝贝的今天」卡片里，点日期可打开日历选择过去某一天；左右滑动卡片可前后切换日期。
  回到过去可以给忘记打卡的任务「补打卡」，也可以撤销那一天的打卡记录；补录的记录显示为「补录」；
  非今天时卡片里会出现「回到今天」。
- 今日的兑换仍只能撤销当天的记录（对应积分退回）。

## 番茄钟（专注计时）

首页「番茄钟」进入，单页界面：圆形倒计时、开始/暂停/重置、可选专注目标、设置、今日统计和最近记录。

- 默认 25 分钟专注 / 5 分钟短休息 / 15 分钟长休息，每 4 个专注后长休息；时长和间隔可在设置中修改。
- 支持自动开始休息（默认开）、自动开始下一个专注（默认关），以及声音/振动提醒开关。
- **后台继续**：计时以系统精确闹钟为准，退后台/锁屏后仍会在结束时提醒；通知栏用系统 chronometer 显示实时倒计时，不需要一直保持前台服务。
- 结束时发高优先级通知，并按设置播放声音/振动；如果通知权限被拒，接收器会直接振动/播放提示音兜底。
- 本轮专注完成后可填写目标（最多 40 字），会写入专注记录并显示在最近记录中。
- **本地优先**：设置、专注记录和进行中的计时状态保存在 `pomodoro-data.json`（按用户隔离）；
  设置与已完成的专注记录通过 `GET|PUT /api/pomodoro` 云端备份，进行中的倒计时只保存在本机。
- 换机/重装且本机无数据时自动恢复设置和历史；离线期间新增的记录会在恢复云端时按 id 合并，不会被旧备份覆盖。
- 阶段完成提醒依赖「通知」与「精确闹钟」权限；国产 ROM 可能延迟后台闹钟，界面会提示用户检查系统设置。设备重启后闹钟会被系统清除，下次打开 App 时会补处理或重新安排。

## 日记（零知识加密）

- 首次进入会生成随机 **256-bit** 加密密钥，并用“需指纹/锁屏密码认证”的 Android Keystore 密钥包裹。必须先备份密钥；密钥丢失后，服务器上的密文无法恢复。
- 本机日记与草稿分别写入 AES-GCM 加密的 JSON 文件；编辑时 600ms 防抖落盘，退后台或离开编辑页会立即保存草稿。退后台、离开日记页会自动锁定，需要重新验证指纹。
- 保存先写本地，再增量上传。服务器只保存 Base64 `iv` / `payload`，无法解密；解锁后对账：本机为空则从服务器恢复，否则推送本机数据并删除服务器上多出的条目。
- 「设置与密钥」可查看/复制密钥、导入其他密钥、立即同步；锁定页也提供“导入备份密钥”入口。
- **迁移旧日记**：旧 App 右上角菜单「导出备份」→ 新 App「日记 → 设置与密钥 → 迁移旧日记」选择该 JSON。旧库是 SQLCipher + Keystore 的应用私有数据，无法直接读取；旧备份是明文，导入后请立即删除。
- 列表支持搜索、删除；**长按一篇日记进入多选模式**，可勾选多篇后批量删除。编辑支持日期选择、正文和自动保存草稿。
- 标签数据结构保留：旧 App 导入的标签仍会写入本地加密文件和云端密文，但界面不再展示或编辑标签。

小程序短期不发布，因此本 App 不使用微信登录，也没有短信验证码。

## 环境要求

- **JDK 21**：Gradle 8.13 / AGP 8.9 不能运行在系统默认的 JDK 25 上。
  `gradle.properties` 里的 `org.gradle.java.home` 已指向
  `D:/Program Files/Java/jdk-21`，换机器时要改。
- Android SDK：platform `android-35`、build-tools `35.0.0`。
  `local.properties` 中的 `sdk.dir` 是本机路径，已被 gitignore。
- Android Studio 2026.2 可直接打开本工程；若 IDE 提示升级 AGP，忽略即可。

## 构建与测试

```powershell
$env:JAVA_HOME = "D:\Program Files\Java\jdk-21"

.\gradlew.bat :app:testDebugUnitTest   # JVM 单元测试
.\gradlew.bat :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

安装到手机（USB 调试）：

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
```

也可以直接把 release APK 通过微信/文件发给亲友安装（需要允许「安装未知来源应用」）。

## 后端地址

默认是开发环境的 App Service：

`https://doraemon-be-dev-kuu6ymrsvn54c.azurewebsites.net/api`

要改地址时，在 `local.properties` 增加一行（注意必须以 `/api` 结尾且使用 HTTPS）：

```properties
apiBaseUrl=https://your-service.azurewebsites.net/api
```

构建脚本会拒绝非 HTTPS 地址（`AndroidManifest` 也关闭了明文流量）。

## 账号与会话

- 注册用一次性邀请码；邀请码由后端本机脚本生成，不暴露成 HTTP 接口。
- 密码登录失败按手机号和 IP 限流，前端原样展示后端错误文案。
- JWT 和最近一次用户资料存在 app 私有 DataStore。
- 启动时若有 token，会调用 `GET /api/users/me` 重新校验：
  - 401 / 403 / 404 或 `status != active`：清空会话，回登录页；
  - 网络错误 / 5xx：保留 token，显示「重试」页，避免离线时被强制登出。
- 退出登录只清本地会话（后端 JWT 无状态，7 天后自然过期）。

## 签名与分发

Release APK 使用本地 keystore：

- `.secrets/doraemon-release.jks`
- `.secrets/keystore-password.txt`
- `keystore.properties`（工程根目录，已被 gitignore）

**务必备份 `.secrets/` 和 `keystore.properties`。** 丢失签名密钥后无法覆盖升级，只能卸载
重装（会丢本地数据）。每次给亲友发新版本前，把 `app/build.gradle.kts` 里的 `versionCode` 加 1。

没有 `keystore.properties` 时 release 构建会产出未签名 APK；日常调试用 debug APK 即可。

## 目录结构

```
app/src/main/java/com/doraemon/toolbox/
  DoraemonApplication.kt / MainActivity.kt
  di/AppContainer.kt               手动依赖容器
  data/api/                        Retrofit、信封解包、错误映射
  data/auth/                       AuthRepository、SessionStore（DataStore）
  data/attendance/                 出勤月历仓库
  data/checkin/                    本地打卡文档、云端快照同步、仓库与模型
  data/pomodoro/                   番茄钟模型、计时状态机、本地存储与云端备份
  data/diary/                      加密本地存储、Keystore/指纹、同步与迁移
  data/model/                      与服务端对应的 DTO（打卡/番茄钟远程 DTO 在各自 data 目录）
  system/pomodoro/                 AlarmManager 调度、通知、闹钟接收器
  ui/auth/                         登录、注册、表单校验
  ui/attendance/                   月历、每日状态选择、比例统计
  ui/checkin/                      今日打卡、换游戏、记录、管理
  ui/pomodoro/                     番茄钟计时、设置、今日统计与最近记录
  ui/diary/                        锁定/建钥、列表、编辑、设置与迁移
  ui/home/                         首页 + 工具入口（WIO Tracker、日记、每日打卡、番茄钟已可用）
  ui/profile/                      我的、修改昵称、刷新资料、复制账号 ID、退出
  ui/navigation/                   会话状态与 NavHost
  ui/theme/                        小程序同款配色
app/src/test/                      ApiExecutor / 表单校验 / AuthViewModel / 出勤缓存 / 打卡仓库与同步 / 番茄钟状态机与同步 / 日记加解密与同步测试
```

## 注意

- 本 App 只做侧载分发，不上架应用商店，因此不涉及软著和 App 备案。
- App Service Free (F1) 冷启动可能 10–60 秒；网络层已把读超时设为 30 秒。
- 「WIO Tracker」「日记」「每日打卡」「番茄钟」已可用；其余工具卡片仍是「开发中」占位，点击只会弹提示。
- 日记依赖设备已设置指纹或锁屏密码；密钥、旧版明文备份 JSON 都不要发给他人。
- 不要提交 `build/`、`local.properties`、`.secrets/`、`keystore.properties` 或任何 APK。