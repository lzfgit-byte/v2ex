package com.v2exnative.app.ui.member

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Member
import com.v2exnative.core.model.MemberReplyItem
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 用户主页：对应 V2Fun 的 MemberDetailScreen + memberRouter */
class MemberViewModel(private val username: String) : ViewModel() {

    data class UiState(
        val member: Member? = null,
        val loading: Boolean = false,
        val error: String? = null,
        /** 0 = 主题，1 = 回复 */
        val selectedTab: Int = 0,
        val topics: List<Topic> = emptyList(),
        val topicsPage: Int = 0,
        val topicsLastPage: Int = 1,
        val topicsLoading: Boolean = false,
        val replies: List<MemberReplyItem> = emptyList(),
        val repliesPage: Int = 0,
        val repliesLastPage: Int = 1,
        val repliesLoading: Boolean = false,
        val repliesLoaded: Boolean = false,
        val actionMessage: String? = null,
        val working: Boolean = false,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** 是否显示关注/拉黑按钮：已登录且查看的不是自己 */
    val canOperate: Boolean
        get() {
            val currentMember = _uiState.value.member ?: return false
            val id = currentMember.id ?: return false
            val once = currentMember.once ?: return false
            val me = V2ex.client.profileStore.profile.value?.username
            return me != null && me != username
        }

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val member = V2ex.memberRepository.byUsername(username)
                val topics = V2ex.memberRepository.topics(username, 1)
                _uiState.update {
                    it.copy(
                        member = member,
                        loading = false,
                        topics = topics.list,
                        topicsPage = topics.page,
                        topicsLastPage = topics.lastPage,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
        if (index == 1 && !_uiState.value.repliesLoaded) {
            loadReplies(1)
        }
    }

    fun loadMoreTopics() {
        val state = _uiState.value
        if (state.topicsLoading || state.topicsPage <= 0 || state.topicsPage >= state.topicsLastPage) return
        loadTopics(state.topicsPage + 1)
    }

    private fun loadTopics(page: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(topicsLoading = true) }
            try {
                val data = V2ex.memberRepository.topics(username, page)
                _uiState.update { state ->
                    state.copy(
                        topics = (state.topics + data.list).distinctBy { it.id },
                        topicsPage = data.page,
                        topicsLastPage = data.lastPage,
                        topicsLoading = false,
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(topicsLoading = false) }
            }
        }
    }

    fun loadMoreReplies() {
        val state = _uiState.value
        if (state.repliesLoading || state.repliesPage <= 0 || state.repliesPage >= state.repliesLastPage) return
        loadReplies(state.repliesPage + 1)
    }

    private fun loadReplies(page: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(repliesLoading = true) }
            try {
                val data = V2ex.memberRepository.replies(username, page)
                _uiState.update { state ->
                    state.copy(
                        // 回复页随新回复下移，跨页边界会重复条目；条目无回复 id，用主题+时间组合键去重
                        replies = (state.replies + data.list).distinctBy { it.topicId to it.created },
                        repliesPage = data.page,
                        repliesLastPage = data.lastPage,
                        repliesLoading = false,
                        repliesLoaded = true,
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(repliesLoading = false) }
            }
        }
    }

    fun follow(unfollow: Boolean) = operate(unfollow, block = false)

    fun block(unblock: Boolean) = operate(unblock, block = true)

    private fun operate(undo: Boolean, block: Boolean) {
        val state = _uiState.value
        val member = state.member ?: return
        val id = member.id ?: return
        val once = member.once ?: return
        if (state.working) return

        viewModelScope.launch {
            _uiState.update { it.copy(working = true) }
            try {
                if (block) {
                    V2ex.memberRepository.block(id, once, unblock = undo)
                    _uiState.update {
                        it.copy(
                            member = it.member?.copy(blocked = !undo),
                            actionMessage = if (undo) "已取消拉黑" else "已拉黑",
                        )
                    }
                } else {
                    V2ex.memberRepository.follow(id, once, unfollow = undo)
                    _uiState.update {
                        it.copy(
                            member = it.member?.copy(followed = !undo),
                            actionMessage = if (undo) "已取消关注" else "已关注",
                        )
                    }
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(actionMessage = ErrorText.describe(error, "操作失败")) }
            }
            _uiState.update { it.copy(working = false) }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }
}
