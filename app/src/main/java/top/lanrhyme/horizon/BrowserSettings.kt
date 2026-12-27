package top.lanrhyme.horizon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

private enum class SettingGroup(val label: String) {
    Appearance("个性化"), Browsing("浏览"), Data("隐私与数据")
}

private enum class Category(val group: SettingGroup, val label: String, val symbol: ImageVector, val keywords: String) {
    Home(SettingGroup.Appearance, "外观与首页", Tabler.Palette, "主题 深色 浅色 起始页 壁纸 磨砂玻璃 时钟 日期 图标大小 形状 列数 继续浏览 隐私报告 快捷工具 书签 网格 列表 手机底栏"),
    Style(SettingGroup.Appearance, "色彩与动效", Tabler.Sparkles, "配色 对比度 圆角 动画速度 专注模式 系统栏 地址栏位置"),
    Favorites(SettingGroup.Appearance, "常用网站", Tabler.LayoutGrid, "图标 推荐 排序 自定义网址 快捷方式"),
    Tabs(SettingGroup.Appearance, "侧栏与标签页", Tabler.LayoutSidebar, "侧边栏 宽度 折叠 行距 资料库 横滑 手势"),
    Search(SettingGroup.Browsing, "搜索与建议", Tabler.Search, "默认搜索引擎 隐私标签 地址栏建议 历史记录 稍后读 书签"),
    Web(SettingGroup.Browsing, "网页与性能", Tabler.World, "默认浏览器 桌面版网站 字体 字号 文字大小 缩放 放大 后台标签 自动休眠 内存"),
    Keys(SettingGroup.Browsing, "键盘快捷键", Tabler.Keyboard, "Ctrl Shift"),
    Safety(SettingGroup.Data, "隐私与安全", Tabler.Shield, "跟踪保护 全球隐私控制 截屏 HTTPS 清除浏览数据 历史记录 Cookie 下载记录 缓存 网站权限"),
    Passwords(SettingGroup.Data, "登录信息和密码", Tabler.Lock, "自动填充 保存密码")
}

@Composable
private fun SettingIcon(symbol: ImageVector, tint: Color) {
    Box(Modifier.size(32.dp).background(tint.copy(alpha = .11f), RevoTheme.corners.smoothShape(10.dp)),
        contentAlignment = Alignment.Center) {
        Icon(symbol, null, Modifier.size(19.dp), tint = tint)
    }
}

@Composable
private fun SettingsDirectory(b: Browser, selected: Category?, choose: (Category) -> Unit) {
    val c = RevoTheme.colors
    val violet = violetTint
    val green = greenTint
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    val term = query.trim()
    fun matches(text: String) = text.contains(term, ignoreCase = true)
    val account = matches("Firefox 账户 登录 同步 其他设备")
    val addons = matches("扩展管理 插件 附加组件")
    val sections = Category.entries.filter { matches(it.label) || matches(it.keywords) || matches(it.group.label) }
    RevoSettingsScrollContainer(backgroundColor = c.bg, horizontalAlignment = Alignment.Start) {
        RevoSearchBar(query, { query = it }, "搜索设置", "清空", Modifier.fillMaxWidth().padding(bottom = 12.dp))
        if (account || addons) RevoSettingGroup {
            if (account) item {
                RevoSettingNavigation("Firefox 账户", { b.panel = Panel.Account },
                    summary = b.sync.email.ifBlank { "登录并管理同步内容" },
                    icon = { SettingIcon(Tabler.UserCircle, c.accent) })
            }
            if (addons) item {
                RevoSettingNavigation("扩展管理", { b.panel = Panel.Extensions },
                    badge = b.addons.installed.size.toString(), icon = { SettingIcon(Tabler.Puzzle, violet) })
            }
        }
        sections.groupBy { it.group }.forEach { (group, categories) ->
            val tint = when (group) {
                SettingGroup.Appearance -> violet
                SettingGroup.Data -> green
                SettingGroup.Browsing -> c.accent
            }
            RevoSettingGroup(group.label) {
                categories.forEach { section ->
                    item(section) {
                        val detail = if (term.isEmpty() || matches(section.label) || matches(group.label)) null else
                            section.keywords.split(' ').filter(::matches).joinToString(" · ")
                        RevoSettingNavigation(section.label, { focus.clearFocus(); choose(section) },
                            summary = detail.orEmpty(), selected = section == selected,
                            icon = { SettingIcon(section.symbol, if (selected == section) c.accent else tint) })
                    }
                }
            }
        }
        if (term.isNotEmpty() && !account && !addons && sections.isEmpty()) {
            RevoEmptyState("没有匹配的设置", Modifier.fillMaxWidth().padding(vertical = 18.dp),
                description = "试试「壁纸」「搜索引擎」或「缓存」", icon = { Icon(Tabler.Search, null) })
        }
        if (term.isBlank()) Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizonMark(22.dp)
            Text("Horizon   " + BuildConfig.VERSION_NAME, color = c.subText, fontSize = 13.sp)
        }
    }
}

