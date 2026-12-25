package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.BackgroundPhotoManager
import com.example.data.BackgroundPhotoState
import com.example.data.LocalSessionManager
import com.example.data.LocalVoterRepository
import com.example.data.VoterRepository
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.configureAppCheck
import com.example.firebase.performSignOut
import com.example.model.Voter
import com.example.ui.components.AppBackgroundContainer
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.VoterDetailSheet
import com.example.ui.components.VoterFormDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.PdfImportScreen
import com.example.ui.screens.SearchVotersScreen
import com.example.ui.screens.WardsAndFilesScreen
import com.example.ui.theme.VoterListTheme
import com.example.viewmodel.VoterViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run before setContent, ViewModels, or any Firebase operation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            VoterListTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent()
                }
            }
        }
    }
}

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    SEARCH(R.string.tab_search, Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
    IMPORT(R.string.tab_import, Icons.Filled.PictureAsPdf, Icons.Outlined.PictureAsPdf, "nav_import"),
    FILES(R.string.tab_files, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files")
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val backgroundManager = remember(context) { BackgroundPhotoManager(context.applicationContext) }
    val backgroundState by backgroundManager.state.collectAsStateWithLifecycle()
    val localSessionManager = remember(context) { LocalSessionManager(context.applicationContext) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isLocalMode by remember { mutableStateOf(localSessionManager.isLocalModeEnabled()) }
    var localProfileName by remember { mutableStateOf(localSessionManager.getLocalProfileName()) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null && !isLocalMode) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {}
            )
        }
    }

    AppBackgroundContainer(backgroundState = backgroundState) {
        val signedInUser = currentUser
        when {
            signedInUser != null -> {
                val uid = signedInUser.uid
                key("google_$uid") {
                    val viewModel: VoterViewModel = viewModel(
                        key = "google_$uid",
                        factory = viewModelFactory {
                            initializer {
                                VoterViewModel(repository = VoterRepository(context.applicationContext))
                            }
                        }
                    )
                    AuthenticatedAppShell(
                        userEmail = signedInUser.email.orEmpty(),
                        userDisplayName = signedInUser.displayName.orEmpty(),
                        isLocalMode = false,
                        viewModel = viewModel,
                        backgroundState = backgroundState,
                        backgroundManager = backgroundManager,
                        onSignOut = {
                            performSignOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = { currentUser = null }
                            )
                        }
                    )
                }
            }

            isLocalMode -> {
                key("local_device_mode") {
                    val viewModel: VoterViewModel = viewModel(
                        key = "local_device_mode",
                        factory = viewModelFactory {
                            initializer {
                                VoterViewModel(repository = LocalVoterRepository(context.applicationContext))
                            }
                        }
                    )
                    AuthenticatedAppShell(
                        userEmail = "",
                        userDisplayName = localProfileName,
                        isLocalMode = true,
                        viewModel = viewModel,
                        backgroundState = backgroundState,
                        backgroundManager = backgroundManager,
                        onSignOut = {
                            localSessionManager.disableLocalMode()
                            isLocalMode = false
                        }
                    )
                }
            }

            else -> {
                AuthScreen(
                    hasBackgroundPhoto = backgroundState.photoFile != null,
                    onAuthSuccess = {
                        localSessionManager.disableLocalMode()
                        isLocalMode = false
                        currentUser = Firebase.auth.currentUser
                    },
                    onContinueWithoutGmail = { chosenName ->
                        localSessionManager.enableLocalMode(chosenName)
                        localProfileName = chosenName
                        isLocalMode = true
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    userEmail: String,
    userDisplayName: String,
    isLocalMode: Boolean,
    viewModel: VoterViewModel,
    backgroundState: BackgroundPhotoState,
    backgroundManager: BackgroundPhotoManager,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val votersState by viewModel.votersState.collectAsStateWithLifecycle()
    val filteredVoters by viewModel.filteredVoters.collectAsStateWithLifecycle()
    val pdfImportsState by viewModel.pdfImportsState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchField by viewModel.searchField.collectAsStateWithLifecycle()
    val selectedWard by viewModel.selectedWard.collectAsStateWithLifecycle()
    val selectedGender by viewModel.selectedGender.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.SEARCH) }
    var selectedVoterForDetail by remember { mutableStateOf<Voter?>(null) }
    var editingVoter by remember { mutableStateOf<Voter?>(null) }
    var showManualAddDialog by remember { mutableStateOf(false) }
    var pendingDeleteVoter by remember { mutableStateOf<Voter?>(null) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    if (currentTab != AppTab.SEARCH) {
        BackHandler {
            currentTab = AppTab.SEARCH
        }
    }

    val copyVoterToClipboard: (Voter) -> Unit = { voter ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Voter Info", voter.toShareText()))
        scope.launch { snackbarHostState.showSnackbar("ভোটারের তথ্য কপি করা হয়েছে।") }
    }

    val shareText: (String) -> Unit = { text ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "শেয়ার করুন"))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        val navBarColor = if (backgroundState.photoFile != null) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
        } else {
            MaterialTheme.colorScheme.surface
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentTab == AppTab.SEARCH) {
                    ExtendedFloatingActionButton(
                        onClick = { showManualAddDialog = true },
                        icon = { Icon(Icons.Outlined.PersonAdd, contentDescription = stringResource(R.string.cd_add_voter)) },
                        text = { Text("ভোটার যোগ") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_voter")
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = navBarColor
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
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
                        containerColor = navBarColor,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        AppTab.SEARCH -> SearchVotersScreen(
                            votersState = votersState,
                            filteredVoters = filteredVoters,
                            stats = stats,
                            searchQuery = searchQuery,
                            searchField = searchField,
                            selectedWard = selectedWard,
                            selectedGender = selectedGender,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onSearchFieldChange = viewModel::updateSearchField,
                            onSelectedWardChange = viewModel::updateSelectedWard,
                            onSelectedGenderChange = viewModel::updateSelectedGender,
                            onClearFilters = viewModel::clearFilters,
                            onVoterClick = { selectedVoterForDetail = it },
                            onCopyVoter = copyVoterToClipboard,
                            onNavigateToImport = { currentTab = AppTab.IMPORT },
                            onOpenManualAdd = { showManualAddDialog = true }
                        )

                        AppTab.IMPORT -> PdfImportScreen(
                            importState = importState,
                            stats = stats,
                            onPdfSelected = { uri, gender -> viewModel.onPdfSelected(context, uri, gender) },
                            onUpdateReadyConfig = viewModel::updateReadyConfig,
                            onStartExtraction = { viewModel.startExtraction(context) },
                            onCancelExtraction = viewModel::cancelExtraction,
                            onUpdateReviewWard = viewModel::updateReviewWardName,
                            onUpdateExtractedVoter = viewModel::updateExtractedVoter,
                            onRemoveExtractedVoter = viewModel::removeExtractedVoter,
                            onSaveReviewedVoters = viewModel::saveReviewedVoters,
                            onResetImport = viewModel::resetImportState,
                            onOpenManualAdd = { showManualAddDialog = true },
                            onGoToSearch = { targetGender ->
                                viewModel.updateSelectedGender(targetGender)
                                viewModel.resetImportState()
                                currentTab = AppTab.SEARCH
                            }
                        )

                        AppTab.FILES -> WardsAndFilesScreen(
                            userEmail = userEmail,
                            userDisplayName = userDisplayName,
                            isLocalMode = isLocalMode,
                            stats = stats,
                            pdfImportsState = pdfImportsState,
                            backgroundState = backgroundState,
                            onSelectBackgroundPhoto = { uri ->
                                scope.launch {
                                    backgroundManager.saveBackgroundPhoto(uri).fold(
                                        onSuccess = {
                                            snackbarHostState.showSnackbar("ব্যাকগ্রাউন্ড ছবি সেট করা হয়েছে!")
                                        },
                                        onFailure = { e ->
                                            snackbarHostState.showSnackbar(
                                                e.localizedMessage ?: "ছবি সেভ করা যায়নি।"
                                            )
                                        }
                                    )
                                }
                            },
                            onBackgroundOpacityChange = backgroundManager::updateOverlayOpacity,
                            onBackgroundBlurChange = backgroundManager::updateBlurDp,
                            onClearBackgroundPhoto = {
                                backgroundManager.clearBackgroundPhoto()
                                scope.launch {
                                    snackbarHostState.showSnackbar("ব্যাকগ্রাউন্ড ছবি সরানো হয়েছে।")
                                }
                            },
                            onShareExport = {
                                val text = viewModel.buildWardExportText()
                                if (text.isNotBlank()) shareText(text)
                            },
                            onDeleteImport = viewModel::deletePdfImport,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }

    selectedVoterForDetail?.let { voter ->
        VoterDetailSheet(
            voter = voter,
            onDismiss = { selectedVoterForDetail = null },
            onCopy = { copyVoterToClipboard(it) },
            onShare = { shareText(it.toShareText()) },
            onEdit = {
                selectedVoterForDetail = null
                editingVoter = it
            },
            onDelete = {
                selectedVoterForDetail = null
                pendingDeleteVoter = it
            }
        )
    }

    if (showManualAddDialog) {
        VoterFormDialog(
            title = stringResource(R.string.manual_add),
            initialVoter = Voter(wardName = selectedWard.orEmpty()),
            onDismiss = { showManualAddDialog = false },
            onSave = { newVoter ->
                showManualAddDialog = false
                viewModel.addManualVoter(newVoter)
            }
        )
    }

    editingVoter?.let { voter ->
        VoterFormDialog(
            title = "ভোটারের তথ্য সম্পাদনা",
            initialVoter = voter,
            onDismiss = { editingVoter = null },
            onSave = { updated ->
                editingVoter = null
                viewModel.updateVoter(voter.id, updated)
            }
        )
    }

    pendingDeleteVoter?.let { voter ->
        ConfirmDeleteDialog(
            title = "ভোটার মুছে ফেলবেন?",
            message = "“${voter.name}” এর তথ্য স্থায়ীভাবে মুছে ফেলা হবে।",
            onDismiss = { pendingDeleteVoter = null },
            onConfirm = {
                pendingDeleteVoter = null
                viewModel.deleteVoter(voter.id)
            }
        )
    }
}
