package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.data.net.AccountStore
import com.v2exnative.core.data.net.DomainStore
import com.v2exnative.core.data.net.ImgurUploadStore
import com.v2exnative.core.data.net.ProxyStore
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.repo.AuthRepository
import com.v2exnative.core.data.repo.BalanceRepository
import com.v2exnative.core.data.repo.MemberRepository
import com.v2exnative.core.data.repo.MyRepository
import com.v2exnative.core.data.repo.NodeRepository
import com.v2exnative.core.data.repo.NotesRepository
import com.v2exnative.core.data.repo.NotificationRepository
import com.v2exnative.core.data.repo.RankRepository
import com.v2exnative.core.data.repo.SearchRepository
import com.v2exnative.core.data.repo.TagRepository
import com.v2exnative.core.data.repo.TopicRepository

/**
 * 数据层服务定位器：Application 启动时 [init]，UI 层通过它访问各仓储。
 * （对应 V2Fun 的 `k` 路由表，只是 Android 侧没有 DI 框架，用轻量定位器。）
 */
object V2ex {

    @Volatile
    private var initialized = false

    lateinit var client: V2exClient
        private set
    lateinit var accountStore: AccountStore
        private set
    lateinit var proxyStore: ProxyStore
        private set
    lateinit var domainStore: DomainStore
        private set
    lateinit var blockStore: BlockStore
        private set
    lateinit var homeTabsStore: HomeTabsStore
        private set
    lateinit var recentTopicsStore: RecentTopicsStore
        private set
    lateinit var navNodesStore: NavNodesStore
    lateinit var imgurUploadStore: ImgurUploadStore
    lateinit var draftStore: DraftStore
    lateinit var checkinStore: CheckinStore
        private set
    lateinit var readingStore: ReadingStore
        private set
    lateinit var notesRepository: NotesRepository
        private set
    lateinit var tagRepository: TagRepository
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var topicRepository: TopicRepository
        private set
    lateinit var searchRepository: SearchRepository
        private set
    lateinit var nodeRepository: NodeRepository
        private set
    lateinit var myRepository: MyRepository
        private set
    lateinit var memberRepository: MemberRepository
        private set
    lateinit var notificationRepository: NotificationRepository
        private set
    lateinit var rankRepository: RankRepository
    lateinit var balanceRepository: BalanceRepository
        private set

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appContext = context.applicationContext
            proxyStore = ProxyStore(appContext)
            domainStore = DomainStore(appContext)
        accountStore = AccountStore(appContext)
        blockStore = BlockStore(appContext)
        recentTopicsStore = RecentTopicsStore(appContext)
            navNodesStore = NavNodesStore(appContext)
            imgurUploadStore = ImgurUploadStore(appContext)
            draftStore = DraftStore(appContext)
            checkinStore = CheckinStore(appContext)
            readingStore = ReadingStore(appContext)
            client =
                V2exClient(
                    appContext,
                    proxyStore,
                    domainStore,
                    recentTopicsStore,
                    navNodesStore,
                    imgurUploadStore,
            checkinStore,
        )
        // 板块存储依赖客户端做记事本同步（构造序在 client 之后）
        homeTabsStore = HomeTabsStore(appContext, client)
        authRepository = AuthRepository(client, checkinStore, accountStore)
            searchRepository = SearchRepository(client)
            nodeRepository = NodeRepository(client)
            topicRepository = TopicRepository(client, nodeRepository)
            myRepository = MyRepository(client, nodeRepository)
            memberRepository = MemberRepository(client)
            notificationRepository = NotificationRepository(client)
            rankRepository = RankRepository(client)
            balanceRepository = BalanceRepository(client)
            notesRepository = NotesRepository(client)
            tagRepository = TagRepository(client)
            // 草稿 ↔ 记事本同步：保存防抖上行、删除即时上行
            draftStore.attachSync(
                upsert = { draft -> notesRepository.upsertDraftNote(draft) },
                remove = { id -> notesRepository.removeDraftNote(id) },
            )
            initialized = true
        }
    }
}
