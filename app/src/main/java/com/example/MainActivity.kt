package com.example

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.ui.theme.NexPalette
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.navigation.NexRoutes
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.ArtifactManagerScreen
import com.example.ui.screens.BuildCenterScreen
import com.example.ui.screens.BuildLogsScreen
import com.example.ui.screens.CodeEditorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GeminiConfigScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProjectManagerScreen
import com.example.ui.screens.RuntimeManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.ZipImporterScreen
import com.example.ui.theme.NexBuildTheme
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexCobaltDim
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexSurfaceBase
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.viewmodel.EditorAiViewModel
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#070B14")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#070B14"))
        )

        // STEP 2: Render NexBuild Compose Studio.
        setContent {
            NexBuildTheme {
                NexBuildApp()
            }
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryTabs = listOf(
    NavTab(NexRoutes.DASHBOARD, "Studio", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    NavTab(NexRoutes.PROJECTS, "Projects", Icons.Filled.Folder, Icons.Outlined.Folder),
    NavTab(NexRoutes.AI_CHAT, "AI Chat", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab(NexRoutes.BUILD_CENTER, "Build", Icons.Filled.Build, Icons.Outlined.Build),
    NavTab("more_hub", "Tools", Icons.Filled.GridView, Icons.Outlined.GridView)
)

@Composable
private fun NexBuildApp(
    studioVm: StudioViewModel = viewModel(),
    editorAiVm: EditorAiViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: NexRoutes.SPLASH

    val projects by studioVm.projects.collectAsStateWithLifecycle()
    val snapshots by studioVm.snapshots.collectAsStateWithLifecycle()
    val builds by studioVm.buildRecords.collectAsStateWithLifecycle()
    val artifacts by studioVm.artifacts.collectAsStateWithLifecycle()
    val components by studioVm.runtimeComponents.collectAsStateWithLifecycle()
    val settings by studioVm.settings.collectAsStateWithLifecycle()
    val activeProjectId by studioVm.activeProjectId.collectAsStateWithLifecycle()
    val telemetry by studioVm.telemetry.collectAsStateWithLifecycle()
    val importState by studioVm.importState.collectAsStateWithLifecycle()
    val buildLive by studioVm.buildLive.collectAsStateWithLifecycle()
    val signingProfiles by studioVm.signingProfiles.collectAsStateWithLifecycle()
    val activeSigningAlias by studioVm.activeSigningAlias.collectAsStateWithLifecycle()
    val toastMessage by studioVm.toastMessage.collectAsStateWithLifecycle()
    val runtimeBusy by studioVm.runtimeBusy.collectAsStateWithLifecycle()
    val cacheBytes by studioVm.cacheSizeBytes.collectAsStateWithLifecycle()

    val chatMessages by editorAiVm.chatMessages.collectAsStateWithLifecycle()
    val streamingChat by editorAiVm.streamingChatText.collectAsStateWithLifecycle()
    val chatError by editorAiVm.chatError.collectAsStateWithLifecycle()
    val aiAssistState by editorAiVm.aiAssistState.collectAsStateWithLifecycle()
    val repairState by editorAiVm.repairState.collectAsStateWithLifecycle()
    val editorState by editorAiVm.editorState.collectAsStateWithLifecycle()

    val activeProject = projects.firstOrNull { it.id == activeProjectId } ?: projects.firstOrNull()
    val snackbarHostState = remember { SnackbarHostState() }

    val hasApiKey by studioVm.hasApiKey.collectAsStateWithLifecycle()
    var keyPromptDismissed by rememberSaveable { mutableStateOf(false) }
    val activity = LocalContext.current as ComponentActivity

    LaunchedEffect(settings.themeId) {
        NexPalette.apply(settings.themeId)
        val bg = NexPalette.current.background.toArgb()
        val bars = if (NexPalette.current.isLight) SystemBarStyle.light(bg, bg) else SystemBarStyle.dark(bg)
        activity.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }

    if (!hasApiKey && !keyPromptDismissed && currentRoute == NexRoutes.DASHBOARD) {
        var key by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { keyPromptDismissed = true },
            title = { Text("Gemini API key") },
            text = {
                OutlinedTextField(
                    value = key, onValueChange = { key = it }, singleLine = true,
                    label = { Text("Paste key from aistudio.google.com") },
                    visualTransformation = PasswordVisualTransformation()
                )
            },
            confirmButton = {
                TextButton(enabled = key.isNotBlank(), onClick = {
                    studioVm.saveApiKey(key)
                    keyPromptDismissed = true
                    navController.navigate(NexRoutes.RUNTIME_MANAGER)
                }) { Text("Save & set up SDK") }
            },
            dismissButton = { TextButton(onClick = { keyPromptDismissed = true }) { Text("Later") } }
        )
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            studioVm.clearToast()
        }
    }

    LaunchedEffect(activeProject?.id) {
        editorAiVm.setChatScope(activeProject?.id)
    }

    val showChrome = currentRoute !in setOf(NexRoutes.SPLASH, NexRoutes.ONBOARDING, NexRoutes.CODE_EDITOR)

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openProjectInEditor(projectId: String) {
        studioVm.selectProject(projectId)
        editorAiVm.openProjectInEditor(projectId)
        navController.navigate(NexRoutes.CODE_EDITOR) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NexObsidian)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val useRail = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showChrome && useRail) {
                NavigationRail(containerColor = NexSurfaceBase) {
                    primaryTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                Icon(
                                    if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = NexCobaltBright,
                                selectedTextColor = NexCobaltBright,
                                indicatorColor = NexCobaltDim,
                                unselectedIconColor = NexTextMuted,
                                unselectedTextColor = NexTextMuted
                            )
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = NexObsidian,
                contentColor = NexTextPrimary,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showChrome && !useRail) {
                        NavigationBar(
                            containerColor = NexSurfaceBase,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            primaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NexCobaltBright,
                                        selectedTextColor = NexCobaltBright,
                                        indicatorColor = NexCobaltDim,
                                        unselectedIconColor = NexTextMuted,
                                        unselectedTextColor = NexTextMuted
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = NexRoutes.SPLASH,
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                ) {
                    composable(NexRoutes.SPLASH) {
                        SplashScreen {
                            val next = if (settings.onboardingDone) NexRoutes.DASHBOARD else NexRoutes.ONBOARDING
                            navController.navigate(next) {
                                popUpTo(NexRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    }

                    composable(NexRoutes.ONBOARDING) {
                        OnboardingScreen {
                            studioVm.completeOnboarding()
                            navController.navigate(NexRoutes.DASHBOARD) {
                                popUpTo(NexRoutes.ONBOARDING) { inclusive = true }
                            }
                        }
                    }

                    composable(NexRoutes.DASHBOARD) {
                        DashboardScreen(
                            projects = projects,
                            builds = builds,
                            components = components,
                            telemetry = telemetry,
                            artifactCount = artifacts.size,
                            onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } },
                            onOpenProjectInEditor = ::openProjectInEditor
                        )
                    }

                    composable(NexRoutes.PROJECTS) {
                        ProjectManagerScreen(
                            projects = projects,
                            snapshots = snapshots,
                            onOpenInEditor = ::openProjectInEditor,
                            onImportZip = { navController.navigate(NexRoutes.ZIP_IMPORTER) },
                            onCreateTemplate = { name, pkg, kt, compose ->
                                studioVm.createTemplateProject(name, pkg, kt, compose) { id ->
                                    openProjectInEditor(id)
                                }
                            },
                            onRename = studioVm::renameProject,
                            onDuplicate = studioVm::duplicateProject,
                            onDelete = studioVm::deleteProject,
                            onCreateSnapshot = studioVm::createSnapshot,
                            onRestoreSnapshot = { snap -> studioVm.restoreSnapshot(snap, editorAiVm::reloadFromDisk) },
                            onExportZip = studioVm::exportProjectZip
                        )
                    }

                    composable(NexRoutes.ZIP_IMPORTER) {
                        ZipImporterScreen(
                            importState = importState,
                            onBack = { navController.popBackStack() },
                            onPickZip = studioVm::inspectZipUri,
                            onCommitImport = { preview ->
                                studioVm.commitZipImport(preview) { id -> openProjectInEditor(id) }
                            },
                            onReset = studioVm::resetImportState
                        )
                    }

                    composable(NexRoutes.AI_CHAT) {
                        var aiTab by rememberSaveable { mutableStateOf(0) }
                        androidx.compose.foundation.layout.Column {
                            androidx.compose.material3.TabRow(selectedTabIndex = aiTab) {
                                listOf("Chat", "Build with AI").forEachIndexed { index, title ->
                                    androidx.compose.material3.Tab(selected = aiTab == index, onClick = { aiTab = index }, text = { Text(title) })
                                }
                            }
                            if (aiTab == 1) {
                                com.example.ui.screens.BuildWithAiScreen(onProject = studioVm::selectProject)
                            } else {
                        AiChatScreen(
                            messages = chatMessages,
                            streamingText = streamingChat,
                            errorMessage = chatError,
                            activeProject = activeProject,
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onSend = { msg, img -> editorAiVm.sendChatMessage(msg, activeProject, settings, img) },
                            onClear = editorAiVm::clearChatHistory,
                            onDismissError = editorAiVm::clearChatError
                        )
                            }
                        }
                    }

                    composable(NexRoutes.CODE_EDITOR) {
                        CodeEditorScreen(
                            activeProject = activeProject,
                            editorState = editorState,
                            assistState = aiAssistState,
                            settings = settings,
                            onOpenProjects = { navController.navigate(NexRoutes.PROJECTS) },
                            onSelectTab = editorAiVm::openFileTab,
                            onCloseTab = editorAiVm::closeTab,
                            onContentChange = { editorAiVm.updateActiveTabContent(it, settings.autosaveEnabled) },
                            onSave = editorAiVm::saveActiveTab,
                            onUndo = editorAiVm::undoActiveTab,
                            onRedo = editorAiVm::redoActiveTab,
                            onCreateFile = editorAiVm::createNewFile,
                            onSearch = editorAiVm::runProjectSearch,
                            onReplaceAll = { find, rep ->
                                editorAiVm.replaceAcrossProject(find, rep) { count ->
                                    studioVm.postMessage("Replaced in $count file(s)")
                                }
                            },
                            onRunAiAction = { action -> editorAiVm.runCodeAssist(action, settings) },
                            onDismissAssist = editorAiVm::resetAiAssist,
                            onRunBuild = { navController.navigate(NexRoutes.BUILD_CENTER) }
                        )
                    }

                    composable(NexRoutes.BUILD_CENTER) {
                        BuildCenterScreen(
                            activeProject = activeProject,
                            components = components,
                            telemetry = telemetry,
                            buildLive = buildLive,
                            buildHistory = builds,
                            activeSigningAlias = activeSigningAlias,
                            latestApk = artifacts.filter { it.projectId == activeProject?.id && it.type.endsWith("_APK") }
                                .maxByOrNull { it.createdAt },
                            onStartBuild = studioVm::runBuild,
                            onCancelBuild = studioVm::cancelBuild,
                            onOpenLogs = { navController.navigate(NexRoutes.BUILD_LOGS) },
                            onOpenRuntime = { navController.navigate(NexRoutes.RUNTIME_MANAGER) },
                            onOpenProjects = { navController.navigate(NexRoutes.PROJECTS) },
                            onOpenSettings = { navController.navigate(NexRoutes.SETTINGS) }
                        )
                    }

                    composable(NexRoutes.BUILD_LOGS) {
                        BuildLogsScreen(
                            activeProject = activeProject,
                            logs = buildLive.logs,
                            repairState = repairState,
                            onBack = { navController.popBackStack() },
                            onDiagnoseWithAi = { proj, logList ->
                                editorAiVm.diagnoseLogsWithAi(proj, logList, settings)
                            },
                            onReadFileForDiff = editorAiVm::readFileForDiff,
                            onApplyPatches = { proj, patches ->
                                editorAiVm.applyApprovedPatches(proj, patches) { applied ->
                                    studioVm.postMessage("Snapshot saved & applied $applied patch(es)")
                                }
                            },
                            onDismissRepair = editorAiVm::resetRepairState
                        )
                    }

                    composable(NexRoutes.ARTIFACTS) {
                        ArtifactManagerScreen(
                            artifacts = artifacts,
                            onBack = { navController.popBackStack() },
                            onDelete = studioVm::deleteArtifact,
                            onMessage = studioVm::postMessage
                        )
                    }

                    composable(NexRoutes.RUNTIME_MANAGER) {
                        RuntimeManagerScreen(
                            telemetry = telemetry,
                            components = components,
                            busy = runtimeBusy,
                            cacheBytes = cacheBytes,
                            onBack = { navController.popBackStack() },
                            onRefresh = studioVm::refreshEnvironment,
                            onImportBundle = studioVm::importRuntimeBundle,
                            onClearCache = studioVm::clearAllCaches,
                            environment = studioVm.envState.collectAsStateWithLifecycle().value,
                            onInstallEnvironment = studioVm::installEnvironment
                        )
                    }

                    composable(NexRoutes.GEMINI_CONFIG) {
                        GeminiConfigScreen(
                            settings = settings,
                            hasApiKey = hasApiKey,
                            speedResult = studioVm.speedResult.collectAsStateWithLifecycle().value,
                            onSaveKey = studioVm::saveApiKey,
                            onSpeedTest = studioVm::pickFastestModel,
                            onUpdateSettings = studioVm::updateSettings,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NexRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            signingProfiles = signingProfiles,
                            activeAlias = activeSigningAlias,
                            cacheBytes = cacheBytes,
                            onUpdateSettings = studioVm::updateSettings,
                            onCreateProfile = studioVm::createSigningProfile,
                            onSelectProfile = studioVm::selectSigningProfile,
                            onDeleteProfile = studioVm::deleteSigningProfile,
                            onClearCache = studioVm::clearAllCaches,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable("more_hub") {
                        MoreHubScreen(onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } })
                    }
                }
            }
        }
    }
}
