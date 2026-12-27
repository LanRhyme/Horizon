package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

internal fun shortcutSites(
    favorites: List<Link>, bookmarks: List<Link>, fill: Boolean, hidden: Set<String>,
): List<Link> {
    val suggestions = if (fill) (bookmarks.asSequence() + defaultSites.asSequence())
        .filterNot { hidden.isNotEmpty() && it.siteId() in hidden } else emptySequence()
    return (favorites.asSequence() + suggestions).filter { it.url.canSavePage() }
        .distinctBy { it.url.pageKey() }.take(8).toList()
}

@Composable
internal fun SiteEditor(w: Workspace, original: Link?, dismiss: () -> Unit) {
    val c = RevoTheme.colors
    var title by remember { mutableStateOf(original?.title.orEmpty().take(60)) }
    var url by remember { mutableStateOf(original?.url.orEmpty()) }
    val address = remember(url) { shortcutAddress(url) }
    val sites = w.essentials
    val duplicate = address != null && sites.any { it != original && it.url.pageKey() == address.pageKey() }
    val canSave = address != null && !duplicate && title.isNotBlank() && (original in sites || sites.size < 8)
    RevoDialogSurface(dismiss, maxWidth = 400.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SiteMark(address.orEmpty(), 38.dp, tile = true)
                Text(if (original in sites) "编辑常用网站" else "添加常用网站",
                    color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            RevoTextInput(title, { title = it.take(60) }, "网站名称")
            RevoTextInput(url, { url = it.take(8192) }, "网址，例如 example.org")
            if (duplicate || url.isNotBlank() && address == null) {
                Text(if (duplicate) "这个网址已在常用网站中" else "请输入有效的 HTTP 或 HTTPS 网址",
                    color = c.error, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RevoButton(dismiss, Modifier.weight(1f), primary = false) { Text("取消") }
                RevoButton({
                    val replacement = Link(title.trim(), address ?: return@RevoButton)
                    val index = sites.indexOf(original)
                    val updated = sites.toMutableList()
                    if (index < 0) updated.add(replacement) else updated[index] = replacement
                    w.updateEssentials(updated, removed = original)
                    dismiss()
                }, Modifier.weight(1f), enabled = canSave) { Text("保存") }
            }
        }
    }
}

@Composable
internal fun ShortcutActions(b: Browser, link: Link, dismiss: () -> Unit) {
    val w = b.workspace
    val c = RevoTheme.colors
    val pinned = link in w.essentials
    var editing by remember { mutableStateOf(false) }
    if (editing) return SiteEditor(w, link, dismiss)
    RevoDialogSurface(dismiss, maxWidth = 384.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
            LinkRow(link, { dismiss(); b.openSite(link) }) {
                Icon(Tabler.ArrowUpRight, "打开", tint = c.icon)
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.hairline)
            Tool(if (pinned) Tabler.Pencil else Tabler.Pin,
                if (pinned) "编辑常用网站" else "添加到常用网站") { editing = true }
            Tool(Tabler.Stack2, "在后台打开") { dismiss(); b.openInBackground(link) }
            Tool(Tabler.EyeOff, "在隐私标签中打开") {
                dismiss()
                b.newTab(privateMode = true)
                b.navigate(link.url)
            }
            Tool(Tabler.CircleMinus, if (pinned) "从常用网站移除" else "隐藏此推荐") {
                w.removeSite(link)
                dismiss()
            }
            Tool(Tabler.LayoutGrid, "管理常用网站") { dismiss(); b.panel = Panel.Essentials }
        }
    }
}

@Composable
fun EssentialsPanel(b: Browser) {
    val w = b.workspace
    val c = RevoTheme.colors
    val favorites = w.essentials
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Link?>(null) }
    val bookmarks = b.library.bookmarks.links
    val current = b.tab.link.takeIf { !b.tab.privateMode && it.url.canSavePage() }
    val options = remember(current, bookmarks, favorites) {
        val keys = favorites.map { it.url.pageKey() }.toSet()
        (listOfNotNull(current) + bookmarks + defaultSites)
            .filter { it.url.canSavePage() && it.url.pageKey() !in keys }.distinctBy { it.url.pageKey() }
    }
    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("已添加  ${favorites.size} / 8", Modifier.weight(1f), color = c.text,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                RevoTextButton({ adding = true }, enabled = favorites.size < 8) {
                    Icon(Tabler.Plus, null, Modifier.size(17.dp))
                    Text(" 自定义")
                }
            }
            if (favorites.isNotEmpty()) {
                RevoReorderable(favorites, { it.url }, { from, to ->
                    w.updateEssentials(favorites.toMutableList().apply { add(to, removeAt(from)) })
                }, Modifier.heightIn(max = 300.dp).padding(vertical = 6.dp), columns = 4) { link, _ ->
                    val shape = RevoTheme.current.smoothCardShape
                    Box(Modifier.fillMaxWidth().clip(shape).background(c.panel)
                        .clickable(onClickLabel = "编辑网站") { editing = link }) {
                        Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            SiteMark(link.url, 24.dp)
                            Text(link.title, Modifier.padding(horizontal = 4.dp), fontSize = 12.sp,
                                color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.align(Alignment.TopEnd)) {
                            ChromeAction(Tabler.CircleMinus, "移除 " + link.title, size = 30.dp,
                                tint = c.subText) { w.removeSite(link) }
                        }
                    }
                }
            }
            RevoSettingSwitch("在侧栏显示", b.look.essentials, { b.look.essentials = it },
                summary = "所有空间共用，轻点编辑，长按拖动排序")
            RevoSettingSwitch("自动补齐首页图标", b.look.fillShortcuts, { b.look.fillShortcuts = it },
                summary = "用书签和预设网站补齐空位")
            if (w.hiddenSites.isNotEmpty()) {
                RevoTextButton({ w.restoreSites() }) { Text("恢复已隐藏的推荐（${w.hiddenSites.size}）") }
            }
            if (favorites.size < 8) Section("快速添加")
        }
        if (favorites.size < 8) items(options, key = { it.url }) { link ->
            val add = { w.updateEssentials(favorites + link) }
            LinkRow(link, add) { ChromeAction(Tabler.Plus, "添加", tint = c.accent, click = add) }
        }
    }
    if (adding || editing != null) SiteEditor(w, editing) { adding = false; editing = null }
}
