package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.safeFirebaseAuthOrNull
import com.example.auth.signOutUser
import com.example.data.AiStreamingService
import com.example.data.EndpointSettingsStore
import com.example.data.StudioRepository
import com.example.data.local.LingshuLocalDatabase
import com.example.data.local.LocalStudioRepository
import com.example.firebase.configureAppCheck
import com.example.model.PromptRoleType
import com.example.model.PromptTemplate
import com.example.model.StudioUiState
import com.example.ui.components.EndpointConfigSheet
import com.example.ui.components.ModelParameterSheet
import com.example.ui.components.PromptEditorSheet
import com.example.ui.components.QuickPromptPickerSheet
import com.example.ui.components.VariableFillerDialog
import com.example.ui.markdown.ReaderSamples
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MarkdownReaderScreen
import com.example.ui.screens.PlaygroundScreen
import com.example.ui.screens.PromptLibraryScreen
import com.example.ui.screens.SessionsScreen
import com.example.ui.theme.LingshuTheme
import com.example.viewmodel.StudioViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

private const val PREFS_STUDIO = "lingshu_studio_prefs"
private const val KEY_LOCAL_MODE = "use_local_mode"
private const val LOCAL_GUEST_UID = "local_guest"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            var darkTheme by rememberSaveable { mutableStateOf(true) }
            LingshuTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        darkTheme = darkTheme,
                        onToggleDarkTheme = { darkTheme = it }
                    )
                }
            }
        }
    }
}

