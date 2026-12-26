# Horizon

Horizon 是一款基于 GeckoView 157、Kotlin、Jetpack Compose 与 RevoUI 的 Android 浏览器。最低支持 Android 8.0。

![平板上的竖向标签侧栏与新标签页](docs/tablet-dark.png)

## 在平板上使用

Horizon 0.5.1 的布局参考了 [Zen Browser](https://zen-browser.app/)。窗口可用宽度达到 700 dp 时，导航、地址栏、常用网站和竖向标签集中在一条侧栏里。点侧栏顶部的折叠按钮可只保留图标。进入「设置 → 侧栏与标签页」可切换左右位置，展开宽度可调至 232–340 dp，最多占窗口宽度的 35%。

- 点空间名称可切换、新建、重命名和删除空间，也能把当前标签移动到另一个空间。删除空间时，选择目标空间接收原有标签。长按标签上下拖动排序，向右滑动可固定或取消固定，向左滑动可关闭。固定标签排在当前空间顶部。
- 在「设置 → 常用网站」添加当前网页、书签或预设站点。最多保留 8 个，所有空间共用，长按图标可拖动排序。
- 在同一空间打开两个网页，点侧栏顶部的分屏按钮，或选「浏览工具 → [并排浏览](docs/split.png)」。选择另一个标签后，拖动分隔条调整宽度，点任意一边让地址栏控制该页。点窗格右上角的展开按钮回到单页。普通标签与隐私标签分开配对，重启后不保留分屏布局。
- 点侧栏底部的专注模式按钮隐藏浏览器控件，点屏幕边缘的箭头恢复。外接键盘可用 `Ctrl+S` 切换专注模式，`Ctrl+L` 打开搜索，`Ctrl+T` 新建标签，`Ctrl+W` 关闭，`Ctrl+Shift+T` 恢复最近关闭的普通标签。
- 平板侧栏和手机底栏贴合屏幕边缘。壁纸和工具栏背景延伸到系统栏下方，按钮与输入框避开屏幕切口和键盘。打开面板时，遮罩覆盖整个窗口。「外观与首页」提供暮蓝、青松、晚霞三种场景，支持关闭壁纸、显示秒钟、切换 12/24 小时制和隐藏日期或快捷访问。
- 「色彩与动效」可以调整配色、对比度、圆角和动画速度，也可以让专注模式隐藏系统栏。窄屏地址栏可以移到底部。「侧栏与标签页」可以缩小行距，隐藏底部资料库入口。

<img src="docs/tablet-light.png" alt="平板浅色主题" width="49%"> <img src="docs/settings.png" alt="平板双栏设置" width="49%">

窗口窄于 700 dp 时，点底栏左侧的标签数量打开竖向标签抽屉。

<img src="docs/light.png" alt="手机浅色首页" width="31%"> <img src="docs/dark.png" alt="手机深色首页" width="31%"> <img src="docs/phone-sidebar.png" alt="手机标签抽屉" width="31%">

## 标签、网页与下载

- 点侧栏上的标签数量或打开「浏览工具 → 标签管理」可查看运行中和已休眠的网页，复制当前页、关闭其他标签或选择性恢复最近关闭的普通标签。关闭其他标签时，保留分屏伙伴、固定标签以及其他空间和其他隐私模式的标签。长按链接可在后台打开。
- 「设置 → 网页与性能」可请求设为系统默认浏览器，设置新建普通标签的桌面模式、网页字体、文字缩放、输入时自动放大与强制双指缩放。
- 自动休眠默认关闭，可选 15 分钟、30 分钟、1 小时或 2 小时。也可手动释放后台标签内存。休眠会跳过隐私、固定、分屏、阅读模式和正在加载的标签，检查媒体、录制、表单和可恢复的会话快照。恢复时使用内存里的 Gecko 会话快照，页面的临时脚本状态可能丢失。重启后只恢复已保存的普通标签网址。
- 「设置 → 搜索与建议」可为隐私标签选择独立引擎，也可设置自定义 HTTPS 模板，例如 `https://example.org/search?q=%s`。标签、书签和历史建议均在本地筛选，支持单独关闭。隐私标签不会显示历史建议。
- 「浏览工具 → 下载」可查看进度、取消、打开已保存的文件和移除记录。普通下载及 PDF 导出最多保留最近 50 条完成或中断记录。隐私和账户页的下载结束后不保留记录。清除记录会保留文件。进程退出后不能断点续传，取消或中断后保存位置可能留下不完整文件。
- 长按桌面图标可直接新建普通或隐私标签。隐私浏览默认启用截屏保护，切回普通标签后隐藏隐私标签标题。「标签管理」可一次关闭所有空间的隐私标签。
- 外接键盘可用 `Ctrl+J` 打开下载，`Ctrl+Shift+N` 新建隐私标签，`Ctrl+1` 至 `Ctrl+8` 按位置切换，`Ctrl+9` 跳到最后一个标签，`Ctrl+Shift+R` 忽略缓存刷新。用 `Ctrl+F` 打开页内查找，可筛选大小写、全字和链接。

<img src="docs/tabs.png" alt="标签休眠与内存管理" width="49%"> <img src="docs/split.png" alt="两个可独立操作的网页" width="49%">

## Firefox 账户与扩展

以下账户与扩展操作截图来自 0.3.0。新版可通过侧栏或浏览工具进入。

<img src="docs/sync.png" alt="账户设置" width="23%"> <img src="docs/account.png" alt="Mozilla 账户登录" width="23%"> <img src="docs/extensions.png" alt="扩展管理" width="23%"> <img src="docs/popup.png" alt="扩展面板" width="23%">

- 在菜单中打开「Firefox 同步」，或从设置打开「Firefox 账户与同步」。登录窗口仅允许访问 Mozilla 账户域名，请使用邮箱登录。可以分别选择书签、历史记录、普通标签页和登录密码。同步会合并本机和云端数据，退出登录后本机仍保留已经同步的书签、历史和密码。
- 可以手动同步，后台任务每小时请求一次同步，实际时间由 Android 调度。登录后在「其他设备」中查看远程标签页或发送当前网页。进入账户页或完成同步时会检查收到的标签。收到的标签列表只在当前进程中保留。
- 在菜单或设置的「扩展管理」中搜索 Mozilla 扩展目录，安装兼容 Android 的扩展。也可以从 HTTPS 链接或本机文件安装签名 XPI，本地导入上限为 64 MiB。安装和新增权限均需用户确认。展开「管理」可查看权限、控制隐私浏览访问、检查更新和卸载。
- 打开网页后进入「扩展管理 → 已安装」，点击「打开扩展」使用扩展面板。有独立设置页的扩展会显示「选项」。扩展的可用功能取决于 GeckoView 支持的接口，扩展与设置不会随账户同步。

## 浏览与隐私

- 空间共用 Cookie、书签和历史。普通标签重启后恢复，初始只加载选中的网址。关闭后可在侧栏或浏览工具中依次找回最近 10 个普通标签。
- 地址栏右侧的星标用于收藏网页。资料库支持搜索、新建文件夹、编辑和移动书签。历史列表对最近 1000 次访问按网址去重。首次启动会将旧版书签和历史导入 Mozilla Places。
- 长按链接打开操作菜单。支持页内查找、分享、桌面版网站和网页另存为 PDF。下载时用 Android 文件选择器指定保存位置。可提取正文的普通网页会出现阅读模式按钮，可调字号和纸色。
- 在设置中管理跟踪保护、仅 HTTPS 模式、浏览数据和已保存的登录信息。密码管理使用 Mozilla 的登录存储，在普通 HTTPS 网页上询问保存和填充。网站请求位置、相机或麦克风时需要授权。网页菜单中的「网站信息与权限」可以设置该站点的跟踪保护、清除数据和[重置已保存的网站授权](docs/site.png)。
- 隐私标签不会进入历史记录、最近关闭、重启恢复或标签同步。主动保存的书签和下载的文件会保留。

## 构建

需要 JDK 17 和 Android SDK 37.1。通过 `ANDROID_HOME` 或 `local.properties` 中的 `sdk.dir` 指定 SDK 目录。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

调试包在 `app/build/outputs/apk/debug/app-debug.apk`。首次构建会下载多个 CPU 架构的 GeckoView 和 Mozilla Android Components。构建任务会从同版本的 `feature-readerview` 中提取阅读模式资源。

### 账户配置与验证

默认沿用原项目中的 [Firefox for Android 公共 OAuth 客户端 ID](https://oauth.accounts.firefox.com/v1/client/a2270f727f45f648) `a2270f727f45f648`。该登记属于 Firefox for Android。公开分发前应向 Mozilla 确认使用授权，配置获准的客户端。可通过 Gradle 属性 `horizon.fxaClientId` 替换 ID，回调地址为 `https://accounts.firefox.com/oauth/success/<客户端 ID>`。

账户登录使用单独的 Gecko 会话，并在关闭时清理会话数据。应用只在该窗口处理受信任页面的 WebChannel 消息和匹配的 OAuth 回调，校验本次登录的 state。普通标签与外部 Intent 无法直接完成账户授权。

0.5.0 在模拟器上检查了平板和手机布局、系统文件选择器返回、下载记录、手动休眠与恢复、分屏、隐私模式截屏保护和页内查找。

此前的模拟器验证覆盖登录页打开与取消、uBlock Origin 安装和管理、资料迁移、阅读模式、位置授权与重置、拒绝相机访问以及 PDF 导出。真实账户授权、密码同步、跨设备收发仍需双端验证。建议用独立测试账户分别登录 Firefox 和 Horizon，逐项核对同步开关、双向新增与删除、发送标签页、重启恢复和退出账户后的行为。当前没有扫码配对、实时推送或多账户切换。

## 代码与许可

`Browser.kt` 负责浏览会话，`Storage.kt` 管理空间和标签。`Sidebar.kt` 和 `Pages.kt` 实现侧栏和并排浏览，`BrowserLook.kt` 保存外观偏好，`Landscape.kt` 绘制首页背景。`FirefoxSync.kt` 与 `LoginSession.kt` 管理账户，`Library.kt` 和 `Passwords.kt` 连接同步存储。`Addons.kt` 和 `ExtensionPanel.kt` 管理 GeckoView 扩展及其界面。

常用网站的部分图标由 [Simple Icons 13.21.0](https://github.com/simple-icons/simple-icons/tree/13.21.0) 转换为 Android 矢量资源。图标库采用 CC0-1.0，相关商标归各自权利人所有。

[RevoUI](https://central.sonatype.com/artifact/io.github.reverienook/revo-ui/0.1.1) 使用 GPL-3.0-or-later。GeckoView 和 Mozilla Android Components 包含 [MPL 2.0](https://www.mozilla.org/MPL/2.0/) 许可代码。分发时请核对各组件的许可、源代码和声明要求。
