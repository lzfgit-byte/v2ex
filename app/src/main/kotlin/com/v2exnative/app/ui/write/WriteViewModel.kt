package com.v2exnative.app.ui.write

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.NodeOption
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 发帖：对应 V2Fun 的 topicRouter.write + 草稿持久化（topicDraftAtom） */
class WriteViewModel(context: Context) : ViewModel() {

    data class UiState(
        val title: String = "",
        val nodeName: String = "",
        val nodeTitle: String = "",
        val content: String = "",
        /** "default"=V2EX 原生格式，"markdown"=Markdown */
        val syntax: String = "default",
        val submitting: Boolean = false,
        val error: String? = null,
    ) {
        /** 节点字段展示文案：「标题 / 名称」 */
        val nodeDisplay: String
            get() =
                when {
                    nodeTitle.isNotEmpty() && nodeName.isNotEmpty() -> "$nodeTitle / $nodeName"
                    nodeName.isNotEmpty() -> nodeName
                    nodeTitle.isNotEmpty() -> nodeTitle
                    else -> ""
                }
    }

    private val prefs =
        context.applicationContext.getSharedPreferences("topic_draft", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(loadDraft())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** 发布成功事件：新帖 id（UI 消费后跳转详情页） */
    private val _published = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val published: SharedFlow<Long> = _published.asSharedFlow()

    private fun loadDraft(): UiState =
        UiState(
            title = prefs.getString("title", "").orEmpty(),
            nodeName = prefs.getString("node", "").orEmpty(),
            nodeTitle = prefs.getString("nodeTitle", "").orEmpty(),
            content = prefs.getString("content", "").orEmpty(),
            syntax = prefs.getString("syntax", "default").orEmpty(),
        )

    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value, error = null) }
        saveDraft()
    }

    fun onContentChange(value: String) {
        _uiState.update { it.copy(content = value, error = null) }
        saveDraft()
    }

    fun onNodeSelected(node: NodeOption) {
        _uiState.update { it.copy(nodeName = node.name, nodeTitle = node.title, error = null) }
        saveDraft()
    }

    fun onSyntaxChange(syntax: String) {
        _uiState.update { it.copy(syntax = syntax) }
        saveDraft()
    }

    /** 图片上传成功：以 Markdown 图片语法追加进正文（网页端与本应用均渲染为图） */
    fun appendImage(link: String) {
        onContentChange(_uiState.value.content + " ![img](" + link + ") ")
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(error = message) }
    }

    fun submit() {
        val state = _uiState.value
        if (state.submitting) return
        val title = state.title.trim()
        val nodeName = state.nodeName.trim()
        val content = state.content.trim()
        if (title.isEmpty() || nodeName.isEmpty()) {
            _uiState.update { it.copy(error = "请填写节点和标题") }
            return
        }
        val once = V2ex.client.profileStore.profile.value?.once
        if (once.isNullOrEmpty()) {
            _uiState.update { it.copy(error = "登录态缺失，请重新登录") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true, error = null) }
            try {
                val topicId =
                    V2ex.topicRepository.write(
                        title = title,
                        content = content.ifBlank { null },
                        nodeName = nodeName,
                        syntax = state.syntax,
                        once = once,
                    )
                clearDraft()
                _published.tryEmit(topicId)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(submitting = false, error = error.message ?: "发帖失败")
                }
            }
        }
    }

    private fun saveDraft() {
        val state = _uiState.value
        prefs.edit()
            .putString("title", state.title)
            .putString("node", state.nodeName)
            .putString("nodeTitle", state.nodeTitle)
            .putString("content", state.content)
            .putString("syntax", state.syntax)
            .apply()
    }

    private fun clearDraft() {
        prefs.edit().clear().apply()
    }
}