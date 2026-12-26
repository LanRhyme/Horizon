package top.lanrhyme.horizon

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import org.mozilla.geckoview.WebExtension
import top.reverienook.revo.ui.*

@Composable
fun AddonPermissions(request: PermissionRequest) {
    RevoDialogSurface({ request.respond(false) }) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(request.title, fontWeight = FontWeight.Bold, color = RevoTheme.colors.text, fontSize = 18.sp)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (request.permissions.isEmpty()) Text("未申请额外权限", color = RevoTheme.colors.subText)
                request.permissions.forEach {
                    Text(it, color = RevoTheme.colors.subText, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RevoButton({ request.respond(false) }, Modifier.weight(1f), primary = false) { Text("取消") }
                RevoButton({ request.respond(true) }, Modifier.weight(1f)) { Text("允许") }
            }
        }
    }
}

@Composable
fun ExtensionPanel(b: Browser) {
    val a = b.addons
    val c = RevoTheme.colors
    val page = a.popup
    if (page != null) {
        EmbeddedPage(page, overlay = true)
        return
    }
    var removing by remember { mutableStateOf<WebExtension?>(null) }
    var direct by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) a.importFile(uri)
    }
    LaunchedEffect(Unit) { a.refresh() }
    RevoSegmentedBar(listOf("已安装", "发现扩展", "从文件安装"), a.section, {
        a.section = it
        a.status = null
        if (it == 1 && a.results.isEmpty()) a.search()
    })
    Spacer(Modifier.height(12.dp))
    if (a.busy || a.searching) RevoLinearProgressIndicator(modifier = Modifier.height(4.dp))
    a.status?.let { Text(it, Modifier.padding(8.dp), color = c.text, fontSize = 14.sp) }
    when (a.section) {
        0 -> if (a.installed.isEmpty()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 45.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp)) {
                Icon(Icons.Rounded.Extension, null, Modifier.size(52.dp), tint = c.accent)
                Text("还没有安装扩展", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                RevoButton({ a.section = 1; a.search() }, enabled = !a.busy) { Text("浏览 Firefox 扩展") }
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (b.tab.session == null) item { Section("浏览网页时可在这里打开扩展面板") }
            items(a.installed, key = { it.id }) { ext ->
                val meta = ext.metaData
                val action = a.action(ext)
                var details by remember { mutableStateOf(false) }
                Surface(shape = RevoSmoothCornerShape(20.dp), color = c.panel) {
                    Column(Modifier.fillMaxWidth().padding(8.dp)) {
                        RevoSettingSwitch(meta.name ?: ext.id, meta.enabled, { a.toggle(ext, it) },
                            summary = listOfNotNull(meta.version, meta.creatorName).joinToString("  ·  "), enabled = !a.busy)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (action != null) RevoTextButton({ action.click() }, primary = true,
                                enabled = !a.busy && action.enabled != false) { Text("打开扩展") }
                            if (meta.enabled && !meta.optionsPageUrl.isNullOrBlank())
                                RevoTextButton({ a.onOpenOptionsPage(ext) }) { Text("选项") }
                            RevoTextButton({ details = !details }) { Text(if (details) "收起" else "管理") }
                        }
                        if (details) {
                            if (meta.incognito != "not_allowed") {
                                RevoSettingSwitch("允许在隐私标签中运行", meta.allowedInPrivateBrowsing,
                                    { a.privateAccess(ext, it) }, enabled = !a.busy)
                            }
                            Section("已授予的权限")
                            val permissions = meta.requiredPermissions.orEmpty().toList() + meta.requiredOrigins.orEmpty() +
                                meta.grantedOptionalPermissions.orEmpty() + meta.grantedOptionalOrigins.orEmpty() +
                                meta.requiredDataCollectionPermissions.orEmpty() + meta.grantedOptionalDataCollectionPermissions.orEmpty()
                            Text(permissions.joinToString("、").ifEmpty { "无" }, Modifier.padding(8.dp), color = c.subText, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RevoTextButton({ a.update(ext) }, enabled = !a.busy) { Text("检查更新") }
                                RevoTextButton({ removing = ext }, enabled = !a.busy) { Text("卸载", color = c.error) }
                            }
                        }
                    }
                }
            }
        }
        1 -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RevoTextInput(a.query, { a.query = it }, "在 Mozilla 扩展目录中搜索", Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { a.search() }))
                Action(Icons.Rounded.Search, "搜索扩展") { a.search() }
            }
            if (a.results.isEmpty() && !a.searching && a.status == null) Section("没有找到可用的 Android 扩展")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                items(a.results, key = { it.id }) { item ->
                    val installed = a.installed.any { it.id == item.id }
                    Row(Modifier.fillMaxWidth().background(c.panel, RevoSmoothCornerShape(18.dp)).padding(15.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(item.title, color = c.text, fontWeight = FontWeight.Medium)
                            Text(item.summary, color = c.subText, fontSize = 13.sp, lineHeight = 18.sp,
                                maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        RevoTextButton({ a.install(item.file) }, primary = !installed, enabled = !installed && !a.busy) {
                            Text(if (installed) "已安装" else "添加")
                        }
                    }
                }
            }
        }
        else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("请选择经过 Mozilla 签名的 XPI 文件。安装前请核对来源和权限。", color = c.subText)
            RevoButton({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !a.busy) { Text("选择本地 XPI 文件") }
            Section("通过链接安装")
            RevoTextInput(direct, { direct = it }, "https://…/extension.xpi")
            RevoButton({ a.install(direct) }, Modifier.fillMaxWidth(), primary = false,
                enabled = !a.busy && direct.isNotBlank()) { Text("从链接安装") }
        }
    }
    removing?.let { ext ->
        RevoConfirmDialog("卸载 ${ext.metaData.name}？", "此扩展保存在本机的数据也会被删除。", "卸载", "取消",
            { removing = null; a.remove(ext) }, { removing = null }, isDestructive = true)
    }
}
