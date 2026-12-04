package com.example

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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.CloudRepository
import com.example.data.ThemePreferences
import com.example.data.model.CloudNote
import com.example.data.model.CloudTask
import com.example.data.model.VaultItem
import com.example.ui.CloudWorkspaceViewModel
import com.example.ui.screens.AccountCloudSheet
import com.example.ui.screens.CloudDashboardScreen
import com.example.ui.screens.NoteEditorSheet
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.TaskEditorSheet
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.VaultDevicesScreen
import com.example.ui.screens.VaultEditorSheet
import com.example.ui.theme.CloudDroidTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val themePreferences = ThemePreferences(applicationContext)

        setContent {
            val isDarkTheme by themePreferences.isDarkTheme.collectAsStateWithLifecycle(initialValue = true)
            val scope = rememberCoroutineScope()

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                CloudDroidTheme(darkTheme = isDarkTheme) {
                    AppNavigation(
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = { enabled ->
                            scope.launch { themePreferences.setDarkTheme(enabled) }
                        }
                    )
                }
            }
        }
    }
}

private data class CloudTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val cloudTabs = listOf(
    CloudTab(R.string.nav_cloud, Icons.Rounded.Cloud, Icons.Outlined.Cloud, "tab_cloud"),
    CloudTab(R.string.nav_notes, Icons.Rounded.Description, Icons.Outlined.Description, "tab_notes"),
    CloudTab(R.string.nav_tasks, Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt, "tab_tasks"),
    CloudTab(R.string.nav_vault, Icons.Rounded.FolderSpecial, Icons.Outlined.FolderSpecial, "tab_vault")
)

@Composable
fun AppNavigation(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            CloudWorkspaceShell(
                currentUser = user,
                isDarkTheme = isDarkTheme,
                onToggleDarkTheme = onToggleDarkTheme
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudWorkspaceShell(
    currentUser: FirebaseUser,
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    val uid = currentUser.uid
    val viewModel: CloudWorkspaceViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CloudWorkspaceViewModel(CloudRepository(db), uid)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val isSyncingDevice by viewModel.isSyncingDevice.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNoteSheet by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<CloudNote?>(null) }
    var showTaskSheet by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<CloudTask?>(null) }
    var showVaultSheet by remember { mutableStateOf(false) }
    var editingVaultItem by remember { mutableStateOf<VaultItem?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Text(
                            text = when (selectedTab) {
                                0 -> stringResource(R.string.app_name)
                                1 -> stringResource(R.string.nav_notes)
                                2 -> stringResource(R.string.nav_tasks)
                                else -> stringResource(R.string.nav_vault)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { showAccountSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("account_sheet_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = "إعدادات الحساب والسحابة",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        cloudTabs.forEachIndexed { index, tab ->
                            val selected = selectedTab == index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (selectedTab in 1..3) {
                    FloatingActionButton(
                        onClick = {
                            when (selectedTab) {
                                1 -> {
                                    editingNote = null
                                    showNoteSheet = true
                                }
                                2 -> {
                                    editingTask = null
                                    showTaskSheet = true
                                }
                                3 -> {
                                    editingVaultItem = null
                                    showVaultSheet = true
                                }
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("main_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "إضافة جديدة"
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        cloudTabs.forEachIndexed { index, tab ->
                            val selected = selectedTab == index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        0 -> CloudDashboardScreen(
                            userDisplayName = currentUser.displayName.orEmpty(),
                            notesState = notesState,
                            tasksState = tasksState,
                            vaultState = vaultState,
                            devicesState = devicesState,
                            isSyncingDevice = isSyncingDevice,
                            onNewNote = {
                                editingNote = null
                                showNoteSheet = true
                            },
                            onNewTask = {
                                editingTask = null
                                showTaskSheet = true
                            },
                            onNewVaultItem = {
                                editingVaultItem = null
                                showVaultSheet = true
                            },
                            onSyncDevice = { snapshot ->
                                viewModel.syncDeviceSnapshot(snapshot)
                            },
                            onOpenNote = { note ->
                                editingNote = note
                                showNoteSheet = true
                            },
                            onNavigateTab = { selectedTab = it }
                        )
                        1 -> NotesScreen(
                            notesState = notesState,
                            onCreateNote = {
                                editingNote = null
                                showNoteSheet = true
                            },
                            onEditNote = { note ->
                                editingNote = note
                                showNoteSheet = true
                            },
                            onTogglePin = { viewModel.toggleNotePinned(it) },
                            onDeleteNote = { viewModel.deleteNote(it) }
                        )
                        2 -> TasksScreen(
                            tasksState = tasksState,
                            onCreateTask = {
                                editingTask = null
                                showTaskSheet = true
                            },
                            onEditTask = { task ->
                                editingTask = task
                                showTaskSheet = true
                            },
                            onToggleCompleted = { viewModel.toggleTaskCompleted(it) },
                            onDeleteTask = { viewModel.deleteTask(it) }
                        )
                        else -> VaultDevicesScreen(
                            vaultState = vaultState,
                            devicesState = devicesState,
                            isSyncingDevice = isSyncingDevice,
                            onCreateVaultItem = {
                                editingVaultItem = null
                                showVaultSheet = true
                            },
                            onEditVaultItem = { item ->
                                editingVaultItem = item
                                showVaultSheet = true
                            },
                            onDeleteVaultItem = { viewModel.deleteVaultItem(it) },
                            onSyncCurrentDevice = { viewModel.syncDeviceSnapshot(it) },
                            onRemoveDevice = { viewModel.removeDevice(it) },
                            onCopiedMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showNoteSheet) {
        NoteEditorSheet(
            existingNote = editingNote,
            onDismiss = { showNoteSheet = false },
            onSave = { title, content, category, pinned ->
                viewModel.saveNote(editingNote, title, content, category, pinned) {
                    showNoteSheet = false
                }
            }
        )
    }

    if (showTaskSheet) {
        TaskEditorSheet(
            existingTask = editingTask,
            onDismiss = { showTaskSheet = false },
            onSave = { title, notes, priority, completed ->
                viewModel.saveTask(editingTask, title, notes, priority, completed) {
                    showTaskSheet = false
                }
            }
        )
    }

    if (showVaultSheet) {
        VaultEditorSheet(
            existingItem = editingVaultItem,
            onDismiss = { showVaultSheet = false },
            onSave = { label, value, kind ->
                viewModel.saveVaultItem(editingVaultItem, label, value, kind) {
                    showVaultSheet = false
                }
            }
        )
    }

    if (showAccountSheet) {
        AccountCloudSheet(
            displayName = currentUser.displayName.orEmpty(),
            email = currentUser.email.orEmpty(),
            uid = uid,
            isDarkTheme = isDarkTheme,
            onToggleDarkTheme = onToggleDarkTheme,
            onSignOut = {
                showAccountSheet = false
                signOut(credentialManager, scope)
            },
            onDismiss = { showAccountSheet = false }
        )
    }
}
