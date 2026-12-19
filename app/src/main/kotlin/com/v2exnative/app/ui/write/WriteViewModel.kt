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

/** 发帖：对应 V2Fun 的 topicRouter.write + 草稿持久化（topicDraftAtom）；
 *  带 topicId 为编辑模式：预填编辑表单（正文/语法）+ 原帖标题/节点，保存走 /edit（节点变更走 /move） */
class WriteViewModel(context: Context, private val editTopicId: Long? = null) : ViewModel() {

    /** 编辑模式：预填原帖内容并保存编辑，不读写草稿 */
    val editing: Boolean = editTopicId != null

    data class UiState(
        val title: String = "",
        val nodeName: String = "",
        val nodeTitle: String = "",
        val content: String = "",
        /** "default"=V2EX 原生格式，"markdown"=Markdown */
        val syntax: String = "default",
        val submitting: Boolean = false,
        val loading: Boolean = false,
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

    private val _uiState = MutableStateFlow(if (editTopicId != null) UiState() else loadDraft())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** 发布成功事件：新帖 id（UI 消费后跳转详情页） */
    private val _published = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val published: SharedFlow<Long> = _published.asSharedFlow()

    /** 编辑保存成功事件：原帖 id（UI 消费后回详情页重拉） */
    private val _edited = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val edited: SharedFlow<Long> = _edited.asSharedFlow()

    /** 编辑前节点：保存时与当前节点比对，变更才发 /move */
    private var prevNodeName: String? = null

    init {
        if (editTopicId != null) loadEdit()
    }

    /** 编辑预填：原帖标题/节点取自详情，正文/语法取自编辑表单 */
    private fun loadEdit() {
        val id = editTopicId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val detail = V2ex.topicRepository.detail(id, 1)
                val info = V2ex.topicRepository.editInfo(id)
                prevNodeName = detail.topic.node?.name
                _uiState.update {
                    it.copy(
                        title = detail.topic.title,
                        nodeName = detail.topic.node?.name.orEmpty(),
                        nodeTitle = detail.topic.node?.title.orEmpty(),
                        content = info.content,
                        syntax = info.syntax,
                        loading = false,
                    )
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(loading = false, error = error.message ?: "加载失败") }
            }
        }
    }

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
        if (state.submitting || state.loading) return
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

        if (editTopicId != null) {
            val id = editTopicId
            viewModelScope.launch {
                _uiState.update { it.copy(submitting = true, error = null) }
                try {
                    V2ex.topicRepository.edit(
                        topicId = id,
                        title = title,
                        content = content.ifBlank { null },
                        nodeName = nodeName,
                        prevNodeName = prevNodeName,
                        syntax = state.syntax,
                        once = once,
                    )
                    _edited.tryEmit(id)
                } catch (error: Exception) {
                    _uiState.update {
                        it.copy(submitting = false, error = error.message ?: "保存失败")
                    }
                }
            }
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
        if (editTopicId != null) return // 编辑模式不写草稿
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