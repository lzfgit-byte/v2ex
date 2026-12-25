package com.v2exnative.app.ui.more

import androidx.lifecycle.ViewModel
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Profile
import kotlinx.coroutines.flow.StateFlow

/** 更多页：低频功能入口列表；节点收藏项仅登录态可见（与收敛前瓦片可见性一致） */
class MoreViewModel : ViewModel() {

    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile
}