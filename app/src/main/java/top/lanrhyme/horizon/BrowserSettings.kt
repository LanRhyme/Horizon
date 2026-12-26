package top.lanrhyme.horizon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

private enum class Category(val label: String, val symbol: ImageVector) {
    Home("外观与首页", Icons.Outlined.Palette),
    Style("色彩与动效", Icons.Outlined.AutoAwesome),
    Search("搜索与建议", Icons.Outlined.Search),
    Web("网页与性能", Icons.Outlined.Language),
    Tabs("侧栏与标签页", Icons.Outlined.VerticalSplit),
    Favorites("常用网站", Icons.Outlined.GridView),
    Safety("隐私与安全", Icons.Outlined.Shield),
    Passwords("登录信息和密码", Icons.Outlined.Lock),
    Keys("键盘快捷键", Icons.Outlined.Keyboard)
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
        RevoSettingsScrollContainer(backgroundColor = c.bg, horizontalAlignment = Alignment.Start) {
            RevoSettingGroup {
                item {
                    RevoSettingNavigation("Firefox 账户", { b.panel = Panel.Account },
                        summary = b.sync.email.ifBlank { "登录并管理同步内容" },
                        icon = { Icon(Icons.Outlined.AccountCircle, null) })
                }
                item {
                    RevoSettingNavigation("扩展管理", { b.panel = Panel.Extensions },
                        badge = b.addons.installed.size.toString(), icon = { Icon(Icons.Outlined.Extension, null) })
                }
            }
            RevoSettingGroup("浏览器") {
                Category.entries.forEach { section ->
                    item(section) {
                        RevoSettingNavigation(section.label, { category = section; show = true },
                            icon = { Icon(section.symbol, null) }, selected = wide && section == category)
                    }
                }
            }
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizonMark(22.dp)
                Text("Horizon   " + BuildConfig.VERSION_NAME, color = c.subText, fontSize = 13.sp)
            }
        }
    }, detail = {
        SwapContent(category, Modifier.fillMaxSize(), Alignment.TopStart) { section ->
            Column {
                RevoSettingHeader(section.label, navigationIcon = if (wide) null else {
                    { ChromeAction(Icons.Rounded.ChevronLeft, "返回设置") { show = false } }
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
        if (look.shortcuts) item { RevoSettingNavigation("管理常用网站", { b.panel = Panel.Essentials }) }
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
        "刷新" to "R", "忽略缓存刷新" to "Shift R", "切换至指定标签" to "1–8", "最后一个标签" to "9")
    RevoSettingGroup {
        shortcuts.forEach { (name, keys) ->
            item { RevoSettingItem(name, trailing = { RevoKeycap(listOf("Ctrl") + keys.split(' ')) }) }
        }
    }
}

@Composable
fun EssentialsPanel(b: Browser) {
    val w = b.workspace
    val c = RevoTheme.colors
    val favorites = w.essentials
    val options = buildList {
        if (!b.tab.privateMode && b.tab.url.webUrl().isNotEmpty() && !b.tab.url.isAccountFlow()) add(b.tab.link)
        addAll(b.library.bookmarks.links)
        addAll(defaultSites)
    }.distinctBy { it.url.trimEnd('/') }.filter { link -> favorites.none { it.url.trimEnd('/') == link.url.trimEnd('/') } }
    Column {
        RevoSettingSwitch("在侧栏显示", b.look.essentials, { b.look.essentials = it }, summary = "所有空间共用，长按图标可拖动排序")
        if (favorites.isNotEmpty()) {
            RevoReorderable(favorites, { it.url }, { from, to ->
                w.updateEssentials(favorites.toMutableList().apply { add(to, removeAt(from)) })
            }, Modifier.padding(vertical = 8.dp), columns = 4) { link, _ ->
                Box(Modifier.fillMaxWidth().height(64.dp).background(c.panel, RevoTheme.current.smoothCardShape),
                    Alignment.Center) {
                    SiteMark(link.url, 26.dp)
                    Box(Modifier.align(Alignment.TopEnd)) {
                        ChromeAction(Icons.Rounded.RemoveCircle, "移除 " + link.title, size = 26.dp,
                            tint = c.subText) { w.updateEssentials(favorites - link) }
                    }
                }
            }
        }
        Section(if (favorites.size == 8) "最多可添加 8 个网站" else "添加网站")
        if (favorites.size < 8) LazyColumn {
            items(options, key = { it.url }) { link ->
                val add = { w.updateEssentials(favorites + link); b.look.essentials = true }
                LinkRow(link, add) { ChromeAction(Icons.Rounded.Add, "添加", tint = c.accent, click = add) }
            }
        }
    }
}
