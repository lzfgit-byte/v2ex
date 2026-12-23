package com.v2exnative.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.parse.DraftNoteFormat
import com.v2exnative.core.model.Draft
import com.v2exnative.core.model.FolderOption
import com.v2exnative.core.model.Note
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/**
 * 记事本：站点原生文件夹（根列表含文件夹行 + 条目行；文件夹视图含该文件夹条目）；
 * 草稿条目（首行 --草稿-- 标记）解析为草稿可一键存回本机草稿列表。
 */
class NotesViewModel : ViewModel() {

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    /** 当前视图文件夹：null=根列表；非 null=该文件夹视图 */
    private val _folder = MutableStateFlow<String?>(null)
    val folder: StateFlow<String?> = _folder.asStateFlow()

    /** 当前视图文件夹标题（顶栏展示；根列表为 null） */
    private val _folderTitle = MutableStateFlow<String?>(null)
    val folderTitle: StateFlow<String?> = _folderTitle.asStateFlow()

    /** 站点文件夹选项（新建条目/编辑归属选择用） */
    private val _folders = MutableStateFlow<List<FolderOption>>(emptyList())
    val folders: StateFlow<List<FolderOption>> = _folders.asStateFlow()

    /** 记事条目 → 解析出的草稿（标题前缀为草稿标记的条目逐条取正文解析） */
    private val _draftNotes = MutableStateFlow<Map<Long, Draft>>(emptyMap())
    val draftNotes: StateFlow<Map<Long, Draft>> = _draftNotes.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    /** 仅刷新文件夹选项（编辑页归属选择用，不拉列表） */
    fun loadFolders() {
        viewModelScope.launch {
            _folders.value = runCatching { V2ex.notesRepository.folderOptions() }.getOrNull().orEmpty()
        }
    }

    fun enterFolder(folder: String, title: String) {
        _folder.value = folder
        _folderTitle.value = title
        load()
    }

    fun leaveFolder() {
        _folder.value = null
        _folderTitle.value = null
        load()
    }

    fun load() {
        if (_loading.value) return
        _loading.value = true
        viewModelScope.launch {
            val current = _folder.value
            try {
                val list =
                    if (current == null) V2ex.notesRepository.list()
                    else V2ex.notesRepository.listFolder(current)
                _notes.value = list
                _folders.value = V2ex.notesRepository.folderOptions()
                _draftNotes.value = parseDraftNotes(list)
            } catch (error: Exception) {
                _message.value = ErrorText.describe(error, "加载失败")
            } finally {
                _loading.value = false
            }
        }
    }

    private suspend fun parseDraftNotes(notes: List<Note>): Map<Long, Draft> =
        coroutineScope {
            notes.filter { !it.isFolder && it.title.startsWith(DraftNoteFormat.MARKER) }
                .map { note ->
                    async {
                        val content =
                            runCatching { V2ex.notesRepository.editorContent(note.id) }.getOrDefault("")
                        DraftNoteFormat.parse(content)?.let { note.id to it }
                    }
                }
                .mapNotNull { it.await() }
                .toMap()
        }

    /** 新建文件夹（URL 名 + 标题）：成功返回 true、空名/重名等失败返回 false */
    fun createFolder(name: String, title: String): Boolean {
        var ok = false
        viewModelScope.launch {
            ok = V2ex.notesRepository.mkdir(name.trim(), title.trim(), "")
            _message.value = if (ok) "文件夹已新建" else "新建文件夹失败"
            if (ok) load()
        }
        return ok
    }

    /** 解析条目为草稿存入本机草稿列表（草稿id 沿用条目内嵌id，后续编辑同步回同一条目） */
    fun importDraft(noteId: Long) {
        viewModelScope.launch {
            val draft =
                _draftNotes.value[noteId]
                    ?: runCatching { DraftNoteFormat.parse(V2ex.notesRepository.editorContent(noteId)) }
                        .getOrNull()
            if (draft == null) {
                _message.value = "解析失败：不是草稿条目"
                return@launch
            }
            V2ex.draftStore.save(draft)
            _message.value = "已解析为草稿"
        }
    }

    /** 编辑页正文；新建为空串 */
    suspend fun editorContent(id: Long): String =
        runCatching { V2ex.notesRepository.editorContent(id) }.getOrDefault("")

    /** 保存（parentId 为归属文件夹）；成功返回 true */
    suspend fun save(id: Long, content: String, parentId: Long?): Boolean =
        V2ex.notesRepository.save(id, content, parentId)

    /** 删除；成功返回 true */
    suspend fun delete(id: Long): Boolean = V2ex.notesRepository.delete(id)
}