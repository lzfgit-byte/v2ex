package com.v2exnative.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class NotesViewModel : ViewModel() {

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun load() {
        if (_loading.value) return
        _loading.value = true
        viewModelScope.launch {
            try {
                _notes.value = V2ex.notesRepository.list()
            } catch (error: Exception) {
                _message.value = error.message ?: "加载失败"
            } finally {
                _loading.value = false
            }
        }
    }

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