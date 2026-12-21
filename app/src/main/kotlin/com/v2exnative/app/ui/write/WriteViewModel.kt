package com.v2exnative.app.ui.write

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Draft
import com.v2exnative.core.model.NodeOption
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 发帖：对应 V2Fun 的 topicRouter.write；草稿本机显式保存（存为草稿）、编辑已存草稿自动续存；
 *  带 topicId 为编辑模式：预填编辑表单（正文/语法）+ 原帖标题/节点，保存走 /edit（节点变更走 /move） */
class WriteViewModel(
    context: Context,
    private val editTopicId: Long? = null,
    private val draftId: Long? = null,
) : ViewModel() {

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

    private val store = V2ex.draftStore
    /** 当前草稿 id：null=新帖未存草稿；非 null=二次编辑已存草稿（改动自动续存） */
    private var currentDraftId: Long? = draftId

    private val _uiState = MutableStateFlow(initialState())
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
                val content = V2ex.topicRepository.editContent(id)
                prevNodeName = detail.topic.node?.name
                _uiState.update {
                    it.copy(
                        title = detail.topic.title,
                        nodeName = detail.topic.node?.name.orEmpty(),
                        nodeTitle = detail.topic.node?.title.orEmpty(),
                        content = content,
                        loading = false,
                    )
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(loading = false, error = error.message ?: "加载失败") }
            }
        }
    }

    /** 新帖空白；带 draftId 预填该草稿 */
    private fun initialState(): UiState {
        if (editTopicId != null) return UiState()
        val draft = draftId?.let { store.get(it) } ?: return UiState()
        return UiState(
            title = draft.title,
            nodeName = draft.nodeName,
            nodeTitle = draft.nodeTitle,
            content = draft.content,
            syntax = draft.syntax,
        )
    }

    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value, error = null) }
        persistIfDraft()
    }

    fun onContentChange(value: String) {
        _uiState.update { it.copy(content = value, error = null) }
        persistIfDraft()
    }

    fun onNodeSelected(node: NodeOption) {
        _uiState.update { it.copy(nodeName = node.name, nodeTitle = node.title, error = null) }
        persistIfDraft()
    }

    fun onSyntaxChange(syntax: String) {
        _uiState.update { it.copy(syntax = syntax) }
        persistIfDraft()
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
                // 草稿已发布：从草稿列表移除
                currentDraftId?.let { store.remove(it) }
                _published.tryEmit(topicId)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(submitting = false, error = error.message ?: "发帖失败")
                }
            }
        }
    }

    /** 存为草稿的记事本同步：标题重复待确认（null=无重复） */
    data class PendingDup(val noteId: Long, val title: String)

    private val _pendingDup = MutableStateFlow<PendingDup?>(null)
    val pendingDup: StateFlow<PendingDup?> = _pendingDup.asStateFlow()

    /** 同步结果提示（新建/更新记事本草稿） */
    private val _notice = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val notice: SharedFlow<String> = _notice.asSharedFlow()

    /**
     * 显式存为草稿：先落本机；记事本同步校验——草稿文件夹缺失自动新建，
     * 标题重复弹确认（更新既有 / 新建），不重复直接新建到记事本。
     */
    fun saveDraft() {
        if (editing) return
        val id = currentDraftId ?: System.currentTimeMillis()
        currentDraftId = id
        val draft = currentDraft()
        store.save(draft, sync = false)
        viewModelScope.launch {
            val dup =
                runCatching {
                        V2ex.notesRepository.findDraftNoteIdByTitle(draft.title, draft.id)
                    }
                    .getOrNull()
            if (dup == null) {
                val ok =
                    runCatching { V2ex.notesRepository.upsertDraftNoteTo(draft, null) }.getOrDefault(false)
                _notice.tryEmit(if (ok) "已存为草稿并同步到记事本" else "已存为草稿；记事本同步失败")
            } else {
                _pendingDup.value = PendingDup(noteId = dup, title = draft.title)
            }
        }
    }

    /** 标题重复确认：update=true 更新既有记事条目、false 新建条目 */
    fun resolveDuplicate(update: Boolean) {
        val dup = _pendingDup.value ?: return
        _pendingDup.value = null
        val draft = currentDraft()
        viewModelScope.launch {
            val ok =
                runCatching { V2ex.notesRepository.upsertDraftNoteTo(draft, if (update) dup.noteId else null) }
                    .getOrDefault(false)
            _notice.tryEmit(
                if (!ok) "记事本同步失败"
                else if (update) "已更新记事本中的同名草稿"
                else "已在记事本新建草稿条目"
            )
        }
    }

    /** 已存草稿的改动自动续存（新帖未存前不落盘） */
    private fun persistIfDraft() {
        if (editing || currentDraftId == null) return
        store.save(currentDraft())
    }

    private fun currentDraft(): Draft =
        Draft(
            id = currentDraftId ?: System.currentTimeMillis(),
            title = _uiState.value.title,
            nodeName = _uiState.value.nodeName,
            nodeTitle = _uiState.value.nodeTitle,
            content = _uiState.value.content,
            syntax = _uiState.value.syntax,
            savedAt =
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()),
        )
}
