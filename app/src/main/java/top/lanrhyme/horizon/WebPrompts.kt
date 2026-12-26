package top.lanrhyme.horizon

import android.net.Uri
import androidx.compose.runtime.*
import org.mozilla.geckoview.*
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.*

class WebPrompts(private val browser: Browser) : PromptDelegate, PromptInstanceDelegate {
    private var result: GeckoResult<PromptResponse>? = null
    var current by mutableStateOf<BasePrompt?>(null)
        private set

    private fun show(session: GeckoSession, prompt: BasePrompt): GeckoResult<PromptResponse>? {
        if (session !== browser.tab.session || browser.panel != Panel.None || current != null) return null
        prompt.delegate = this
        current = prompt
        return GeckoResult<PromptResponse>().also { result = it }
    }

    override fun onPromptDismiss(prompt: BasePrompt) {
        if (current === prompt) dismiss()
    }

    override fun onPromptUpdate(prompt: BasePrompt) {
        if (current != null) current = prompt
    }

    fun answer(response: PromptResponse?) {
        val target = result
        result = null
        current = null
        target?.complete(response)
    }

    fun dismiss() = answer(current?.takeUnless { it.isComplete }?.dismiss())

    override fun onButtonPrompt(session: GeckoSession, prompt: ButtonPrompt) = show(session, prompt)
    override fun onAlertPrompt(session: GeckoSession, prompt: AlertPrompt) = show(session, prompt)
    override fun onTextPrompt(session: GeckoSession, prompt: TextPrompt) = show(session, prompt)
    override fun onChoicePrompt(session: GeckoSession, prompt: ChoicePrompt) = show(session, prompt)
    override fun onRepostConfirmPrompt(session: GeckoSession, prompt: RepostConfirmPrompt) = show(session, prompt)
    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: BeforeUnloadPrompt) = show(session, prompt)
    override fun onPopupPrompt(session: GeckoSession, prompt: PopupPrompt) = show(session, prompt)
    override fun onFilePrompt(session: GeckoSession, prompt: FilePrompt) = show(session, prompt)

    fun files(files: List<Uri>) {
        val prompt = current as? FilePrompt ?: return
        val selected = files.filter { it.scheme == "content" }
        if (selected.isEmpty() || prompt.isComplete) return dismiss()
        answer(prompt.confirm(browser.getApplication(), selected.toTypedArray()))
    }

    override fun onLoginSave(session: GeckoSession, prompt: AutocompleteRequest<Autocomplete.LoginSaveOption>): GeckoResult<PromptResponse>? {
        if (browser.tab.privateMode || !browser.tab.url.startsWith("https://") || !browser.sync.passwords.enabled || prompt.options.isEmpty() ||
            !prompt.options.first().value.origin.startsWith("https://")) return null
        return show(session, prompt)
    }

    override fun onLoginSelect(session: GeckoSession, prompt: AutocompleteRequest<Autocomplete.LoginSelectOption>): GeckoResult<PromptResponse>? {
        if (browser.tab.privateMode || !browser.tab.url.startsWith("https://") || !browser.sync.passwords.enabled || prompt.options.isEmpty()) return null
        return show(session, prompt)
    }
}
