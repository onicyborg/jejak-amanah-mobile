package id.jejakamanah.feature.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.jejakamanah.feature.area.AreasScreen
import id.jejakamanah.feature.bank.DepositDetailScreen
import id.jejakamanah.feature.bank.DepositScreen
import id.jejakamanah.feature.handover.GiveHandoverScreen
import id.jejakamanah.feature.handover.HandoverScreen
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.repository.SessionState
import id.jejakamanah.domain.model.Me
import id.jejakamanah.domain.model.Role
import id.jejakamanah.domain.model.UpdateStatus
import id.jejakamanah.domain.model.roleLabel
import id.jejakamanah.feature.account.AccountScreen
import id.jejakamanah.feature.auth.ChangePasswordScreen
import id.jejakamanah.feature.auth.LoginScreen
import id.jejakamanah.feature.auth.ModeCard
import id.jejakamanah.feature.auth.ModeSelectScreen
import id.jejakamanah.feature.auth.ModeViewModel
import id.jejakamanah.feature.box.BoxDetailScreen
import id.jejakamanah.feature.box.BoxFormScreen
import id.jejakamanah.feature.box.BoxListScreen
import id.jejakamanah.feature.home.AppViewModel
import id.jejakamanah.feature.home.HomeScreen
import id.jejakamanah.feature.map.MapScreen
import id.jejakamanah.feature.qr.ScanQrScreen
import id.jejakamanah.feature.sync.SyncQueueScreen
import id.jejakamanah.feature.box.StoredBoxScreen
import id.jejakamanah.feature.update.UpdateRequiredScreen
import id.jejakamanah.feature.auth.TotpSetupScreen
import id.jejakamanah.feature.batch.BatchDetailScreen
import id.jejakamanah.feature.batch.MyBatchesScreen
import id.jejakamanah.feature.cash.CashScreen
import id.jejakamanah.feature.cash.CountingScreen
import id.jejakamanah.feature.cash.WitnessScreen
import id.jejakamanah.feature.notification.NotificationsScreen
import id.jejakamanah.feature.trip.ActiveTripScreen
import id.jejakamanah.feature.trip.FinishTripScreen
import id.jejakamanah.feature.trip.StartTripScreen
import id.jejakamanah.feature.trip.TripConfirmScreen
import id.jejakamanah.feature.trip.TripsScreen
import kotlinx.coroutines.launch

