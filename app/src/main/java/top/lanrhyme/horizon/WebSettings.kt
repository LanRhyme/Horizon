package top.lanrhyme.horizon

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

@Composable
internal fun DefaultBrowser(b: Browser) {
    val context = LocalContext.current
    fun isBrowser() = Build.VERSION.SDK_INT >= 29 &&
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_BROWSER)
    var selected by remember { mutableStateOf(isBrowser()) }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { selected = isBrowser() }
    RevoSettingNavigation("默认浏览器", {
        val chooser = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        val intent = if (Build.VERSION.SDK_INT >= 29 && !isBrowser()) {
            val manager = context.getSystemService(RoleManager::class.java)
            if (manager.isRoleAvailable(RoleManager.ROLE_BROWSER)) manager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
            else chooser
        } else chooser
        runCatching { role.launch(intent) }.onFailure { b.message("请在系统的默认应用设置中选择浏览器") }
    }, summary = if (selected) "已设为 Horizon" else "在系统中选择默认浏览器",
        icon = { Icon(Icons.Outlined.Language, null) })
}

@Composable
fun WebSettings(b: Browser) {
    val o = b.options
    RevoSettingGroup {
        item { DefaultBrowser(b) }
        item { RevoSettingSwitch("默认打开桌面版网站", o.desktop, { o.desktop = it }, summary = "应用于新建的普通标签") }
        item { RevoSettingSwitch("允许网页字体", o.webFonts, { o.webFonts = it }, summary = "部分站点需要刷新后生效") }
    }
    RevoSettingGroup("缩放与阅读") {
        item { RevoSettingSwitch("跟随系统字号", o.systemText, { o.systemText = it }) }
        if (!o.systemText) item {
            var size by remember { mutableFloatStateOf(o.font.toFloat()) }
            RevoSettingSlider("网页文字大小", size, "${size.toInt()}%", { size = it }, valueRange = 75f..200f,
                onValueChangeFinished = { o.resize(size.toInt()) })
        }
        item { RevoSettingSwitch("强制允许缩放", o.zoom, { o.zoom = it }, summary = "在限制缩放的网页上也可双指缩放") }
        item { RevoSettingSwitch("输入时自动放大", o.autoZoom, { o.autoZoom = it }) }
    }
    MemorySettings(b)
}

@Composable
fun SearchSettings(b: Browser) {
    val o = b.options
    val engines = o.engines
    val names = engines.map { it.label }
    var custom by remember(o.template) { mutableStateOf(o.template) }
    val valid = validSearchTemplate(custom.trim())
    RevoSettingGroup {
        item { RevoSettingDropdown("默认搜索引擎", names, engines.indexOf(o.effective(b.engine, false)),
            { b.searchWith(engines[it]) }) }
        item { RevoSettingDropdown("隐私标签", listOf("跟随默认") + names,
            engines.indexOfFirst { it == o.privateEngine } + 1, { o.choosePrivate(engines.getOrNull(it - 1)) }) }
    }
    RevoSettingGroup("地址栏建议 · 仅在本机匹配") {
        item { RevoSettingSwitch("打开的标签", o.tabs, { o.tabs = it }) }
        item { RevoSettingSwitch("书签", o.bookmarks, { o.bookmarks = it }) }
        item { RevoSettingSwitch("历史记录", o.history, { o.history = it }, summary = "隐私标签始终隐藏历史记录") }
    }
    RevoSettingGroup("自定义搜索引擎") {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("输入 HTTPS 地址，用 %s 代表搜索词。保存后可在上方选择自定义引擎。",
                    color = RevoTheme.colors.subText, fontSize = 14.sp)
                RevoTextInput(custom, { custom = it }, "https://example.org/search?q=%s", Modifier.fillMaxWidth())
                if (custom.isNotBlank() && !valid) Text("请检查网址，并在路径或查询参数中保留一个 %s",
                    color = RevoTheme.colors.error, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (o.template.isNotBlank()) RevoTextButton({
                        if (b.engine == Engine.Custom) b.searchWith(Engine.Bing)
                        o.customize("")
                    }) { Text("移除") }
                    RevoButton({ o.customize(custom); b.message("已保存自定义搜索引擎") },
                        enabled = valid && custom.trim() != o.template) { Text("保存") }
                }
            }
        }
    }
}

@Composable
fun StyleSettings(look: BrowserLook) {
    RevoSettingGroup("色彩") {
        item { RevoSettingSegment("配色", listOf("柔和", "中性", "大地", "明亮"), look.palette, { look.palette = it }) }
        item { RevoSettingSegment("对比度", listOf("轻柔", "标准", "高"), look.contrast, { look.contrast = it }) }
        if (RevoTheme.supportsWallpaper) item {
            RevoSettingSwitch("使用系统主题色", look.followAccent, { look.followAccent = it })
        }
    }
    RevoSettingGroup("界面") {
        item { RevoSettingSegment("动效", listOf("流畅", "快速", "关闭"), look.motionStyle, { look.motionStyle = it }) }
        item {
            var radius by remember { mutableFloatStateOf(look.radius.toFloat()) }
            RevoSettingSlider("圆角大小", radius, "${radius.toInt()} dp", { radius = it }, valueRange = 0f..28f,
                onValueChangeFinished = { look.radius = radius.toInt() })
        }
        item { RevoSettingSwitch("专注模式下隐藏系统栏", look.immersive, { look.immersive = it },
            summary = "从屏幕边缘滑入可临时显示系统栏") }
        item { RevoSettingSwitch("手机网页地址栏放在底部", look.bottomAddress, { look.bottomAddress = it }) }
    }
}
