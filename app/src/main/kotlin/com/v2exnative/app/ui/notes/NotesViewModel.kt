package com.v2exnative.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.NoteFolderStore
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.parse.DraftNoteFormat
import com.v2exnative.core.model.Draft
import com.v2exnative.core.model.Note
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class NotesViewModel : ViewModel() {

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** 记事条目 → 解析出的草稿（标题前缀为草稿标记的条目逐条取正文解析） */
    private val _draftNotes = MutableStateFlow<Map<Long, Draft>>(emptyMap())
    val draftNotes: StateFlow<Map<Long, Draft>> = _draftNotes.asStateFlow()

    /** 本机文件夹（不含内置「草稿」） */
    val folders: StateFlow<List<String>> = V2ex.noteFolderStore.folders

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun load() {
        if (_loading.value) return
        _loading.value = true
        viewModelScope.launch {
            try {
                val list = V2ex.notesRepository.list()
                _notes.value = list
                _draftNotes.value = parseDraftNotes(list)
            } catch (error: Exception) {
                _message.value = error.message ?: "加载失败"
            } finally {
                _loading.value = false
            }
        }
    }

    private suspend fun parseDraftNotes(notes: List<Note>): Map<Long, Draft> =
        coroutineScope {
            notes.filter { it.title.startsWith(DraftNoteFormat.MARKER) }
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

    /** 条目归属文件夹：草稿条目恒为内置「草稿」，其余读本机归类 */
    fun folderOf(note: Note): String? =
        if (_draftNotes.value.containsKey(note.id)) NoteFolderStore.DRAFT_FOLDER
        else V2ex.noteFolderStore.folderOf(note.id)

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

    fun createFolder(name: String): Boolean = V2ex.noteFolderStore.createFolder(name)

    fun assignFolder(noteId: Long, folder: String?) = V2ex.noteFolderStore.assign(noteId, folder)

    fun clearMessage() {
        _message.value = null
    }

    /** 编辑页正文；新建为空串 */
    suspend fun editorContent(id: Long): String =
        runCatching { V2ex.notesRepository.editorContent(id) }.getOrDefault("")

    /** 保存；成功返回 true */
    suspend fun save(id: Long, content: String): Boolean = V2ex.notesRepository.save(id, content)

    /** 删除；成功返回 true */
    suspend fun delete(id: Long): Boolean = V2ex.notesRepository.delete(id)
}