/** Gerbang aplikasi: versi → sesi → ganti sandi → mode peran SA → menu sesuai peran. */
@Composable
fun JejakAmanahRoot(vm: AppViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val unsent by vm.unsent.collectAsStateWithLifecycle()
    val expired by vm.sessionExpired.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val openDownload = { version?.downloadUrl?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } ; Unit }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    LaunchedEffect(expired) { if (expired) vm.ackSessionExpired() }

    if (update == UpdateStatus.UPDATE_REQUIRED) {
        UpdateRequiredScreen(version?.downloadUrl, unsent, openDownload)
        return
    }
    val scope = rememberCoroutineScope()
    when (val s = state) {
        SessionState.Loading -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        SessionState.SignedOut -> LoginScreen()
        is SessionState.SignedIn -> {
            val logout: () -> Unit = { scope.launch { vm.session.logout() } }
            when {
                s.me.mustChangePassword -> ChangePasswordScreen(onLogout = logout)
                s.me.modeRequired || s.me.effectiveRole == null -> ModeSelectScreen(onLogout = logout)
                else -> MainApp(s.me, vm, logout, openDownload)
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainApp(me: Me, vm: AppViewModel, logout: () -> Unit, openDownload: () -> Unit, modeVm: ModeViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    val unsent by vm.unsent.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val unread by vm.unread.collectAsStateWithLifecycle()
    val switching by modeVm.loading.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var modeSheet by remember { mutableStateOf(false) }
    val treasurer = me.effectiveRole == Role.TREASURER
    val tabs = listOf(
        Tab("home", "Beranda", Icons.Outlined.Home),
        Tab("map", "Peta", Icons.Outlined.Map),
        if (treasurer) Tab("deposit", "Setoran", Icons.Outlined.AccountBalance) else Tab("trips", "Perjalanan", Icons.Outlined.DirectionsWalk),
        Tab("account", "Akun", Icons.Outlined.Person),
    )
    val switchMode: (Role) -> Unit = { target ->
        val previous = me.activeMode
        modeVm.choose(target) {
            nav.navigate("home") { popUpTo(0) }
            scope.launch {
                val r = snackbar.showSnackbar("Mode ${roleLabel(target)} aktif", actionLabel = "Urungkan", duration = SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed && previous != null) modeVm.choose(previous)
            }
        }
    }
    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (route in tabs.map { it.route }) {
                NavigationBar(containerColor = Color.White) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { nav.navigate(t.route) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true } },
                            icon = { Icon(t.icon, null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Navy800, selectedTextColor = Navy800, indicatorColor = Navy100, unselectedIconColor = Slate500, unselectedTextColor = Slate500),
                        )
                    }
                }
            }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { pad ->
        val manageAreas: (() -> Unit)? = if (me.can("area.manage")) ({ nav.navigate("areas") }) else null
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") {
                HomeScreen(
                    me = me, progress = progress, unsent = unsent, online = online, update = update,
                    onSwitchMode = { modeSheet = true },
                    onAdd = { nav.navigate("box/new") },
                    onList = { nav.navigate("boxes") },
                    onScan = { nav.navigate("scan") },
                    onQueue = { nav.navigate("queue") },
                    onUpdate = openDownload,
                    unread = unread,
                    onNotifications = { nav.navigate("notifications") },
                    onSetupTotp = { nav.navigate("totp") },
                    onBatches = { nav.navigate("batches") },
                    onGive = { nav.navigate("give") },
                    onDeposit = { nav.navigate("bank/new") },
                    onHandover = { nav.navigate("handover/$it") },
                    onTrip = { nav.navigate("trip/$it") },
                )
            }
            composable("map") { MapScreen(onOpen = { nav.navigate("box/$it") }, onList = { nav.navigate("boxes") }) }
            composable("trips") {
                TripsScreen(
                    onStart = { nav.navigate("trip/start") },
                    onOpenActive = { nav.navigate("trip/$it") },
                    onConfirm = { nav.navigate("trip/$it/confirm") },
                    onCash = { nav.navigate("cash") },
                    onBatches = { nav.navigate("batches") },
                )
            }
            // Bendahara: serah terima & setoran bank menyusul (Fase 2b); sementara tampilkan batch yang dipegang.
            composable("deposit") { MyBatchesScreen(onBack = null, onOpen = { nav.navigate("batch/$it") }) }
            composable("trip/start") {
                StartTripScreen(onClose = { nav.popBackStack() }, onStarted = { id -> nav.navigate("trip/$id") { popUpTo("trip/start") { inclusive = true } } })
            }
            composable("trip/{id}") { entry ->
                val scanned by entry.savedStateHandle.getStateFlow<String?>("scannedBox", null).collectAsStateWithLifecycle()
                ActiveTripScreen(
                    scannedBoxId = scanned,
                    onScanned = { entry.savedStateHandle["scannedBox"] = null },
                    onBack = { nav.popBackStack() },
                    onScan = { nav.navigate("trip/${entry.arguments?.getString("id")}/scan") },
                    onFinish = { nav.navigate("trip/${entry.arguments?.getString("id")}/finish") },
                    onCancelled = { nav.popBackStack() },
                )
            }
            composable("trip/{id}/scan") {
                ScanQrScreen(
                    onClose = { nav.popBackStack() },
                    onSearchByCode = { nav.popBackStack() },
                    onFound = { boxId ->
                        nav.previousBackStackEntry?.savedStateHandle?.set("scannedBox", boxId)
                        nav.popBackStack()
                    },
                )
            }
            composable("trip/{id}/finish") {
                FinishTripScreen(onBack = { nav.popBackStack() }, onDone = { nav.navigate("trips") { popUpTo("trips") { inclusive = true } } })
            }
            composable("trip/{id}/confirm") { TripConfirmScreen(onBack = { nav.popBackStack() }) }
            composable("cash") {
                CashScreen(onBack = { nav.popBackStack() }, onCount = { nav.navigate("counting") }, onTrip = { nav.navigate("trip/$it/confirm") })
            }
            composable("counting") {
                CountingScreen(
                    onClose = { nav.popBackStack() },
                    onBatch = { id -> nav.navigate("batch/$id") { popUpTo("counting") { inclusive = true } } },
                    onSetupTotp = { nav.navigate("totp") },
                )
            }
            composable("witness/{id}") { WitnessScreen(onClose = { nav.popBackStack() }, onBatch = { id -> nav.navigate("batch/$id") { popUpTo("witness/{id}") { inclusive = true } } }) }
            composable("batches") { MyBatchesScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("batch/$it") }) }
            composable("batch/{id}") {
                BatchDetailScreen(
                    onBack = { nav.popBackStack() },
                    onGive = { nav.navigate("give/$it") }, onDeposit = { nav.navigate("bank/new/$it") },
                    onHandover = { nav.navigate("handover/$it") }, onBankDeposit = { nav.navigate("deposit/$it") },
                )
            }
            val give: @Composable () -> Unit = {
                GiveHandoverScreen(
                    onClose = { nav.popBackStack() }, onSetupTotp = { nav.navigate("totp") },
                    onOpen = { id -> nav.navigate("handover/$id") { popUpTo("home") } },
                )
            }
            composable("give") { give() }
            composable("give/{batch}") { give() }
            composable("handover/{id}") {
                HandoverScreen(onBack = { nav.popBackStack() }, onBatch = { nav.navigate("batch/$it") }, onSetupTotp = { nav.navigate("totp") })
            }
            val deposit: @Composable () -> Unit = {
                DepositScreen(
                    onClose = { nav.popBackStack() }, onSetupTotp = { nav.navigate("totp") },
                    onOpen = { id -> nav.navigate("deposit/$id") { popUpTo("home") } },
                )
            }
            composable("bank/new") { deposit() }
            composable("bank/new/{batch}") { deposit() }
            composable("deposit/{id}") { DepositDetailScreen(onBack = { nav.popBackStack() }, onBatch = { nav.navigate("batch/$it") }) }
            composable("notifications") { NotificationsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) }) }
            composable("totp") { TotpSetupScreen(onDone = { nav.popBackStack() }) }
            composable("account") {
                AccountScreen(
                    me = me, unsent = unsent, switchingMode = switching, onSwitchMode = switchMode,
                    onChangePassword = { nav.navigate("password") }, onQueue = { nav.navigate("queue") }, onLogout = logout,
                    onAreas = if (me.can("area.manage")) ({ nav.navigate("areas") }) else null,
                )
            }
            composable("boxes") {
                BoxListScreen(
                    canCreate = me.can("box.create"), onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate("box/$it") }, onAdd = { nav.navigate("box/new") }, onScan = { nav.navigate("scan") },
                )
            }
            composable("box/new") {
                BoxFormScreen(
                    onClose = { nav.popBackStack() }, onSaved = { id -> nav.navigate("box/$id") { popUpTo("box/new") { inclusive = true } } }, onManageAreas = manageAreas,
                    onStored = { nav.navigate("box/stored") { popUpTo("box/new") { inclusive = true } } },
                )
            }
            composable("box/stored") { StoredBoxScreen(onClose = { nav.popBackStack() }, onSaved = { id -> nav.navigate("box/$id") { popUpTo("box/stored") { inclusive = true } } }) }
            // Pasang (kotak gudang) dan pindah (saat perjalanan): form kotak dengan mode lain (FR-BOX-017/019).
            for (mode in listOf("place", "move")) {
                composable("box/{id}/$mode", arguments = listOf(navArgument("mode") { defaultValue = mode })) {
                    BoxFormScreen(onClose = { nav.popBackStack() }, onSaved = { nav.popBackStack() }, onManageAreas = manageAreas)
                }
            }
            composable("box/{id}/edit") { BoxFormScreen(onClose = { nav.popBackStack() }, onSaved = { nav.popBackStack() }, onManageAreas = manageAreas) }
            composable("areas") { AreasScreen(onBack = { nav.popBackStack() }) }
            composable("box/{id}") {
                BoxDetailScreen(
                    canEdit = me.can("box.edit"), onBack = { nav.popBackStack() }, onEdit = { nav.navigate("box/$it/edit") },
                    canPlace = me.can("box.place"),
                    onPlace = { nav.navigate("box/$it/place") }, onMove = { nav.navigate("box/$it/move") },
                    // Buka perjalanan dengan kotak ini langsung siap dicatat (seperti hasil scan QR).
                    onRecordPickup = { tripId, boxId ->
                        nav.navigate("trip/$tripId")
                        nav.currentBackStackEntry?.savedStateHandle?.set("scannedBox", boxId)
                    },
                    onStartTrip = { nav.navigate("trip/start") },
                )
            }
            composable("scan") {
                ScanQrScreen(
                    onClose = { nav.popBackStack() },
                    onSearchByCode = { nav.navigate("boxes") { popUpTo("scan") { inclusive = true } } },
                    onFound = { id -> nav.navigate("box/$id") { popUpTo("scan") { inclusive = true } } },
                )
            }
            composable("queue") { SyncQueueScreen(onBack = { nav.popBackStack() }) }
            composable("password") { ChangePasswordScreen(onLogout = logout, onBack = { nav.popBackStack() }, firstTime = false) }
        }
    }
    if (modeSheet) {
        ModalBottomSheet(onDismissRequest = { modeSheet = false }, containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ganti peran", style = MaterialTheme.typography.titleLarge, color = Navy800)
                // FR-AUTH-019: ingatkan, tidak memblokir.
                if (unsent > 0) Banner("Masih ada $unsent data belum terkirim. Data itu tetap aman dan dikirim atas nama Anda.")
                ModeCard(Icons.Outlined.DirectionsWalk, "Tim lapangan", "Mendata kotak dan mengambil isinya", listOf("Peta & daftar kotak", "Tambah kotak"), me.activeMode == Role.FIELD_TEAM) {
                    modeSheet = false; if (me.activeMode != Role.FIELD_TEAM) switchMode(Role.FIELD_TEAM)
                }
                ModeCard(Icons.Outlined.AccountBalance, "Bendahara", "Menerima dana dan menyetor ke bank", listOf("Serah terima", "Setoran bank"), me.activeMode == Role.TREASURER) {
                    modeSheet = false; if (me.activeMode != Role.TREASURER) switchMode(Role.TREASURER)
                }
            }
        }
    }
}

@Composable
private fun ComingSoon(title: String, body: String) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar(title)
        EmptyState("Segera hadir", body)
    }
}