@Composable
fun BrowserSettings(b: Browser, wide: Boolean, customize: Boolean) {
    var category by remember { mutableStateOf(Category.Home) }
    var show by remember { mutableStateOf(customize) }
    val c = RevoTheme.colors
    val secure = show && category == Category.Passwords || wide && category == Category.Passwords
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(secure, activity) {
        val window = activity?.window
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        val apply = secure && window != null && window.attributes.flags and flag == 0
        if (apply) window.addFlags(flag)
        onDispose { if (apply) window.clearFlags(flag) }
    }
    BackHandler(!wide && show) { show = false }
    RevoSettingsLayout(wide, show, directory = {
        SettingsDirectory(b, if (wide) category else null) { category = it; show = true }
    }, detail = {
        SwapContent(category, Modifier.fillMaxSize(), Alignment.TopStart) { section ->
            Column {
                RevoSettingHeader(section.label, navigationIcon = if (wide) null else {
                    { ChromeAction(Tabler.ChevronLeft, "返回设置") { show = false } }
                })
                Spacer(Modifier.height(6.dp))
                when (section) {
                    Category.Favorites -> EssentialsPanel(b)
                    Category.Safety -> PrivacyPanel(b)
                    Category.Passwords -> if (secure) PasswordPanel(b.sync.passwords)
                    else -> RevoSettingsScrollContainer(backgroundColor = c.bg) {
                        when (section) {
                            Category.Home -> Appearance(b)
                            Category.Style -> StyleSettings(b.look)
                            Category.Web -> WebSettings(b)
                            Category.Search -> SearchSettings(b)
                            Category.Tabs -> SidebarSettings(b.look)
                            else -> KeyboardShortcuts()
                        }
                    }
                }
            }
        }
    })
}

