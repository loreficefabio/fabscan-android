package it.lorefice.fabscan

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import it.lorefice.fabscan.android.Exporter
import it.lorefice.fabscan.android.Scanner
import it.lorefice.fabscan.core.Filter
import it.lorefice.fabscan.core.IdCardSize
import it.lorefice.fabscan.core.IdCardType
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import it.lorefice.fabscan.ui.ArchiveScreen
import it.lorefice.fabscan.ui.DocumentScreen
import it.lorefice.fabscan.ui.FabScanTheme
import it.lorefice.fabscan.ui.IdCardBackDialog
import it.lorefice.fabscan.ui.IdCardSetupDialog
import it.lorefice.fabscan.ui.PasswordDialog
import it.lorefice.fabscan.ui.SettingsScreen
import it.lorefice.fabscan.ui.ToolHostScreen
import it.lorefice.fabscan.ui.ToolsScreen
import it.lorefice.fabscan.ui.importPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

private val slideSpec = tween<IntOffset>(350, easing = FastOutSlowInEasing)
private val fadeSpec = tween<Float>(350, easing = FastOutSlowInEasing)

private fun isDocumentRoute(route: String?): Boolean = route?.startsWith("document/") == true

class MainActivity : ComponentActivity() {
    internal val pendingShare = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureShare(intent)
        setContent {
            FabScanTheme {
                FabScanRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShare(intent)
    }

    private fun captureShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND || intent?.action == Intent.ACTION_SEND_MULTIPLE) {
            pendingShare.value = intent
            // Evita che la condivisione venga reimportata a ogni ricreazione dell'activity.
            setIntent(Intent())
        }
    }
}

private sealed interface ScanMode {
    data object New : ScanMode
    data class AddTo(val docId: String) : ScanMode
    data object Quick : ScanMode
    data object IdFront : ScanMode
    data object IdBack : ScanMode
}

/** Documento d'identità in corso: che tipo, che dimensione, se serve il retro e il fronte già scansionato. */
private data class IdPlan(val type: IdCardType, val size: IdCardSize, val withBack: Boolean, val front: File? = null)

