package com.v2exnative.app.ui.topic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.app.ReadTopicsStore
import com.v2exnative.core.model.Reply
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

class TopicDetailViewModel(private val topicId: Long) : ViewModel() {

    data class UiState(
        val topic: Topic? = null,
        val replies: List<Reply> = emptyList(),
        val page: Int = 0,
        val lastPage: Int = 1,
        val loading: Boolean = false,
        val error: String? = null,
        val replying: Boolean = false,
        val actionMessage: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val detail = V2ex.topicRepository.detail(topicId, 1)
                _uiState.update {
                    it.copy(
                        topic = detail.topic,
                        replies = detail.topic.replies,
                        page = detail.page,
                        lastPage = detail.lastPage,
                        loading = false,
                    )
                }
                // 记录最近浏览（「最近浏览」页数据源之一，对应 V2Fun 的应用内浏览记录）
                val topic = detail.topic
                V2ex.recentTopicsStore.record(
                    id = topic.id,
                    title = topic.title,
                    username = topic.member?.username.orEmpty(),
                    avatar = topic.member?.avatar,
                )
                // 已读标记（内存态，app 退出前有效）：列表项显示已读背景色
                ReadTopicsStore.mark(topic.id)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.page <= 0 || state.page >= state.lastPage) return

        val nextPage = state.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val detail = V2ex.topicRepository.detail(topicId, nextPage)
                _uiState.update { state ->
                    state.copy(
                        // 翻页去重：回复页随新回复插入下移，跨页边界会重复楼层
                        replies = (state.replies + detail.topic.replies).distinctBy { it.id },
                        page = detail.page,
                        lastPage = detail.lastPage,
                        loading = false,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }

    /** 发送回复；parentId 为父楼层 id（回复该楼时携带，站点据此成楼）；
     *  onResult（主线程）告知成功/失败，由调用方决定是否收起输入面板 */
    fun reply(content: String, parentId: Long? = null, onResult: (Boolean) -> Unit = {}) {
        val once = V2ex.client.profileStore.profile.value?.once
        if (once == null) {
            _uiState.update { it.copy(actionMessage = "请先登录") }
            onResult(false)
            return
        }
        if (content.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(replying = true) }
            try {
                V2ex.topicRepository.reply(topicId, content, once, parentId)
                reloadAllReplies()
                _uiState.update { it.copy(replying = false, actionMessage = "回复成功") }
                onResult(true)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(replying = false, actionMessage = ErrorText.describe(error, "回复失败"))
                }
                onResult(false)
            }
        }
    }

    /** 追加附言：POST /append/topic/{id}；onResult（主线程）告知成功/失败 */
    fun append(content: String, onResult: (Boolean) -> Unit = {}) {
        val once = V2ex.client.profileStore.profile.value?.once
        if (once == null) {
            _uiState.update { it.copy(actionMessage = "请先登录") }
            onResult(false)
            return
        }
        if (content.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(replying = true) }
            try {
                V2ex.topicRepository.append(topicId, content, once)
                reloadAllReplies()
                _uiState.update { it.copy(replying = false, actionMessage = "附言成功") }
                onResult(true)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(replying = false, actionMessage = ErrorText.describe(error, "附言失败"))
                }
                onResult(false)
            }
        }
    }

    fun toggleLike() {
        val topic = _uiState.value.topic ?: return
        val once = requireOnce() ?: return
        val cancel = topic.liked
        val optimistic =
            topic.copy(
                liked = !cancel,
                likes = (topic.likes + if (cancel) -1 else 1).coerceAtLeast(0),
            )
        _uiState.update { it.copy(topic = optimistic) }
        viewModelScope.launch {
            try {
                V2ex.topicRepository.like(topicId, once, cancel)
            } catch (error: Exception) {
                _uiState.update { state ->
                    state.copy(topic = topic, actionMessage = ErrorText.describe(error, "操作失败"))
                }
            }
        }
    }

    fun thank() {
        val topic = _uiState.value.topic ?: return
        val once = requireOnce() ?: return
        if (topic.thanked) return
        val optimistic = topic.copy(thanked = true, thanks = topic.thanks + 1)
        _uiState.update { it.copy(topic = optimistic) }
        viewModelScope.launch {
            try {
                V2ex.topicRepository.thank(topicId, once)
            } catch (error: Exception) {
                _uiState.update { state ->
                    state.copy(topic = topic, actionMessage = ErrorText.describe(error, "感谢失败"))
                }
            }
        }
    }

    fun vote(up: Boolean) {
        val topic = _uiState.value.topic ?: return
        val once = requireOnce() ?: return
        viewModelScope.launch {
            try {
                val votes = V2ex.topicRepository.vote(topicId, once, up)
                _uiState.update { state ->
                    state.topic?.let { state.copy(topic = it.copy(votes = votes)) } ?: state
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(actionMessage = ErrorText.describe(error, "操作失败")) }
            }
        }
    }

    /** 忽略/取消忽略帖子 */
    fun ignore(cancel: Boolean) {
        val once = requireOnce() ?: return
        viewModelScope.launch {
            try {
                V2ex.topicRepository.ignore(topicId, once, cancel)
                _uiState.update { it.copy(actionMessage = if (cancel) "取消忽略成功" else "忽略成功") }
            } catch (error: Exception) {
                _uiState.update { it.copy(actionMessage = ErrorText.describe(error, "操作失败")) }
            }
        }
    }

    fun thankReply(replyId: Long) {
        val reply = _uiState.value.replies.firstOrNull { it.id == replyId } ?: return
        val once = requireOnce() ?: return
        if (reply.thanked) return
        viewModelScope.launch {
            try {
                V2ex.topicRepository.thankReply(replyId, once)
                _uiState.update { state ->
                    state.copy(
                        replies =
                            state.replies.map { item ->
                                if (item.id == replyId) {
                                    item.copy(thanked = true, thanks = item.thanks + 1)
                                } else {
                                    item
                                }
                            }
                    )
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(actionMessage = ErrorText.describe(error, "感谢失败")) }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    private fun requireOnce(): String? {
        val once = V2ex.client.profileStore.profile.value?.once
        if (once == null) {
            _uiState.update { it.copy(actionMessage = "请先登录") }
            return null
        }
        return once
    }

    /** 回复成功后重拉全部页（新回复在最后一页） */
    private suspend fun reloadAllReplies() {
        val allReplies = mutableListOf<Reply>()
        var topic: Topic? = null
        var page = 1
        var lastPage = 1
        while (page <= lastPage && page <= MAX_PAGES) {
            val detail = V2ex.topicRepository.detail(topicId, page)
            if (page == 1) topic = detail.topic
            lastPage = detail.lastPage
            allReplies += detail.topic.replies
            page++
        }
        _uiState.update {
            it.copy(
                topic = topic ?: it.topic,
                replies = allReplies,
                page = 1,
                lastPage = lastPage,
            )
        }
    }

    private companion object {
        /** 防御性上限：避免异常分页导致无限拉取 */
        const val MAX_PAGES = 30
    }
}
