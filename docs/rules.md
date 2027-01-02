# SkipGram 跳过规则开发指南

先用本地规则验证一个真实按钮，再考虑把它加入内置文件。一般只需在手机上编辑和保存，无需重新打包 APK。下面用一个专门的演示页面说明，包名、页面和控件 ID 都要换成你设备上看到的值。

## 1. 在手机上做第一次试匹配

1. 打开「规则 → 新建规则」，或点底栏中央的加号，选择「新建自定义规则」。
2. 在「可视化表单」中填写名称，例如「示例应用 · 开屏广告」。包名填 `org.demo.fixture`，Activity 填 `.Splash`。包名留空会匹配全部应用，正式使用时务必限定范围。
3. 横向滑动选择器类型，选「选择器」，把输入框内容完整替换成 `[vid="skip"][text="跳过广告"][clickable=true]`。如果只选择「完整文字」，输入框内只填「跳过广告」，无需括号或引号。
4. 打开下方「单节点试匹配」，模拟包名、Activity 与上面保持一致，文字填「跳过广告」，控件 ID 填 `skip`，开启「节点可点击」，点「开始试匹配」。应该显示「命中」。把文字改成「跳过此步」，再试应显示「未命中」。
5. 演示完成后可以直接取消。如果是给自己的应用写规则，下一步先取得真实节点。模拟字段不会改变草稿里的目标包名。

试匹配只把草稿交给本地解析器，不保存、不读取其他应用窗口、不发出点击。它模拟进入应用后 1 秒时的单个可见 TextView，不考虑真实设备的白名单、遮挡、同屏其他节点、历史点击次数或手势结果。父子关系、兄弟关系和多节点广告需要单元测试或真实页面验证。

## 2. 找到包名和按钮属性

### 已有节点信息

