# SkipGram

一款用于 Android 8.0 及以上系统的本地广告跳过工具。通过无障碍服务识别开屏和弹窗中的跳过按钮，支持自定义规则、GKD 格式订阅、跳过历史和折叠屏双栏界面。

[下载最新 APK](https://github.com/HurleyWong/SkipGram/releases/latest) · [反馈问题](https://github.com/HurleyWong/SkipGram/issues) · [MIT 许可](LICENSE)

<p>
  <img src="docs/home.png" alt="手机端服务状态与统计" height="350">
  <img src="docs/rules.png" alt="宽屏规则详情" height="350">
</p>

## 首次使用

1. 从 Releases 安装 APK，打开 SkipGram，点击首页的「开启自动跳过」。
2. 阅读权限说明，进入系统无障碍设置，在已下载的应用中选择 SkipGram 并启用。服务可读取活动窗口的节点属性并模拟点击。请只对可信安装包授权，随时可回到系统设置关闭服务。
3. 首页会显示服务状态、今日和累计次数。首页开关可暂停匹配。若要查看常驻通知，在设置中打开通知开关并允许系统通知。
4. 遇到误触，请进入「记录」，选择具体记录后关闭对应规则，或将整个应用加入白名单。记录支持按应用过滤、应用名和规则名搜索。设置中可清空历史。
5. 在 ColorOS 等系统中如遇后台服务频繁中断，可按「设置 → 后台运行指南」检查自启动管理和电池优化。系统可能限制侧载应用的无障碍授权、后台运行或通知展示。

## 规则

[内置文件](app/src/main/assets/default_rules.json) 包含中英文跳过关键词、倒计时变体，以及微信、哔哩哔哩、微博和网易云音乐的基础选择器。应用版本、广告 SDK 或无障碍节点变化可能导致规则失效。不会识别没有可访问节点的纯图片、视频或画布广告。

打开「规则 → 新建自定义规则」。可按包名、Activity、文字、控件 ID 或内容描述配置。优先限定包名和具体页面，避免仅用“关闭”等宽泛文字。复杂规则可切换到 JSON5。以下示例仅匹配演示包中的启动页面。

~~~json5
{
  name: '启动广告',
  appId: 'org.example.reader',
  activityIds: '.SplashActivity',
  matches: '[vid="skip"][text^="跳过"]',
  excludeMatches: '[text="跳过此步"]',
  matchTime: 10000,
  action: 'click',
}
~~~

从右下角加号导入 JSON 或 JSON5，核对内容后保存。点开来源可编辑本地文件、导出原文或移除来源。大文件分段编辑，文件读取上限为 4 MiB。规则组可以开关，展开后可单独控制每条规则。

### 订阅社区规则

1. 在「规则」中选「添加订阅链接」，粘贴以 HTTPS 开头的 JSON5 文件直链。订阅可以决定点击目标，请检查内容、维护状态和发布者。
2. 可在界面填入 [AIsouler 示例](https://github.com/AIsouler/GKD_subscription)。该示例的 v406 已标注停止维护，默认不会自动添加。

~~~text
https://raw.githubusercontent.com/AIsouler/GKD_subscription/main/dist/AIsouler_gkd.json5
~~~

3. 选择「添加」后查看可识别与已忽略的条数。点击来源可搜索应用、包名和规则组。来源、应用、组和单条规则有独立开关。全局白名单优先于所有来源。
4. 详情页可手动刷新。开启自动更新后，WorkManager 在联网时按约 24 小时周期刷新启用的订阅，具体时机由系统调度。下载或解析失败会保留原文件。

### GKD 支持范围

实现了 [GKD 选择器](https://gkd.li/guide/selector) 的常用子集。没有内置第三方订阅内容。可以使用 apps[].id、groups、globalGroups、rules 以及单条 appId 规则。支持 activityIds 和 excludeActivityIds、matches、anyMatches、excludeMatches、部分时间和次数约束。

| 功能 | 示例 |
| --- | --- |
| 节点属性 | `[vid="skip"]`、`[id="org.example:id/skip"]`、`[desc="关闭广告"]` |
| 字符串与逻辑 | `[text^="跳过" && text.length<10]`、`[text~="(?i)skip.*"]` |
| 层级与目标 | `@FrameLayout[clickable=true] > TextView[text="跳过"]`、`[vid="close"] < FrameLayout` |
| 点击 | `click` 优先节点点击并可回退手势，`clickNode` 仅点击节点，`clickCenter` 点击节点中心 |
| 关键词 | `keywordRegex` 使用 RE2/J 全文正则，`maxLength` 限制文本长度 |

不支持完整 GKD 运行时。依赖前置规则、复杂位置表达式、任意函数、部分版本约束、返回或长按动作的规则可能被忽略。未识别的选择器表达式会使整条规则失效。计时、动作次数、优先级等细节与原客户端有差异。默认每条规则在同一次进入应用后仅执行一次。匹配或手势成功表示系统接收了操作，广告实际消失与否以屏幕为准。

## 界面与折叠屏

日间蓝色 ActionBar、夜间蓝主题、通栏分组、弹簧开关和圆角面板由 Jetpack Compose 实现。窄于 600dp 时使用手机单栏，达到 600dp 时默认左侧占 38%，右侧显示统计、规则详情、日志或设置。WindowInfoTracker 提供折叠特征时优先让开铰链，横向折叠时优先使用面积较大的一侧。浮窗在可用面板内居中。

Activity 处理屏幕大小、布局、密度和方向变化。ViewModel 保存选中项、编辑草稿和当前下载。折叠和展开可继续操作，进程被终止后未保存内容可能丢失。服务会在配置变化时使旧扫描失效，清理临时节点。手势仅使用点击前重新读取的屏幕坐标。

<img src="docs/night.png" alt="夜间蓝主题与后台运行指南" width="690">

## 隐私与权限

- 无障碍事件限于窗口状态和内容变更。合并高频事件，单次遍历最多 220 个节点，匹配在本机完成。服务会避开常见系统设置、权限、安装和支付界面，并检查密码框及易误触文字。这些保护无法涵盖所有应用。
- Room 仅记录触发的应用名、包名、时间、规则标识、规则名和点击方式。配置保存在 DataStore，规则和订阅地址存于应用私有目录。无需授予全盘文件读写权限。
- 网络用于用户添加的订阅及其更新、检查 GitHub Releases 和下载 APK。不会把窗口文本、截图或日志交给订阅源。软件不含广告或分析 SDK。
- 首次应用内安装需要用户在系统设置中授权安装来源，最后由系统安装器确认。无障碍服务不参与授权与安装确认。

## 更新

从「设置 → 检查更新」查询 [最新正式版](https://api.github.com/repos/HurleyWong/SkipGram/releases/latest)。使用 `v主版本.次版本.修订号`，按整数比较版本，versionCode 为 `major × 1000000 + minor × 1000 + patch`。对话框展示 Release 说明与文件大小。下载完成后验证声明长度、GitHub 提供的 SHA-256、包名、版本和签名，再通过 FileProvider 启动安装器。缺少摘要或签名不一致时停止安装。

## 构建与测试

需要 JDK 17、Android SDK 平台 37.0 和 Build Tools 36.0.0。minSdk 26，targetSdk 35。项目使用 Gradle Wrapper、AGP 内置 Kotlin、KSP、Compose、Room、DataStore、Retrofit 和 OkHttp。

~~~sh
export ANDROID_HOME=/path/to/Android/sdk
sdkmanager "platforms;android-37.0" "build-tools;36.0.0"
./gradlew testDebugUnitTest lintDebug assembleRelease
~~~

产物位于 `app/build/outputs/apk/release/app-release.apk`。可在运行测试前设置 `SKIPGRAM_FIXTURE` 为外部 JSON5 文件的绝对路径，并加 `--rerun-tasks` 验证解析。Android 15 模拟器上测试了单栏、双栏、草稿保持、节点点击、中心点手势、误触过滤与日志。OPPO Find N5 的物理折痕和 ColorOS 后台行为仍需真机验证。

### 签名与自动发布

请安全备份首发密钥。固定签名是持续覆盖更新的必要条件。Gradle 优先读取环境变量 `SKIPGRAM_STORE_FILE`、`SKIPGRAM_STORE_PASSWORD`、`SKIPGRAM_KEY_ALIAS`、`SKIPGRAM_KEY_PASSWORD`。本地也可使用忽略目录 `.local-signing/` 下的 `skipgram.p12` 和 `password`，别名为 `skipgram`。均未配置时，本地构建使用开发签名。请勿提交签名材料或分享包含该目录的项目压缩包。

[发布工作流](.github/workflows/release.yml) 在推送版本标签时运行单元测试、构建并签名 APK，创建 GitHub Release。仅当没有配置密钥时生成临时签名。初次正式发布前，维护者应在仓库 Settings → Secrets and variables → Actions 中配置以下 Secrets。

| Secret | 内容 |
| --- | --- |
| SKIPGRAM_KEYSTORE_BASE64 | 固定密钥库文件的 Base64 编码 |
| SKIPGRAM_STORE_PASSWORD | 密钥库密码 |
| SKIPGRAM_KEY_ALIAS | 签名别名 |
| SKIPGRAM_KEY_PASSWORD | 私钥密码 |

~~~sh
git tag v1.0.1
git push origin v1.0.1
~~~

CI 以标签生成应用版本号，保留同一标签已发布的 APK。手动构建其他版本时使用 `./gradlew assembleRelease -PreleaseVersion=1.0.1`。临时签名无法覆盖安装首发版，请勿用其分发常规更新。

SkipGram 是独立开源项目，与 Telegram、GKD 或其社区订阅作者无隶属关系。
