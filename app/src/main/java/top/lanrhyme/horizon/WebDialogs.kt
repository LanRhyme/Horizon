package top.lanrhyme.horizon

import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoSession.PromptDelegate.*
import top.reverienook.revo.ui.*

@Composable
fun PasswordPanel(passwords: Passwords) {
    var query by remember { mutableStateOf("") }
    var delete by remember { mutableStateOf<LoginSummary?>(null) }
    LaunchedEffect(Unit) { passwords.refresh() }
    RevoSettingSwitch("询问保存和填充密码", passwords.enabled, passwords::toggle,
        summary = "仅在普通标签的 HTTPS 网页上使用")
    RevoTextInput(query, { query = it }, "搜索网站或用户名")
    val entries = passwords.entries.filter { it.origin.contains(query, true) || it.username.contains(query, true) }
    Section(if (entries.isEmpty()) "没有匹配的登录信息" else "已保存 · ${entries.size}")
    LazyColumn {
        items(entries, key = { it.guid }) { entry ->
            RevoListItem(entry.origin, supportingText = entry.username.ifBlank { "未设置用户名" },
                trailingContent = { Action(Icons.Rounded.DeleteOutline, "删除") { delete = entry } })
        }
    }
    delete?.let {
        RevoConfirmDialog("删除登录信息？", "删除 ${it.origin} 的登录信息。开启密码同步时，其他设备也会同步此更改。",
            "删除", "取消", { passwords.delete(it); delete = null }, { delete = null }, isDestructive = true)
    }
}

@Composable
fun WebDialog(browser: Browser) {
    val prompts = browser.prompts
    val prompt = prompts.current ?: return
    val colors = RevoTheme.colors
    if (prompt is FilePrompt) {
        val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { prompts.files(listOfNotNull(it)) }
        val multi = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), prompts::files)
        var launched by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(prompt) {
            if (!launched) {
                launched = true
                val types = prompt.mimeTypes.orEmpty().filter { '/' in it }.ifEmpty { listOf("*/*") }.toTypedArray()
                if (prompt.type == FilePrompt.Type.MULTIPLE) multi.launch(types) else single.launch(types)
            }
        }
        return
    }
    key(prompt) {
        var value by remember { mutableStateOf((prompt as? TextPrompt)?.defaultValue.orEmpty()) }
        val choices = remember {
            fun flatten(items: Array<out ChoicePrompt.Choice>): List<ChoicePrompt.Choice> =
                items.flatMap { choice -> choice.items?.let { flatten(it) } ?: listOf(choice) }
            flatten((prompt as? ChoicePrompt)?.choices.orEmpty()).filterNot { it.separator }
        }
        val selected = remember { choices.filter { it.selected }.map { it.id }.toMutableStateList() }
        val message = when (prompt) {
            is ButtonPrompt -> prompt.message
            is TextPrompt -> prompt.message
            is AlertPrompt -> prompt.message
            is ChoicePrompt -> prompt.message ?: "选择选项"
            is BeforeUnloadPrompt -> "离开此页？未保存的修改可能会丢失。"
            is RepostConfirmPrompt -> "重新提交表单数据？"
            is PopupPrompt -> "允许打开弹出窗口？\n${prompt.targetUri}"
            is AutocompleteRequest<*> -> if (prompt.options.first() is Autocomplete.LoginSaveOption)
                "保存或更新此网站的密码？" else "选择要填充的登录信息"
            else -> ""
        }
        RevoDialogSurface(prompts::dismiss, dismissOnBackdropTap = false) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(browser.tab.url.toUri().host.orEmpty(), fontWeight = FontWeight.Bold,
                    color = colors.text, fontSize = 17.sp, maxLines = 2)
                Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
                    Text(message.orEmpty(), color = colors.text)
                    if (prompt is TextPrompt) RevoTextInput(value, { value = it }, "输入内容")
                    if (prompt is ChoicePrompt) choices.forEach { choice ->
                        RevoListItem(choice.label, Modifier.clickable(enabled = !choice.disabled) {
                            if (prompt.type != ChoicePrompt.Type.MULTIPLE) prompts.answer(prompt.confirm(choice))
                            else if (!selected.remove(choice.id)) selected.add(choice.id)
                        }, trailingContent = { if (choice.id in selected) Text("✓", color = colors.accent) })
                    }
                    if (prompt is AutocompleteRequest<*>) prompt.options.forEach { option ->
                        val login = option.value as? Autocomplete.LoginEntry ?: return@forEach
                        RevoListItem(login.username.ifBlank { "未设置用户名" },
                            Modifier.clickable { prompts.answer(prompt.confirm(option)) }, supportingText = login.origin,
                            trailingContent = { Text(if (option is Autocomplete.LoginSaveOption) "保存" else "填充", color = colors.accent) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (prompt !is AlertPrompt) RevoButton(prompts::dismiss, Modifier.weight(1f), primary = false) { Text("取消") }
                    if (prompt !is AutocompleteRequest<*> && (prompt !is ChoicePrompt || prompt.type == ChoicePrompt.Type.MULTIPLE)) {
                        RevoButton({
                            prompts.answer(when (prompt) {
                                is ButtonPrompt -> prompt.confirm(ButtonPrompt.Type.POSITIVE)
                                is TextPrompt -> prompt.confirm(value)
                                is ChoicePrompt -> prompt.confirm(selected.toTypedArray())
                                is BeforeUnloadPrompt -> prompt.confirm(AllowOrDeny.ALLOW)
                                is RepostConfirmPrompt -> prompt.confirm(AllowOrDeny.ALLOW)
                                is PopupPrompt -> prompt.confirm(AllowOrDeny.ALLOW)
                                else -> prompt.dismiss()
                            })
                        }, Modifier.weight(1f)) { Text("确定") }
                    }
                }
            }
        }
    }
}
