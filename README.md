# doraemon-android

「叮当百宝箱」的 Android 客户端（个人及少量亲友使用）。原生 Kotlin + Jetpack Compose，
当前已实现注册 / 登录 / 首页 / 我的，以及「WIO Tracker（回办公室统计）」和「日记（零知识加密）」两个工具。

后端在兄弟目录 `../doraemon-be`，接口为客户端无关的手机号 + 密码：

- `POST /api/auth/register`（邀请码 + 手机号 + 密码）
- `POST /api/auth/password-login`
- `GET /api/users/me`（Bearer JWT）
- `GET /api/attendance/{month}`、`PUT|DELETE /api/attendance/{date}`（出勤日历，Bearer JWT）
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
  data/diary/                      加密本地存储、Keystore/指纹、同步与迁移
  data/model/                      与服务端对应的 DTO
  ui/auth/                         登录、注册、表单校验
  ui/attendance/                   月历、每日状态选择、比例统计
  ui/diary/                        锁定/建钥、列表、编辑、设置与迁移
  ui/home/                         首页 + 工具入口（WIO Tracker、日记已可用）
  ui/profile/                      我的、修改昵称、刷新资料、复制账号 ID、退出
  ui/navigation/                   会话状态与 NavHost
  ui/theme/                        小程序同款配色
app/src/test/                      ApiExecutor / 表单校验 / AuthViewModel / 出勤缓存 / 日记加解密与同步测试
```

## 注意

- 本 App 只做侧载分发，不上架应用商店，因此不涉及软著和 App 备案。
- App Service Free (F1) 冷启动可能 10–60 秒；网络层已把读超时设为 30 秒。
- 「WIO Tracker」和「日记」已可用；其余工具卡片仍是「开发中」占位，点击只会弹提示。
- 日记依赖设备已设置指纹或锁屏密码；密钥、旧版明文备份 JSON 都不要发给他人。
- 不要提交 `build/`、`local.properties`、`.secrets/`、`keystore.properties` 或任何 APK。