@Composable
private fun Appearance(b: Browser) {
    val look = b.look
    RevoSettingGroup {
        item { RevoSettingSegment("主题", listOf("跟随系统", "浅色", "深色"), b.theme, b::appearance) }
        item { RevoSettingSwitch("显示起始页壁纸", look.wallpaper, { look.wallpaper = it }) }
        item { RevoSettingSwitch("磨砂玻璃", look.glass, { look.glass = it }, enabled = RevoTheme.supportsBlur) }
    }
    RevoSettingGroup("手机与资料库") {
        item { RevoSettingDropdown("底栏快捷按钮", listOf("书签", "历史记录", "稍后读", "下载"), look.phoneShortcut,
            { look.phoneShortcut = it }, summary = "长按可打开书签或历史记录") }
        item { RevoSettingSegment("书签视图", listOf("列表", "网格"), if (look.bookmarkGrid) 1 else 0,
            { look.bookmarkGrid = it == 1 }) }
        item { RevoSettingSwitch("紧凑文件夹", look.compactFolders, { look.compactFolders = it }) }
        if (!look.bookmarkGrid) item {
            RevoSettingSwitch("紧凑书签列表", look.compactBookmarks, { look.compactBookmarks = it },
                summary = "缩小图标并隐藏网址")
        }
    }
    RevoSettingGroup("新标签页") {
        item {
            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Scene.entries.forEach { item ->
                    val shape = RevoTheme.corners.smoothShape(12.dp)
                    val c = RevoTheme.colors
                    Column(Modifier.weight(1f).clip(shape).clickable { look.wallpaper(item) },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Landscape(item, Modifier.fillMaxWidth().height(76.dp).clip(shape)
                            .border(if (look.scene == item) 2.dp else 0.dp,
                                if (look.scene == item) c.accent else c.hairline, shape))
                        Text(item.label, Modifier.padding(top = 6.dp), fontSize = 13.sp,
                            color = if (look.scene == item) c.accent else c.subText)
                    }
                }
            }
        }
        item { RevoSettingSwitch("显示时钟", look.clock, { look.clock = it }) }
        if (look.clock) {
            item { RevoSettingSwitch("24 小时制", look.hour24, { look.hour24 = it }) }
            item { RevoSettingSwitch("显示秒钟", look.showSeconds, { look.showSeconds = it }) }
            item { RevoSettingSwitch("显示日期", look.showDate, { look.showDate = it }) }
        }
        item { RevoSettingSwitch("显示常用网站", look.shortcuts, { look.shortcuts = it }) }
        if (look.shortcuts) {
            item { RevoSettingNavigation("管理常用网站", { b.panel = Panel.Essentials }) }
            item { RevoSettingSegment("图标大小", listOf("小", "标准", "大"), look.iconSize, { look.iconSize = it }) }
            item { RevoSettingSegment("图标形状", listOf("圆角", "方形", "圆形"), look.iconShape, { look.iconShape = it }) }
            item { RevoSettingDropdown("每行网站数", listOf("自动", "3 个", "4 个", "5 个"), look.siteColumns,
                { look.siteColumns = it }, summary = "小屏幕和大字体下会自动减少列数") }
            item { RevoSettingSwitch("显示网站名称", look.siteLabels, { look.siteLabels = it }) }
        }
        if (!look.clock) item { RevoSettingSwitch("显示 Horizon 标志", look.wordmark, { look.wordmark = it }) }
        item { RevoSettingSwitch("显示快捷工具", look.showQuickTools, { look.showQuickTools = it }, summary = "稍后读、历史记录和下载") }
        item { RevoSettingSwitch("显示继续浏览", look.showRecent, { look.showRecent = it }) }
        item { RevoSettingSwitch("显示隐私报告", look.showReport, { look.showReport = it }) }
    }
}

@Composable
private fun SidebarSettings(look: BrowserLook) {
    RevoSettingGroup {
        item { RevoSettingSegment("侧栏位置", listOf("左侧", "右侧"), if (look.right) 1 else 0, { look.right = it == 1 }) }
        item {
            var value by remember { mutableFloatStateOf(look.width.toFloat()) }
            RevoSettingSlider("展开宽度", value, value.toInt().toString() + " dp", { value = it },
                valueRange = 232f..340f, onValueChangeFinished = { look.resize(value.toInt()) })
        }
        item { RevoSettingSwitch("仅显示标签图标", look.collapsed, { look.collapsed = it }, summary = "在宽屏窗口中折叠侧栏") }
        item { RevoSettingSwitch("紧凑标签行距", look.dense, { look.dense = it }) }
        item { RevoSettingSwitch("横滑工具栏切换标签", look.swipeTabs, { look.swipeTabs = it },
            summary = "手机上向左滑到下一个标签，向右返回上一个") }
        item { RevoSettingSwitch("显示底部资料库入口", look.showFooter, { look.showFooter = it }) }
        item { RevoSettingSwitch("显示常用网站", look.essentials, { look.essentials = it }) }
    }
    Spacer(Modifier.height(12.dp))
    RevoSettingInfoCard("整理标签", "长按标签上下拖动排序，向右滑动可固定，向左滑动可关闭。固定标签在当前空间顶部显示。")
}

@Composable
private fun KeyboardShortcuts() {
    val shortcuts = listOf("搜索或输入网址" to "L", "新建标签页" to "T", "关闭标签页" to "W",
        "恢复关闭的标签页" to "Shift T", "下一个标签页" to "Tab", "上一个标签页" to "Shift Tab",
        "页内查找" to "F", "专注模式" to "S", "新建隐私标签页" to "Shift N",
        "收藏当前页" to "D", "书签" to "B", "历史记录" to "H", "下载" to "J",
        "加入稍后读" to "Shift D", "稍后读" to "Shift B", "隐私与安全" to "Shift Del",
        "刷新" to "R", "忽略缓存刷新" to "Shift R", "切换至指定标签" to "1–8", "最后一个标签" to "9")
    RevoSettingGroup {
        shortcuts.forEach { (name, keys) ->
            item { RevoSettingItem(name, trailing = { RevoKeycap(listOf("Ctrl") + keys.split(' ')) }) }
        }
    }
}
