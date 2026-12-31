package heizige.kk.khatkit.app.core.di

import heizige.kk.khatkit.app.core.data.ai.UsageRecorder
import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.db.dao.ConversationDAO
import heizige.kk.khatkit.app.core.data.db.dao.FolderDAO
import heizige.kk.khatkit.app.core.data.db.dao.GenMediaDAO
import heizige.kk.khatkit.app.core.data.db.dao.GroupRunDAO
import heizige.kk.khatkit.app.core.data.db.dao.ManagedFileDAO
import heizige.kk.khatkit.app.core.data.db.dao.MemoryChunkDAO
import heizige.kk.khatkit.app.core.data.db.dao.MemoryGraphDAO
import heizige.kk.khatkit.app.core.data.db.dao.MemorySpaceDAO
import heizige.kk.khatkit.app.core.data.db.dao.MessageNodeDAO
import heizige.kk.khatkit.app.core.data.db.dao.WorkspaceDAO
import heizige.kk.khatkit.app.core.data.db.fts.MessageFtsManager
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.files.SkillManager
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.FolderRepository
import heizige.kk.khatkit.app.core.data.repository.FilesRepository
import heizige.kk.khatkit.app.core.data.repository.GenMediaRepository
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.app.core.data.repository.MemoryExtractor
import heizige.kk.khatkit.app.core.data.repository.MemoryRepository
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.workspace.ProotShellRunner
import heizige.kk.khatkit.workspace.activeDnsServers
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceBindMount
import heizige.kk.khatkit.workspace.WorkspaceManager
import java.io.File

@Module
@InstallIn(SingletonComponent::class)
object RepositoryHiltModule {
    @Provides
    @Singleton
    fun provideConversationRepository(
        @ApplicationContext context: Context,
        conversationDAO: ConversationDAO,
        messageNodeDAO: MessageNodeDAO,
        database: AppDatabase,
        filesManager: FilesManager,
        messageFtsManager: MessageFtsManager,
        settings: dagger.Lazy<SettingsRepository>,
        codingRuns: dagger.Lazy<heizige.kk.khatkit.app.feature.chat.helper.CodingRunManager>,
        codingChanges: dagger.Lazy<heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository>,
        appScope: AppScope,
        drafts: heizige.kk.khatkit.app.core.data.files.ChatDraftRepository,
    ): ConversationRepository = ConversationRepository(
        conversationDAO,
        messageNodeDAO,
        database,
        filesManager,
        messageFtsManager,
        forgetTeam = { chat ->
            codingRuns.get().deleteConversationHistory(chat.toString(), codingChanges.get())
            settings.get().update { current ->
                if (chat in current.conversationTeams) current.copy(conversationTeams = current.conversationTeams - chat) else current
            }
        },
        appScope = appScope,
        discardLocalData = { chat ->
            try {
                drafts.discard(chat)
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal.discard(context.filesDir, chat)
                }
            }
        },
    )

    @Provides
    @Singleton
    fun provideFolderRepository(
        folderDAO: FolderDAO,
        conversationDAO: ConversationDAO,
    ): FolderRepository = FolderRepository(folderDAO, conversationDAO)

    /**
     * 群聊轮次运行记录（run token / 运行日志）。
     *
     * C1-R 的 `ChatManager` 需要它做「同一 conversationId + roundId 只允许一个运行实例」的
     * 抢占式幂等：`group_runs` 的复合主键 + `insert(ABORT)` 是权威判定，进程内状态只是缓存。
     * DAO 本身是 Room 生成的 stateless 代理，这里只补一个注入入口（`AppDatabase` 已有
     * `abstract fun groupRunDao()`，无需改数据库定义）。
     */
    @Provides
    @Singleton
    fun provideGroupRunDAO(database: AppDatabase): GroupRunDAO = database.groupRunDao()

    @Provides
    @Singleton
    fun provideMemoryRepository(
        memorySpaceDAO: MemorySpaceDAO,
        memoryChunkDAO: MemoryChunkDAO,
        memoryGraphDAO: MemoryGraphDAO,
        database: AppDatabase,
    ): MemoryRepository = MemoryRepository(
        spaceDao = memorySpaceDAO,
        chunkDao = memoryChunkDAO,
        graphDao = memoryGraphDAO,
        database = database.openHelper.writableDatabase,
    )

    @Provides
    @Singleton
    fun provideMemoryExtractor(
        memoryRepository: MemoryRepository,
        providerManager: ProviderManager,
        usageRecorder: UsageRecorder,
    ): MemoryExtractor = MemoryExtractor(memoryRepository, providerManager, usageRecorder)

    @Provides
    @Singleton
    fun provideGenMediaRepository(genMediaDAO: GenMediaDAO): GenMediaRepository = GenMediaRepository(genMediaDAO)

    @Provides
    @Singleton
    fun provideFilesRepository(managedFileDAO: ManagedFileDAO): FilesRepository = FilesRepository(managedFileDAO)

    @Provides
    @Singleton
    fun provideWorkspaceManager(@ApplicationContext context: Context): WorkspaceManager = WorkspaceManager(
        baseDir = File(context.filesDir, "workspaces"),
        shellRunner = ProotShellRunner(
            nativeLibraryDir = File(context.applicationInfo.nativeLibraryDir),
            nameservers = { context.activeDnsServers() },
        ),
        // 同一份挂载表既用于 PRoot 的 -b 参数, 也用于文件工具的路径解析, 避免两处漂移
        bindMounts = listOf(
            WorkspaceBindMount(
                source = File(context.filesDir, FileFolders.SKILLS).apply { mkdirs() },
                target = "/skills",
            ),
            WorkspaceBindMount(
                source = File(context.filesDir, FileFolders.BUILTIN_SKILLS).apply { mkdirs() },
                target = "/builtin_skills",
            ),
            WorkspaceBindMount(
                source = File(context.filesDir, FileFolders.TOOL_OUTPUTS).apply { mkdirs() },
                target = "/tool_outputs",
            ),
            WorkspaceBindMount(
                source = File(context.filesDir, FileFolders.UPLOAD).apply { mkdirs() },
                target = "/upload",
            ),
        ),
    )

    @Provides
    @Singleton
    fun provideRootfsInstaller(workspaceManager: WorkspaceManager): RootfsInstaller = RootfsInstaller(workspaceManager)

    @Provides
    @Singleton
    fun provideWorkspaceRepository(
        workspaceDAO: WorkspaceDAO,
        workspaceManager: WorkspaceManager,
        rootfsInstaller: RootfsInstaller,
        settingsStore: SettingsRepository,
    ): WorkspaceRepository = WorkspaceRepository(workspaceDAO, workspaceManager, rootfsInstaller, settingsStore)

    @Provides
    @Singleton
    fun provideFilesManager(
        @ApplicationContext context: Context,
        filesRepository: FilesRepository,
        appScope: AppScope,
    ): FilesManager = FilesManager(context, filesRepository, appScope)

    @Provides
    @Singleton
    fun provideSkillManager(
        @ApplicationContext context: Context,
        settingsStore: SettingsRepository,
    ): SkillManager = SkillManager(context, settingsStore)
}
