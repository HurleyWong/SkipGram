# SkipGram

一款用于 Android 8.0 及以上系统的本地广告跳过工具。通过无障碍服务识别开屏和弹窗中的跳过按钮，支持自定义规则、GKD 格式订阅、跳过历史和折叠屏双栏界面。

[下载最新 APK](https://github.com/HurleyWong/SkipGram/releases/latest) · [反馈问题](https://github.com/HurleyWong/SkipGram/issues) · [MIT 许可](LICENSE)

<p>
  <img src="docs/home.png" alt="手机端服务状态与统计" height="350">
  <img src="docs/night.png" alt="夜间主题" height="350">
  <img src="docs/rules.png" alt="宽屏规则详情" height="350">
</p>

## 首次使用

1. 从 Releases 安装 APK，打开 SkipGram，点击首页服务卡片内的「去开启」。
2. 阅读权限说明，进入系统无障碍设置，在已下载的应用中选择 SkipGram 并启用。服务可读取活动窗口的节点属性并模拟点击。请只对可信安装包授权，随时可回到系统设置关闭服务。
3. 在首页可以暂停或恢复服务，切换近 7 天和 30 天的统计。点击柱形图可查看当天次数，点击上方数字可打开跳过记录。若要查看常驻通知，在设置中打开通知开关并允许系统通知。
4. 遇到误触，请进入「记录」，选择具体记录后关闭对应规则，或将整个应用加入白名单。记录支持按应用过滤、应用名和规则名搜索。设置中可清空历史。
5. 在 ColorOS 等系统中如遇后台服务频繁中断，可按「设置 → 后台运行指南」检查自启动管理和电池优化。系统可能限制侧载应用的无障碍授权、后台运行或通知展示。

## 规则

**[跳过规则开发指南](docs/rules.md)** · [可导入的 JSON5 示例](docs/example.json5) · [本地 XML 检查工具](tools/inspect_rule.py)

v1.3.0 的[内置文件](app/src/main/assets/default_rules.json)共 25 条规则，含 1 条通用规则与 17 个应用的 24 条专用规则。应用涵盖豆瓣、知乎、网易云音乐、QQ音乐、淘宝、京东、拼多多、闲鱼、携程旅行、飞猪旅行、美团、小红书、高德地图、百度地图、微信、哔哩哔哩和微博。

打开「规则 → 内置跳过规则」，按名称或包名查找并展开应用。开屏与部分首页促销弹窗分别控制。除微信外，上述应用已从内置通用组排除，避免专用规则拒绝匹配后再次触发。其他订阅仍独立生效。需要完全禁用某应用时，使用「应用白名单」。

详见[v1.2.1 内置规则验证报告](docs/verification.md)。专用条件有模拟节点回归测试，尚未逐一验证商业应用的当前版本。纯图片、视频、画布及未暴露可访问节点的广告可能无法定位。升级后请确认首页服务状态。

打开「规则 → 新建规则」。可按包名、Activity、文字、控件 ID 或内容描述配置。优先限定包名和具体页面，避免仅用“关闭”等宽泛文字。复杂规则可切换到 JSON5。以下示例仅匹配演示包中的启动页面。

~~~json5
{
  // 演示用包名、页面和控件 ID，按实际节点修改
  name: '示例应用 · 开屏广告',
  appId: 'org.demo.fixture',
  activityIds: '.Splash',
  matchTime: 10000,
  actionMaximum: 1,
  matches: '[vid="skip"][clickable=true][text~="跳过(广告| [0-9]{1,2}[sS])"]',
  excludeMatches: '[text="绑定手机号" || text="确认订单"]',
  action: 'clickNode',
}
~~~

保存前可展开「单节点试匹配」检查草稿，测试不会发出点击。点击底部导航中央的加号，选择「导入规则文件」，可导入 JSON 或 JSON5，核对内容后保存。点开来源可编辑本地文件、导出原文或移除来源。大文件分段编辑，文件读取上限为 4 MiB。规则组可以开关，展开后可单独控制每条规则。

### 订阅社区规则

1. 在「规则」中选「添加订阅」，粘贴以 HTTPS 开头的 JSON5 文件直链。订阅可以决定点击目标，请检查内容、维护状态和发布者。
2. 可在界面填入 [AIsouler 示例](https://github.com/AIsouler/GKD_subscription)。该示例的 v406 已标注停止维护，默认不会自动添加。

~~~text
https://raw.githubusercontent.com/AIsouler/GKD_subscription/main/dist/AIsouler_gkd.json5
~~~

3. 选择「添加」后查看可识别与已忽略的条数。点击来源可搜索应用、包名和规则组。来源、应用、组和单条规则有独立开关。全局白名单优先于所有来源。
4. 详情页可手动刷新。只有打开「自动更新订阅」且存在已启用的远程订阅时，才会通过 Android JobScheduler 注册联网刷新任务。周期约 24 小时，具体时机由系统调度。下载或解析失败会保留原文件。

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

v1.1 的卡片层级、描边与间距参考 [OpenUI](https://github.com/thesysdev/openui) 的设计，保留 Telegram 风格的蓝色强调色、分组列表与弹簧开关。图标、服务状态插画和交互图表都用 Jetpack Compose 在本机绘制，无需引入 OpenUI 运行库。首页右上角可切换日间和夜间，在「设置 → 外观」中可以选择跟随系统。

窄于 600dp 时使用手机单栏，达到 600dp 时默认左侧占 38%，右侧显示统计、规则详情、日志或设置。WindowInfoTracker 提供折叠特征时优先让开铰链，横向折叠时优先使用面积较大的一侧。浮窗在可用面板内居中。

Activity 处理屏幕大小、布局、密度和方向变化。ViewModel 保存选中项、编辑草稿和当前下载。折叠和展开可继续操作，进程被终止后未保存内容可能丢失。服务会在配置变化时使旧扫描失效，清理临时节点。手势仅使用点击前重新读取的屏幕坐标。

## 体积与性能

- 通用 APK 保留各 CPU 架构。使用 R8 和资源裁剪，压缩原生库，只打包中英文翻译资源。APK 的下载大小与系统安装后的存储占用有所区别。
- 对同一份规则复用相同的选择器。当前应用、规则来源或开关发生变化时重新筛选规则，缓存中不存放无障碍节点或点击坐标。规则已耗尽时提前停止处理，只有关键词匹配时跳过构建节点树。
- 统计日期通过系统事件更新。趋势图、通知计数按需查询，订阅和历史搜索会合并连续输入，减少后台查询和重复解析。

## 豆瓣本机识图（可选）

Android 14 及以上可在「设置 → 豆瓣开屏诊断 → 豆瓣本机识图」打开。默认关闭。仅在已启用的豆瓣开屏规则找不到目标、且识别出开屏页和广告容器时，才请求系统截取该豆瓣窗口。程序在内存中查找右上区域的白色“跳过”字样，点击识别框中心。不写入图片文件，不上传，不开放给订阅规则调用。关闭后仍使用常规节点规则。

若升级后系统停用了无障碍服务，请重新开启。未识别时查看同一设置页的诊断结果。不同字体、背景、Activity 或广告 SDK 都可能导致漏跳，误触时请关闭该选项。[测试与限制](docs/rules.md#豆瓣本机识图)

## 隐私与权限

- 无障碍事件限于窗口状态和内容变更。合并高频事件，单次遍历默认最多 220 个节点，豆瓣和哔哩哔哩上限 300，京东、淘宝和百度地图上限 540，均保留 380 毫秒时间限制，匹配在本机完成。服务会避开常见系统设置、权限、安装和支付界面，并检查密码框及易误触文字。这些保护无法涵盖所有应用。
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

[发布工作流](.github/workflows/release.yml) 在推送版本标签时运行单元测试、构建并签名 APK，创建 GitHub Release。仅当没有配置密钥时生成临时签名。要用 CI 签署可覆盖安装的后续版本，维护者应在仓库 Settings → Secrets and variables → Actions 中配置以下 Secrets。

| Secret | 内容 |
| --- | --- |
| SKIPGRAM_KEYSTORE_BASE64 | 固定密钥库文件的 Base64 编码 |
| SKIPGRAM_STORE_PASSWORD | 密钥库密码 |
| SKIPGRAM_KEY_ALIAS | 签名别名 |
| SKIPGRAM_KEY_PASSWORD | 私钥密码 |

~~~sh
git tag v1.2.1
git push origin v1.2.1
~~~

CI 以标签生成应用版本号，保留同一标签已发布的 APK。手动构建其他版本时使用 `./gradlew assembleRelease -PreleaseVersion=1.2.1`。临时签名无法覆盖安装首发版，请勿用其分发常规更新。

SkipGram 是独立开源项目，与 Telegram、GKD 或其社区订阅作者无隶属关系。