private enum class StudioTab(
    val routeId: String,
    val labelZh: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    PLAYGROUND("playground", "调用台", Icons.Rounded.Terminal, Icons.Outlined.Terminal),
    READER("reader", "阅读器", Icons.Rounded.AutoStories, Icons.Outlined.AutoStories),
    PROMPTS("prompts", "提示词", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    SESSIONS("sessions", "会话", Icons.Rounded.History, Icons.Outlined.History)
}

@Composable
private fun AppNavigation(
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    auth: FirebaseAuth? = remember { safeFirebaseAuthOrNull() }
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(PREFS_STUDIO, Context.MODE_PRIVATE)
    }
    var preferLocalMode by rememberSaveable {
        mutableStateOf(prefs.getBoolean(KEY_LOCAL_MODE, false))
    }

    val authFlow = remember(auth) { auth?.authStateFlow() ?: flowOf(null) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val user = currentUser

    fun setLocalModePreference(enabled: Boolean) {
        preferLocalMode = enabled
        prefs.edit().putBoolean(KEY_LOCAL_MODE, enabled).apply()
    }

    when {
        user != null -> {
            // Authenticated Cloud Sync Mode (Firestore)
            key("cloud_${user.uid}") {
                LingshuStudioShell(
                    currentUser = user,
                    isLocalMode = false,
                    darkTheme = darkTheme,
                    onToggleDarkTheme = onToggleDarkTheme,
                    onClearLocalPreference = { setLocalModePreference(false) },
                    onEnterLocalMode = { setLocalModePreference(true) }
                )
            }
        }

        preferLocalMode -> {
            // No-Login Local Mode (Room SQLite, zero Firestore listeners/queries)
            key(LOCAL_GUEST_UID) {
                LingshuStudioShell(
                    currentUser = null,
                    isLocalMode = true,
                    darkTheme = darkTheme,
                    onToggleDarkTheme = onToggleDarkTheme,
                    onClearLocalPreference = { setLocalModePreference(false) },
                    onEnterLocalMode = { setLocalModePreference(true) }
                )
            }
        }

        else -> {
            AuthScreen(
                onAuthSuccess = { setLocalModePreference(false) },
                onContinueLocal = { setLocalModePreference(true) }
            )
        }
    }
}

@Composable
private fun LingshuStudioShell(
    currentUser: FirebaseUser?,
    isLocalMode: Boolean,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onClearLocalPreference: () -> Unit,
    onEnterLocalMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val sessionScopeKey = if (isLocalMode || currentUser == null) {
        LOCAL_GUEST_UID
    } else {
        "cloud_${currentUser.uid}"
    }
    val effectiveUserId = if (isLocalMode || currentUser == null) {
        LOCAL_GUEST_UID
    } else {
        currentUser.uid
    }

    val viewModel: StudioViewModel = viewModel(
        key = sessionScopeKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dataSource = if (isLocalMode || currentUser == null) {
                    val dao = LingshuLocalDatabase.getInstance(app).studioDao()
                    LocalStudioRepository(dao)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    StudioRepository(db)
                }
                StudioViewModel(
                    repository = dataSource,
                    aiService = AiStreamingService(),
                    endpointStore = EndpointSettingsStore(app),
                    currentUserId = effectiveUserId,
                    isLocalMode = isLocalMode || currentUser == null
                )
            }
        }
    )

    val playgroundState by viewModel.playgroundState.collectAsStateWithLifecycle()
    val endpointTestState by viewModel.endpointTestState.collectAsStateWithLifecycle()
    val promptsState by viewModel.promptsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val optimizerState by viewModel.optimizerState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(StudioTab.PLAYGROUND) }
    var showParameterSheet by remember { mutableStateOf(false) }
    var showEndpointSheet by remember { mutableStateOf(false) }
    var showQuickPromptPicker by remember { mutableStateOf(false) }
    var quickPickerFilterRole by remember { mutableStateOf<PromptRoleType?>(null) }

    var showPromptEditor by remember { mutableStateOf(false) }
    var editingPrompt by remember { mutableStateOf<PromptTemplate?>(null) }
    var editorInitialContent by remember { mutableStateOf("") }

    var pendingVariablePrompt by remember { mutableStateOf<PromptTemplate?>(null) }

    val defaultSample = remember { ReaderSamples.BUILT_IN_DOCS.first() }
    var readerTitle by rememberSaveable { mutableStateOf(defaultSample.title) }
    var readerContent by rememberSaveable { mutableStateOf(defaultSample.content) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(playgroundState.snackbarMessage) {
        val msg = playgroundState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentTab != StudioTab.PLAYGROUND) {
        currentTab = StudioTab.PLAYGROUND
    }

    fun handleUsePrompt(prompt: PromptTemplate) {
        val vars = prompt.extractVariables()
        if (vars.isNotEmpty()) {
            pendingVariablePrompt = prompt
        } else {
            viewModel.applyPromptToPlayground(prompt, prompt.content)
            currentTab = StudioTab.PLAYGROUND
        }
    }

    val allPrompts = (promptsState as? StudioUiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelZh
                                    )
                                },
                                label = { Text(tab.labelZh) },
                                modifier = Modifier.testTag("nav_tab_${tab.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelZh
                                    )
                                },
                                label = { Text(tab.labelZh) },
                                modifier = Modifier.testTag("nav_rail_${tab.routeId}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        StudioTab.PLAYGROUND -> {
                            PlaygroundScreen(
                                state = playgroundState,
                                messagesState = messagesState,
                                onInputChange = viewModel::updateInputText,
                                onAttachImage = viewModel::attachImage,
                                onSend = viewModel::sendCurrentMessage,
                                onStop = viewModel::stopStreaming,
                                onRegenerate = viewModel::regenerateLastResponse,
                                onNewSession = viewModel::startNewSession,
                                onOpenParameters = { showParameterSheet = true },
                                onOpenEndpointConfig = { showEndpointSheet = true },
                                onOpenQuickPrompts = {
                                    quickPickerFilterRole = null
                                    showQuickPromptPicker = true
                                },
                                onClearSystemPrompt = viewModel::clearSystemPrompt,
                                onSaveMessageAsPrompt = { content ->
                                    editingPrompt = null
                                    editorInitialContent = content
                                    showPromptEditor = true
                                },
                                onOpenInReader = { title, content ->
                                    readerTitle = title
                                    readerContent = content
                                    currentTab = StudioTab.READER
                                },
                                onCopyNotice = viewModel::postSnackbar,
                                onDismissError = viewModel::clearError
                            )
                        }

                        StudioTab.READER -> {
                            MarkdownReaderScreen(
                                documentTitle = readerTitle,
                                documentContent = readerContent,
                                onDocumentChange = { newTitle, newContent ->
                                    readerTitle = newTitle
                                    readerContent = newContent
                                },
                                onSendToPlayground = { promptText ->
                                    viewModel.updateInputText(promptText)
                                    currentTab = StudioTab.PLAYGROUND
                                    viewModel.postSnackbar("已将文档载入调用台输入框")
                                },
                                onNotice = viewModel::postSnackbar
                            )
                        }

                        StudioTab.PROMPTS -> {
                            PromptLibraryScreen(
                                promptsState = promptsState,
                                isLocalMode = isLocalMode || currentUser == null,
                                onUsePrompt = ::handleUsePrompt,
                                onCreatePrompt = {
                                    editingPrompt = null
                                    editorInitialContent = ""
                                    showPromptEditor = true
                                },
                                onEditPrompt = { prompt ->
                                    editingPrompt = prompt
                                    editorInitialContent = ""
                                    showPromptEditor = true
                                },
                                onDuplicatePrompt = viewModel::duplicatePrompt,
                                onTogglePin = viewModel::togglePromptPin,
                                onDeletePrompt = viewModel::deletePrompt,
                                onImportStarters = viewModel::importStarterPrompts
                            )
                        }

                        StudioTab.SESSIONS -> {
                            SessionsScreen(
                                currentUser = currentUser,
                                isLocalMode = isLocalMode || currentUser == null,
                                activeSessionId = playgroundState.activeSessionId,
                                endpoint = playgroundState.endpoint,
                                builtInModel = playgroundState.config.model,
                                sessionsState = sessionsState,
                                darkTheme = darkTheme,
                                onToggleDarkTheme = onToggleDarkTheme,
                                onOpenEndpointConfig = { showEndpointSheet = true },
                                onSelectSession = { session ->
                                    viewModel.openSession(session)
                                    currentTab = StudioTab.PLAYGROUND
                                },
                                onNewSession = {
                                    viewModel.startNewSession()
                                    currentTab = StudioTab.PLAYGROUND
                                },
                                onRenameOrPinSession = viewModel::renameOrPinSession,
                                onDeleteSession = viewModel::deleteSession,
                                onSignOut = {
                                    viewModel.stopStreaming()
                                    onClearLocalPreference()
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                onSwitchToLocalMode = {
                                    viewModel.stopStreaming()
                                    onEnterLocalMode()
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showParameterSheet) {
        ModelParameterSheet(
            config = playgroundState.config,
            endpoint = playgroundState.endpoint,
            onUpdateConfig = viewModel::updateModelConfig,
            onPickSystemPrompt = {
                quickPickerFilterRole = PromptRoleType.SYSTEM
                showQuickPromptPicker = true
            },
            onOpenEndpointConfig = { showEndpointSheet = true },
            onDismiss = { showParameterSheet = false }
        )
    }

    if (showEndpointSheet) {
        EndpointConfigSheet(
            currentConfig = playgroundState.endpoint,
            firebaseAvailable = playgroundState.firebaseAvailable,
            testState = endpointTestState,
            onTestConnection = viewModel::testEndpointConnection,
            onClearTestState = viewModel::clearEndpointTestState,
            onSave = viewModel::saveEndpointConfig,
            onDismiss = { showEndpointSheet = false }
        )
    }

    if (showQuickPromptPicker) {
        QuickPromptPickerSheet(
            prompts = allPrompts,
            filterRole = quickPickerFilterRole,
            onSelectPrompt = ::handleUsePrompt,
            onCreateNew = {
                editingPrompt = null
                editorInitialContent = ""
                showPromptEditor = true
            },
            onDismiss = { showQuickPromptPicker = false }
        )
    }

    if (showPromptEditor) {
        PromptEditorSheet(
            editingPrompt = editingPrompt,
            initialContent = editorInitialContent,
            isLocalMode = isLocalMode || currentUser == null,
            optimizerState = optimizerState,
            onOptimizePrompt = viewModel::optimizePrompt,
            onClearOptimizer = viewModel::clearOptimizerState,
            onSave = { id, title, content, description, category, roleType, tags, pinned ->
                viewModel.savePrompt(
                    promptId = id,
                    title = title,
                    content = content,
                    description = description,
                    category = category,
                    roleType = roleType,
                    tags = tags,
                    pinned = pinned,
                    onComplete = { ok ->
                        if (ok) {
                            showPromptEditor = false
                            editingPrompt = null
                            editorInitialContent = ""
                        }
                    }
                )
            },
            onDismiss = {
                showPromptEditor = false
                editingPrompt = null
                editorInitialContent = ""
            }
        )
    }

    pendingVariablePrompt?.let { prompt ->
        val vars = remember(prompt.content) { prompt.extractVariables() }
        VariableFillerDialog(
            prompt = prompt,
            variables = vars,
            onConfirm = { resolved ->
                viewModel.applyPromptToPlayground(prompt, resolved)
                pendingVariablePrompt = null
                currentTab = StudioTab.PLAYGROUND
            },
            onDismiss = { pendingVariablePrompt = null }
        )
    }
}
