package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

private enum class SpaceAction { Create, Rename, Move, Delete }

@Composable
private fun spaceColor(index: Int): Color {
    if (index <= 0) return RevoTheme.colors.accent
    val night = RevoTheme.current.dark
    return Color.hsv((16f + 137.5f * index) % 360f, if (night) .38f else .65f, if (night) .98f else .52f)
}

@Composable
internal fun SpacePicker(b: Browser, rail: Boolean) {
    val c = RevoTheme.colors
    val space = b.tab.space
    val w = b.workspace
    var menu by remember(space.id) { mutableStateOf(false) }
    var action by remember(space.id) { mutableStateOf<SpaceAction?>(null) }
    val tint = spaceColor(w.spaces.indexOf(space))
    val other = w.spaces.firstOrNull { it != space }
    Box {
        if (rail) ChromeAction(Icons.Rounded.Layers, space.name, tint = tint) { menu = true }
        else Row(Modifier.height(if (b.look.dense) 36.dp else 42.dp).clip(RevoTheme.current.smoothCardShape)
            .revoHover().clickable { menu = true }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Layers, null, Modifier.size(17.dp), tint = tint)
            Text(space.name, Modifier.weight(1f, false).revoEdgeEntrance({ true }, replayKey = space.id,
                edge = RevoEdge.Start, distance = 6.dp, initialScale = 1f), color = c.text,
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RevoChevronIcon(menu)
        }
        RevoDropdownMenu(menu, { menu = false }, minWidth = 224.dp) {
            val counts = w.tabs.groupingBy { it.space }.eachCount()
            w.spaces.forEachIndexed { index, item ->
                RevoDropdownMenuItem(item.name, { menu = false; b.switchSpace(item) },
                    selected = item == space, leadingIcon = { Icon(Icons.Rounded.Layers, null, tint = spaceColor(index)) },
                    trailingIcon = { RevoBadge((counts[item] ?: 0).toString(), dense = true) })
            }
            HorizontalDivider(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = c.hairline)
            RevoDropdownMenuItem("新建空间", { menu = false; action = SpaceAction.Create },
                leadingIcon = { Icon(Icons.Rounded.Add, null) })
            RevoDropdownMenuItem("重命名空间", { menu = false; action = SpaceAction.Rename },
                leadingIcon = { Icon(Icons.Outlined.Edit, null) })
            if (other != null) {
                RevoDropdownMenuItem("移动当前标签到…", { menu = false; action = SpaceAction.Move },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) })
                RevoDropdownMenuItem("删除此空间", { menu = false; action = SpaceAction.Delete },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null) }, isDestructive = true)
            }
        }
    }
    when (action) {
        SpaceAction.Create, SpaceAction.Rename -> {
            val creating = action == SpaceAction.Create
            var name by remember { mutableStateOf(if (creating) "" else space.name) }
            val candidate = name.trim()
            val conflict = w.spaces.any { it.name.equals(candidate, ignoreCase = true) && (creating || it != space) }
            RevoDialogSurface({ action = null }, maxWidth = 360.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RevoSettingHeader(if (creating) "新建空间" else "重命名空间")
                    RevoTextInput(name, { name = it.take(24) }, "空间名称")
                    if (conflict) Text("此名称已被使用", color = c.error, fontSize = 13.sp)
                    RevoButton({
                        action = null
                        if (creating) {
                            val item = Space(candidate)
                            w.spaces.add(item)
                            b.newTab(item)
                        } else b.replaceSpace(space, space.copy(name = candidate))
                    }, Modifier.fillMaxWidth(), enabled = candidate.isNotBlank() && !conflict) {
                        Text(if (creating) "创建" else "保存")
                    }
                }
            }
        }
        SpaceAction.Move -> RevoDialogSurface({ action = null }, maxWidth = 360.dp) {
            RevoSettingHeader("移动当前标签到")
            Column(Modifier.verticalScroll(rememberScrollState())) {
                w.spaces.forEachIndexed { index, target ->
                    if (target != space) RevoDropdownMenuItem(target.name, {
                        action = null
                        b.single()
                        b.tab.space = target
                        b.panel = Panel.None
                        w.save()
                    }, leadingIcon = { Icon(Icons.Rounded.Layers, null, tint = spaceColor(index)) })
                }
            }
        }
        SpaceAction.Delete -> if (other != null) RevoConfirmDialog(
            "删除「${space.name}」？", "此空间的 ${b.tabs.size} 个标签将移到「${other.name}」，不会关闭网页。",
            "删除并转移", "取消", { action = null; b.replaceSpace(space, other) }, { action = null }, isDestructive = true)
        null -> Unit
    }
}

// Keep open tabs and undo entries in the same workspace after a rename or merge.
private fun Browser.replaceSpace(source: Space, target: Space) {
    val index = workspace.spaces.indexOf(source)
    if (index < 0) return
    if (target.id == source.id) workspace.spaces[index] = target
    else workspace.spaces.removeAt(index)
    workspace.tabs.forEach { if (it.space == source) it.space = target }
    closed.indices.forEach { i ->
        val (link, group) = closed[i]
        if (group == source) closed[i] = link to target
    }
    workspace.save()
}
