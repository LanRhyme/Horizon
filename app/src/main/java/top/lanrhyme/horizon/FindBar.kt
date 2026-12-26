package top.lanrhyme.horizon

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import org.mozilla.geckoview.GeckoSession
import top.reverienook.revo.ui.*

@Composable
fun FindBar(b: Browser) {
    val finder = b.tab.session?.finder
    var query by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var criteria by remember { mutableIntStateOf(0) }
    var sequence by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    DisposableEffect(finder) {
        val original = finder?.displayFlags ?: 0
        finder?.displayFlags = original or GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
        onDispose {
            sequence++
            finder?.clear()
            finder?.displayFlags = original
        }
    }
    fun find(back: Boolean = false) {
        val id = ++sequence
        if (query.isEmpty()) {
            count = ""
            finder?.clear()
            return
        }
        val direction = if (back) GeckoSession.FINDER_FIND_BACKWARDS else GeckoSession.FINDER_FIND_FORWARD
        finder?.find(query, criteria or direction)?.accept { result ->
            if (result != null && id == sequence)
                count = if (result.total > 0) "${result.current}/${result.total}" else "0/0"
        }
    }
    LaunchedEffect(query, criteria, finder) {
        count = ""
        val id = ++sequence
        if (query.isNotEmpty()) delay(120)
        if (id == sequence) find()
    }
    Row(Modifier.padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RevoTextInput(query, { query = it }, "页内查找", Modifier.weight(1f).focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { find() }))
        Text(count, Modifier.padding(horizontal = 4.dp), color = RevoTheme.colors.subText, fontSize = 12.sp)
        Box {
            ChromeAction(Icons.Rounded.Tune, "查找选项", tint = if (criteria == 0) RevoTheme.colors.text else RevoTheme.colors.accent) {
                menu = true
            }
            RevoDropdownMenu(menu, { menu = false }) {
                listOf("区分大小写" to GeckoSession.FINDER_FIND_MATCH_CASE, "全字匹配" to GeckoSession.FINDER_FIND_WHOLE_WORD,
                    "仅查找链接" to GeckoSession.FINDER_FIND_LINKS_ONLY).forEach { (label, flag) ->
                    RevoDropdownMenuItem(label, { criteria = criteria xor flag; menu = false }, selected = criteria and flag != 0)
                }
            }
        }
        ChromeAction(Icons.Rounded.ExpandLess, "上一个", query.isNotEmpty()) { find(true) }
        ChromeAction(Icons.Rounded.ExpandMore, "下一个", query.isNotEmpty()) { find() }
        ChromeAction(Icons.Rounded.Close, "关闭查找") { b.panel = Panel.None }
    }
}