在本机的界面检查工具中选中目标按钮，记录 package、Activity、resource-id、text、content-desc、clickable。也可以用 [GKD 快照审查文档](https://gkd.li/guide/snapshot) 了解节点结构。不要把带有聊天、手机号、行程或订单的快照传给第三方。

### 用电脑读取自己的 Android 设备

安装 [Android SDK Platform Tools](https://developer.android.com/tools/adb)，在自己的测试设备上开启 USB 调试，连接电脑并确认授权。先在 SkipGram 暂停服务，避免按钮被提前点掉。下面的命令从项目根目录运行，适合 macOS、Linux 和 Git Bash。仅在无敏感信息的测试页面操作。

~~~sh
adb devices
adb shell dumpsys window | grep -m 1 mCurrentFocus
adb shell uiautomator dump /data/local/tmp/sg-window.xml
adb pull /data/local/tmp/sg-window.xml ./sg-window.xml
adb shell rm /data/local/tmp/sg-window.xml
python3 tools/inspect_rule.py sg-window.xml
~~~

提前准备好命令，打开目标应用后立刻运行。广告持续时间短时，先单独取 XML，再次打开广告读取 Activity。部分 Android 版本无法在动画过程中导出稳定的节点树。可重试，遇到安全窗口、密码框或无可访问节点时请停止，不用固定屏幕坐标猜测按钮。使用后删除本机 XML 并按需关闭 USB 调试。

如果当前窗口显示 `org.demo.fixture/org.demo.fixture.Splash`，斜杠前是包名，后面是完整 Activity。Activity 与包名同前缀时可简写为 `.Splash`。不同前缀的 Activity 要填完整类名。

| 导出信息 | 规则中怎么用 |
| --- | --- |
| package | `appId`，限定应用 |
| resource-id 为 org.demo.fixture:id/skip | `[vid="skip"]` 或 `[id="org.demo.fixture:id/skip"]` |
| text 为跳过广告 | `[text="跳过广告"]` |
| content-desc 为关闭广告 | `[desc="关闭广告"]` |
| clickable 为 true | `[clickable=true]`，可尝试节点点击 |
| class 为 android.widget.TextView | `TextView[text="跳过广告"]` |

控件 ID 可能为空或随版本变化。脚本只显示符合广告文字或倒计时的候选项，不会打开网络或操作手机。输出为空时，可在本地查看 XML，检查文字是否在父节点或内容描述里。

只有一个明确、可点击的候选按钮时，可用完整包名和 Activity 生成草稿。命令里的两个名字都要替换。请在空目录或使用新文件名保存输出，避免覆盖已有文件。

~~~sh
python3 tools/inspect_rule.py sg-window.xml --package org.demo.fixture --activity org.demo.fixture.Splash > candidate.json
~~~

脚本会把倒计时数字改成可变化的匹配条件。多个候选、不可点击、仅写着「关闭」或「跳过」时不自动生成。用文本编辑器核对文件，再复制到手机，打开「规则 → 导入文件」预览和试匹配。

本次在 Android 15 演示页抓到的是「跳过 5S」，控件没有 ID。工具据此生成了限定包名、页面和倒计时的规则。导入后，记录显示由「自定义开屏广告」执行了节点点击。下一节另用一个带 ID 的示例展示如何进一步限制条件。

<p>
  <img src="import-rule.png" alt="预览脚本生成的规则" width="47%">
  <img src="match-log.png" alt="演示应用的点击记录" width="47%">
</p>

## 3. 直接用 JSON5 写规则

打开「新建规则 → JSON5」，替换全部代码。也可以导入 [example.json5](example.json5)。

~~~json5
{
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

这条规则匹配「跳过广告」「跳过 5s」和「跳过 12S」。文字中的空格也参与匹配。试匹配时指定模拟包名、页面和控件 ID。试一次错误的包名、错误的 ID 和「跳过此步」，三种都应失败。使用时间、排除条件或多条规则时保留 JSON5 模式，简单表单不能无损保存这些信息。

| 字段 | SkipGram 的行为 |
| --- | --- |
| activityIds / excludeActivityIds | 页面允许或排除列表，字符串或数组。活动名未知时有排除列表的规则会暂停匹配 |
| matchTime / matchDelay | 从进入该应用开始计算的毫秒数。默认没有结束时间，开屏建议设置 8,000 至 10,000。时间条件在收到窗口事件时判断 |
| actionMaximum / actionCd | 同一次进入应用后的最多点击次数和冷却毫秒数。开屏建议 1 次 |
| matches | 字符串或数组。数组的每个选择器都必须命中，取最后一个选择器的目标 |
| anyMatches | 按顺序尝试，取第一个命中目标。与 matches 同时使用时先检查 matches |
| excludeMatches | 任一条件命中就取消本条规则。窗口扫描不完整时也不触发带排除条件的规则 |
| clickNode | 只点击可点击节点，建议优先使用 |
| click | 优先节点点击，失败时可回退到目标中心点手势 |
| clickCenter | 重新读取当前节点边界，点击中心点。只在确认普通节点点击无效后使用 |

### 如何写选择器

- `[text^="跳过"]` 是前缀，范围比精确匹配广。不要单独拿它做全局规则。
- `[text="跳过广告" || desc="关闭广告"]` 表示文字或内容描述满足其一。多个方括号连写则要求同一节点同时满足。
- `[text~="跳过 [0-9]{1,2}[sS]"]` 使用 RE2/J 全文匹配。用字符类可以减少 JSON 和正则的多层转义。
- `@FrameLayout[clickable=true] > TextView[text="跳过广告"]` 查找文字所在的直接父容器，点击带 @ 的父容器。去掉 @ 时目标默认为最右侧节点。
- `[vid="splash"] >> [desc="关闭广告"]` 要求右侧按钮位于左侧容器内，中间允许隔多层。
- 只有已确认的广告标志和关闭控件同时存在才处理弹窗，例如 `matches: ['[text="旅行红包"]', '[desc="关闭广告"][clickable=true]']`。两个选择器可以匹配不同区域，优先再用共同容器约束目标。

语法参考 [GKD 选择器文档](https://gkd.li/guide/selector)。SkipGram 支持其中的常用子集。复杂方法、任意坐标、长按和返回动作不能直接照搬。检查保存后被忽略的条数，部分未知字段可能没有效果。

## 4. 安全验证与排错

1. 先在手机试匹配，通过后保存。只启用要测试的规则，临时停用可能命中同一广告的其他来源。检查「设置 → 应用白名单」。
2. 恢复服务，从桌面重新进入目标应用。对照「记录」里的应用、规则名、时间和点击方式，检查广告是否实际消失。系统接受点击不等于广告一定关闭。
3. 复测普通首页、搜索、设置和引导页。订单、支付、登录、授权页用模拟数据做反例，不在真实交易或敏感操作中测试。误触时立即在记录详情关闭规则，必要时把应用加入全局白名单。
4. 如果没有命中，依次核对包名、Activity、时间、节点 ID、大小写、空格和可点击父节点。没有无障碍节点的画布广告不支持。
5. 在折叠屏上分别测试外屏和内屏。布局可能改变，必要时为同一规则添加两个定位方式，避免保存绝对坐标。

## 5. 把规则提交到项目

- 修改 [default_rules.json](../app/src/main/assets/default_rules.json)。应用使用 `apps[].id` 和 `name`，每个应用内使用独立的 `groups[].key` 与 `rules[].key`。保留已发布的 key，避免旧用户的禁用设置失效。内置文件是严格 JSON，不可直接粘贴带注释的 JSON5。
- 需要专用规则完全接替通用匹配时，将包名加入通用组的 `excludeAppIds`。它是 SkipGram 支持的组级字段。关闭内置应用不会关闭其他来源，若需全部停用请使用白名单。
- 在 [BuiltinsTest.kt](../app/src/test/java/com/hurleywong/skipgram/BuiltinsTest.kt) 添加正例、误触反例和真实层级的最小匿名示例。增加规则时同步更新 EngineTest 中的数量断言，并检查内置解析跳过数为 0。
- 运行 `./gradlew testDebugUnitTest lintDebug assembleRelease`。测试通过后再在设备上核对应用版本、广告样式、两个屏幕状态与实际点击效果。不要把真实用户的 XML、截图或账号数据提交到仓库。

## 6. 本版适配范围

| 应用 | 专用条件或保护 |
| --- | --- |
| 豆瓣 | sdk_view 下的文字、视频按钮及特定层级的小方块。忽略整屏 skip，避开邮箱、密码设置 |
| 知乎 | btn_skip、广告视频页 tv_ad_close，排除搜索及评论 |
| 网易云音乐、QQ音乐 | 区分开屏与播放器。QQ音乐开屏采用实时中心点手势 |
| 淘宝、京东 | 识别可点击父容器及首页促销，排除交易和搜索等页面 |
| 拼多多、闲鱼 | 保护登录、提现及收货，促销按钮需额外页面线索 |
| 携程旅行、飞猪旅行 | 保护乘客、订单及预订。携程另有首页促销组 |
| 美团 | 保护通知和定位引导，区分首页促销 |
| 小红书、高德地图、百度地图 | 排除兴趣引导和部分导航场景 |
| 微信、哔哩哔哩、微博 | 保留原应用支持，收窄部分开屏条件 |

编写时参考了 [AIsouler v406](https://github.com/AIsouler/GKD_subscription)、[Lin-arm 公开规则](https://github.com/Lin-arm/GKD_subscription/tree/16f01ea93191fd0b21dfe68a4b7c422033038751) 中的包名、控件线索与排除场景，并通过[小米应用商店](https://app.mi.com/details?id=com.taobao.trip)核对飞猪包名。规则按本项目引擎重新编写，未内置整份第三方订阅。飞猪等缺乏稳定控件证据的场景采用保守的文字和层级条件。测试覆盖模拟节点及演示应用，尚未逐一验证这些商业应用的当前版本。

### 用豆瓣排查一次漏跳

1. 确认首页服务运行中，豆瓣和「豆瓣 · 开屏广告」开关均开启，应用没有加入白名单。暂时停用其他豆瓣规则，确保测试只观察一个来源。
2. 在广告仍可见时，用已授权的 ADB 运行下面的命令。若导出时广告已消失，可在应用启动前准备好命令，重新尝试。部分动态页面不允许导出或持续变化，可能拿不到有效的 XML。

   ```sh
   adb shell uiautomator dump /sdcard/skipgram-window.xml
   adb pull /sdcard/skipgram-window.xml ./douban-window.xml
   adb shell rm /sdcard/skipgram-window.xml
   ```

3. 在本机搜索 `sdk_view`、`jad_video_skip_btn`、`跳过`。核对目标及最近几层父节点的 class、resource-id、clickable、bounds。只保留必要的脱敏片段，删除账号、聊天、搜索、地址等信息，不公开上传整个文件。
4. [文字样本](https://i.gkd.li/i/17687115)中，倒计时和按钮分属不同节点。文字末尾带空格，可在广告容器内用 `[vid="sdk_view"] >> LinearLayout > TextView[text~="跳过[ ]*"]` 定位，实际规则还限制尺寸和可见性。[视频样本](https://i.gkd.li/i/26608409)应选择带倒计时的可点击父控件。若只看到等于全屏大小的 `skip`，不要直接点击它。
5. 在设备上分别检查冷启动、后台返回和内外屏切换。记录是否关闭、是否打开广告、对应规则名和点击方式。再试搜索页和升级弹窗，确认没有误触。单节点试匹配无法模拟父子关系。

本地快照回放可设置环境变量 `SKIPGRAM_REPLAY` 指向私有测试目录。将旧版内置文件放在 `old.json`，GKD 节点 JSON 放在 `nodes/<数字编号>.json`，`cases.json` 使用形如 `{"17687115":["com.douban.frodo","splash"]}` 的索引。运行 `./gradlew :app:testDebugUnitTest --rerun` 后查看目录内的 `report.tsv`。回放会按包名、页面、首秒时点、遍历数量上限和排除条件选择节点，无法复现 Binder 延迟、系统动画、节点刷新失败或实际点击效果。

### v1.2.2 豆瓣开屏诊断

先确认无障碍服务运行中。打开豆瓣，遇到广告后返回 SkipGram，在「设置 → 豆瓣开屏诊断」查看最近一次结果。状态只在服务进程内保留，不会保存屏幕、节点文字或账号信息。

|结果|下一步|
|---|---|
|尚未检测到开屏|核对系统无障碍服务和豆瓣版本，尝试从桌面冷启动。新版豆瓣可能换了页面类名。|
|内置规则未启用|检查服务总开关、应用白名单、内置规则和豆瓣组开关。|
|广告加载中或未检测到控件|广告可能延迟出现、在另一个窗口内，或未暴露可访问节点。记录版本和开屏样式。|
|窗口过大|单次扫描达到数量或时间限制。若同时启用了其他豆瓣规则，暂时关闭它们再测试。|
|已发现广告容器，未找到可安全点击的按钮|可能只有整屏图片或未知布局。请提供已脱敏的按钮附近节点片段，避免把全屏 skip 当作小按钮。|
|已发送点击或手势|系统接收了操作。若广告仍在，记录是哪种点击方式、开屏样式和屏幕形态。|

仅在识别到豆瓣启动页时额外安排 5 次检测，最后一次在启动约 3.7 秒后安排。窗口或页面切换会取消旧检测。只启用内置豆瓣规则时，若能唯一定位可见的 splash 容器，优先在该容器中查找，避免后台首页列表耗尽扫描预算。保留了全屏目标保护。

v1.2.2 验证记录：Android 15 隔离模拟器中，使用自建页面和真正的无障碍服务。含 390 条背景内容的广告层、独立小尺寸按钮和延迟 1.35 秒才出现的跳过描述，v1.2.1 均未触发，v1.2.2 均收到关闭回调。带尾空格文字、四子节点布局、视频按钮也收到回调。整屏 skip 和升级提示均未点击。公开快照回放仍为 7/21，4 份豆瓣反例未触发。以上未验证商业版豆瓣的实际广告。

### 豆瓣本机识图

v1.3.0 新增默认关闭的独立选项。在 Android 14 或以上进入「设置 → 豆瓣开屏诊断」打开「豆瓣本机识图」，关闭豆瓣后从桌面重新启动。若系统提示无障碍服务需要重新启用，请在系统设置确认。旧版 Android 仍可用常规节点规则。

仅限内置豆瓣规则。已知开屏 Activity 内必须同时存在可见的广告层和对应容器，完整扫描没有匹配到普通规则，且没有命中排除条件，才允许请求单窗口图像。使用 [takeScreenshotOfWindow](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshotOfWindow(int,java.util.concurrent.Executor,android.accessibilityservice.AccessibilityService.TakeScreenshotCallback))，不回退到整屏截取。每次开屏最多请求三次，识别区域为窗口右上方。对“跳”和“过”分别比对笔画，双字通过阈值后才点击本帧文字中心。切换窗口、配置变化、锁屏、超时或广告层消失均会中止。截图仅在内存中处理，不存储或上传。

**测试范围**

- 采用公开样本 [18423724](https://i.gkd.li/i/18423724) 的右上角文字校准笔画，图像未打包进应用。JVM 离线回放 13 张可解码的历史广告图，其中 12 张识别出候选文字，另有 3 张非目标图均未命中。样本含校准图，离线识别未包含实际页面和窗口检查，不能换算为广告关闭率。
- Android 15 自建模拟页面只绘制图片，未提供跳过文字节点。关闭选项时不点击。打开后同一张校准图在 1080×2400 与 2200×2300 两种分辨率均收到文字区域的点击及关闭回调。模拟的“跳过此步”“跳过登录”“跳过片头”“立即查看”均未收到点击。
- 尚未在 OPPO Find N5 和商业版豆瓣 7.140.0 上完成真机验证。深色文字、不同字形、非右上角按钮、未知广告层、系统禁止截图的窗口仍可能无法跳过。
- 开发时可将公开测试图片放在仓库外，以样本编号命名 PNG，设置 SKIPGRAM_PIXELS 为目录绝对路径，再执行 `./gradlew :app:testDebugUnitTest --rerun`。本地测试报告 results.txt 只输出样本名及识别框中心、字高和相似度。