@Composable
private fun FabScanRoot(viewModel: AppViewModel = viewModel()) {
    val activity = LocalContext.current as MainActivity
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scanner = remember { GmsDocumentScanning.getClient(Scanner.options()) }
    val idScanner = remember { GmsDocumentScanning.getClient(Scanner.singlePageOptions()) }

    var scanMode by remember { mutableStateOf<ScanMode>(ScanMode.New) }
    var saveTarget by remember { mutableStateOf<ScanDocument?>(null) }
    var idPlan by remember { mutableStateOf<IdPlan?>(null) }
    // null = finestra chiusa; false = documento d'identità, true = passaporto
    var idSetupPassport by remember { mutableStateOf<Boolean?>(null) }
    var showIdBackPrompt by remember { mutableStateOf(false) }
    val passwordPrompt by viewModel.passwordPrompt.collectAsStateWithLifecycle()

    fun cleanIncoming() {
        activity.lifecycleScope.launch(Dispatchers.IO) {
            File(activity.cacheDir, "incoming").deleteRecursively()
        }
    }

    fun share(doc: ScanDocument) {
        viewModel.buildShareFile(doc) { file ->
            activity.startActivity(Exporter.shareIntent(activity, file, doc.name))
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val data = result.data
        val mode = scanMode
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            // Scansione annullata a metà di un documento d'identità: si abbandona il fronte già fatto.
            if (mode == ScanMode.IdBack || mode == ScanMode.IdFront) {
                idPlan = null
                cleanIncoming()
            }
            return@rememberLauncherForActivityResult
        }
        activity.lifecycleScope.launch {
            try {
                val scanned = GmsDocumentScanningResult.fromActivityResultIntent(data) ?: return@launch
                val files = withContext(Dispatchers.IO) { Scanner.resultImages(activity, scanned) }
                if (files.isEmpty()) return@launch
                when (mode) {
                    ScanMode.New -> viewModel.createFromScan(files) { id ->
                        cleanIncoming()
                        navController.navigate("document/$id")
                    }
                    is ScanMode.AddTo -> viewModel.addPages(mode.docId, files) { cleanIncoming() }
                    ScanMode.Quick -> viewModel.createFromScan(files) { id ->
                        cleanIncoming()
                        navController.navigate("document/$id")
                        // Scansione rapida: il menu di condivisione si apre subito.
                        viewModel.documents.value.find { it.id == id }?.let(::share)
                    }
                    ScanMode.IdFront -> {
                        val plan = idPlan ?: return@launch
                        idPlan = plan.copy(front = files.first())
                        if (plan.withBack) {
                            showIdBackPrompt = true
                        } else {
                            viewModel.createIdCard(files.first(), null, plan.type, plan.size) { id ->
                                idPlan = null
                                cleanIncoming()
                                navController.navigate("document/$id")
                            }
                        }
                    }
                    ScanMode.IdBack -> {
                        val plan = idPlan ?: return@launch
                        val front = plan.front ?: return@launch
                        viewModel.createIdCard(front, files.first(), plan.type, plan.size) { id ->
                            idPlan = null
                            cleanIncoming()
                            navController.navigate("document/$id")
                        }
                    }
                }
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Scanner non disponibile: riprova tra poco")
            }
        }
    }

    fun startScan(mode: ScanMode) {
        scanMode = mode
        val client = if (mode == ScanMode.IdFront || mode == ScanMode.IdBack) idScanner else scanner
        activity.lifecycleScope.launch {
            try {
                val sender = client.getStartScanIntent(activity).await()
                scanLauncher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Scanner non disponibile: riprova tra poco")
            }
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(50)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        activity.lifecycleScope.launch {
            try {
                val files = importPhotos(activity, uris)
                if (files.isEmpty()) {
                    snackbarHostState.showSnackbar("Impossibile importare le immagini")
                    return@launch
                }
                viewModel.createFromScan(files) { id ->
                    viewModel.documents.value.find { it.id == id }?.let { doc ->
                        viewModel.update(doc.copy(filter = Filter.ORIGINAL))
                    }
                    cleanIncoming()
                    navController.navigate("document/$id")
                }
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Operazione non riuscita: ${e.message ?: "errore sconosciuto"}")
            }
        }
    }

    fun startPhotoImport() {
        photoLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPdf(uri) { id ->
                cleanIncoming()
                navController.navigate("document/$id")
            }
        }
    }

    fun startPdfImport() {
        pdfLauncher.launch(arrayOf("application/pdf"))
    }

    val sharedIntent = activity.pendingShare.value
    LaunchedEffect(sharedIntent) {
        val intent = sharedIntent ?: return@LaunchedEffect
        activity.pendingShare.value = null
        val uris = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        if (uris.isEmpty()) return@LaunchedEffect
        val pdfs = mutableListOf<Uri>()
        val images = mutableListOf<Uri>()
        uris.forEach { uri ->
            val type = activity.contentResolver.getType(uri)
            when {
                type == "application/pdf" -> pdfs.add(uri)
                type?.startsWith("image/") == true -> images.add(uri)
            }
        }

        fun importSharedPdfs(remaining: List<Uri>, openFirst: Boolean) {
            val uri = remaining.firstOrNull() ?: return
            viewModel.importPdf(uri) { id ->
                cleanIncoming()
                if (openFirst) navController.navigate("document/$id")
                importSharedPdfs(remaining.drop(1), false)
            }
        }

        if (images.isNotEmpty()) {
            try {
                val files = importPhotos(activity, images)
                if (files.isEmpty()) {
                    snackbarHostState.showSnackbar("Impossibile importare le immagini")
                    importSharedPdfs(pdfs, true)
                } else {
                    viewModel.createFromScan(files) { id ->
                        viewModel.documents.value.find { it.id == id }?.let { doc ->
                            viewModel.update(doc.copy(filter = Filter.ORIGINAL))
                        }
                        cleanIncoming()
                        navController.navigate("document/$id")
                        importSharedPdfs(pdfs, false)
                    }
                }
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Operazione non riuscita: ${e.message ?: "errore sconosciuto"}")
                importSharedPdfs(pdfs, true)
            }
        } else {
            importSharedPdfs(pdfs, true)
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        val doc = saveTarget
        if (result.resultCode == Activity.RESULT_OK && uri != null && doc != null) {
            viewModel.buildPdfTo(doc, uri)
        }
    }

    fun save(doc: ScanDocument) {
        saveTarget = doc
        saveLauncher.launch(
            Exporter.createDocumentIntent(Exporter.pdfFileName(doc.name), viewModel.lastFolder())
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
    }
    LaunchedEffect(viewModel) {
        viewModel.undoEvents.collect { event ->
            val answer = snackbarHostState.showSnackbar(
                message = event.text,
                actionLabel = "Annulla",
                duration = SnackbarDuration.Long,
            )
            if (answer == SnackbarResult.ActionPerformed) viewModel.restore(event.docId)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute == "documents" || currentRoute == "tools"

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            if (showBottomBar) {
                FabScanBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        if (route != currentRoute) {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        NavHost(
            navController = navController,
            startDestination = "documents",
            modifier = Modifier.fillMaxSize().widthIn(max = 900.dp),
        ) {
            composable(
                "documents",
                enterTransition = {
                    slideInHorizontally(slideSpec) { -it / 6 } + fadeIn(fadeSpec)
                },
                exitTransition = {
                    if (isDocumentRoute(targetState.destination.route)) {
                        slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(fadeSpec)
                    } else {
                        slideOutHorizontally(slideSpec) { -it / 6 } + fadeOut(fadeSpec)
                    }
                },
                popEnterTransition = {
                    if (isDocumentRoute(initialState.destination.route)) {
                        slideInHorizontally(slideSpec) { -it / 3 } + fadeIn(fadeSpec)
                    } else {
                        slideInHorizontally(slideSpec) { -it / 6 } + fadeIn(fadeSpec)
                    }
                },
                popExitTransition = {
                    slideOutHorizontally(slideSpec) { it / 6 } + fadeOut(fadeSpec)
                },
            ) {
                ArchiveScreen(
                    viewModel = viewModel,
                    onOpen = { id -> navController.navigate("document/$id") },
                    onScan = { startScan(ScanMode.New) },
                    onQuickScan = { startScan(ScanMode.Quick) },
                    onIdCard = { idSetupPassport = false },
                    onPassport = { idSetupPassport = true },
                    onImagesToPdf = ::startPhotoImport,
                    onShare = ::share,
                    onSave = ::save,
                    onSettings = { navController.navigate("settings") },
                )
            }
            composable(
                "tools",
                enterTransition = {
                    slideInHorizontally(slideSpec) { it / 6 } + fadeIn(fadeSpec)
                },
                exitTransition = {
                    if (isDocumentRoute(targetState.destination.route)) {
                        slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(fadeSpec)
                    } else {
                        slideOutHorizontally(slideSpec) { it / 6 } + fadeOut(fadeSpec)
                    }
                },
                popEnterTransition = {
                    if (isDocumentRoute(initialState.destination.route)) {
                        slideInHorizontally(slideSpec) { -it / 3 } + fadeIn(fadeSpec)
                    } else {
                        slideInHorizontally(slideSpec) { -it / 6 } + fadeIn(fadeSpec)
                    }
                },
                popExitTransition = {
                    slideOutHorizontally(slideSpec) { it / 6 } + fadeOut(fadeSpec)
                },
            ) {
                ToolsScreen(
                    onScan = { startScan(ScanMode.New) },
                    onQuickScan = { startScan(ScanMode.Quick) },
                    onIdCard = { idSetupPassport = false },
                    onPassport = { idSetupPassport = true },
                    onImagesToPdf = ::startPhotoImport,
                    onImportPdf = ::startPdfImport,
                    onOpenTool = { id -> navController.navigate("tool/$id") },
                )
            }
            composable(
                "settings",
                enterTransition = { slideInHorizontally(slideSpec) { it } + fadeIn(fadeSpec) },
                exitTransition = { fadeOut(fadeSpec) },
                popEnterTransition = { fadeIn(fadeSpec) },
                popExitTransition = { slideOutHorizontally(slideSpec) { it } + fadeOut(fadeSpec) },
            ) {
                SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(
                "document/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
                enterTransition = {
                    slideInHorizontally(slideSpec) { it } + fadeIn(fadeSpec)
                },
                exitTransition = { fadeOut(fadeSpec) },
                popEnterTransition = { fadeIn(fadeSpec) },
                popExitTransition = {
                    slideOutHorizontally(slideSpec) { it } + fadeOut(fadeSpec)
                },
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                DocumentScreen(
                    viewModel = viewModel,
                    documentId = id,
                    onBack = { navController.popBackStack() },
                    onAddPages = { startScan(ScanMode.AddTo(id)) },
                    onShare = ::share,
                    onSave = ::save,
                    onTool = { toolId -> navController.navigate("tool/$toolId?docId=$id") },
                )
            }
            composable(
                "tool/{toolId}?docId={docId}",
                arguments = listOf(
                    navArgument("toolId") { type = NavType.StringType },
                    navArgument("docId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
                enterTransition = {
                    slideInHorizontally(slideSpec) { it } + fadeIn(fadeSpec)
                },
                exitTransition = { fadeOut(fadeSpec) },
                popEnterTransition = { fadeIn(fadeSpec) },
                popExitTransition = {
                    slideOutHorizontally(slideSpec) { it } + fadeOut(fadeSpec)
                },
            ) { entry ->
                ToolHostScreen(
                    viewModel = viewModel,
                    toolId = entry.arguments?.getString("toolId").orEmpty(),
                    docId = entry.arguments?.getString("docId"),
                    onBack = { navController.popBackStack() },
                    onOpenDocument = { id ->
                        navController.popBackStack()
                        navController.navigate("document/$id")
                    },
                    onOpenArchive = {
                        navController.popBackStack("documents", false)
                    },
                )
            }
        }
        }
    }

    idSetupPassport?.let { passport ->
        IdCardSetupDialog(
            passport = passport,
            onDismiss = { idSetupPassport = null },
            onStart = { type, size, withBack ->
                idSetupPassport = null
                idPlan = IdPlan(type, size, withBack)
                startScan(ScanMode.IdFront)
            },
        )
    }
    if (showIdBackPrompt) {
        IdCardBackDialog(
            onDismiss = {
                showIdBackPrompt = false
                idPlan = null
                cleanIncoming()
            },
            onContinue = {
                showIdBackPrompt = false
                startScan(ScanMode.IdBack)
            },
        )
    }
    passwordPrompt?.let { prompt ->
        PasswordDialog(
            name = prompt.name,
            wrong = prompt.wrong,
            onDismiss = viewModel::cancelPassword,
            onConfirm = viewModel::submitPassword,
        )
    }
}

@Composable
private fun FabScanBottomBar(currentRoute: String?, onNavigate: (String) -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            val itemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NavigationBarItem(
                selected = currentRoute == "documents",
                onClick = { onNavigate("documents") },
                modifier = Modifier.testTag("nav_documents"),
                icon = {
                    Icon(
                        if (currentRoute == "documents") Icons.Filled.Description else Icons.Outlined.Description,
                        contentDescription = null,
                    )
                },
                label = { Text("Documenti") },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = currentRoute == "tools",
                onClick = { onNavigate("tools") },
                modifier = Modifier.testTag("nav_tools"),
                icon = {
                    Icon(
                        if (currentRoute == "tools") Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                    )
                },
                label = { Text("Strumenti") },
                colors = itemColors,
            )
        }
    }
}
