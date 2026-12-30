package com.univid.app.ui

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.univid.app.R
import kotlinx.coroutines.launch
import com.univid.app.domain.DownloadStatus
import com.univid.app.domain.MediaInfo
import com.univid.app.download.DownloadService
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

@Composable
fun UnividApp(sharedUrl: String?, vm: HomeViewModel = koinViewModel()) {
    var splash by rememberSaveable { mutableStateOf(true) }
    var downloadsTab by rememberSaveable { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    // The menu is a drawer: it follows the finger both when opening and closing
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun openMenu() { scope.launch { drawer.open() } }
    fun closeMenu() { scope.launch { drawer.close() } }
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { delay(1200); splash = false }
    // Remember what is downloading, for the Downloads page
    var active by remember { mutableStateOf<MediaInfo?>(null) }
    var activeAudio by remember { mutableStateOf(false) }
    LaunchedEffect(state.download is DownloadStatus.Running) {
        if (state.download is DownloadStatus.Running && state.info != null) {
            active = state.info
            activeAudio = state.audioOnly
        }
    }
    LaunchedEffect(sharedUrl) {
        sharedUrl?.let {
            guide = false
            settings = false
            drawer.close()
            vm.onUrl(it)
        }
    }

    if (splash) {
        SplashScreen()
        return
    }
    BackHandler(state.open || downloadsTab || guide) {
        if (downloadsTab) downloadsTab = false else if (guide) guide = false else vm.back()
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        // Swipe left to right on the home page to open. Swipe back to close
        gesturesEnabled = drawer.isOpen || (!downloadsTab && !guide && !settings && !state.open),
        drawerContent = {
            fun go(downloads: Boolean, howTo: Boolean) {
                closeMenu()
                downloadsTab = downloads
                guide = howTo
                if (!downloads && !howTo && state.open) vm.back()
            }
            MenuScreen(
                onClose = { closeMenu() },
                onHome = { go(false, false) },
                onDownloads = { go(true, false) },
                onGuide = { go(false, true) },
                // The menu stays open underneath, so Back returns to it
                onSettings = { settings = true }
            )
        }
    ) {
        CompositionLocalProvider(LocalOpenSettings provides { settings = true }) {
            Column(Modifier.fillMaxSize().background(Background).statusBarsPadding()) {
                val page = when {
                    downloadsTab -> 3
                    guide -> 4
                    !state.open -> 0
                    state.info == null -> 1
                    else -> 2
                }
                AnimatedContent(
                    targetState = page to state.info,
                    modifier = Modifier.weight(1f),
                    contentKey = { it.first },
                    transitionSpec = {
                        val direction = if (targetState.first > initialState.first) 1 else -1
                        (slideInHorizontally(tween(340)) { direction * it / 4 } + fadeIn(tween(340))) togetherWith
                                (slideOutHorizontally(tween(340)) { -direction * it / 4 } + fadeOut(tween(200)))
                    },
                    label = "page"
                ) { (target, info) ->
                    when {
                        target == 3 -> LibraryScreen(state.history, state.download, active, activeAudio, vm::pause, vm::cancel) { openMenu() }
                        target == 1 -> LoadingScreen(
                            if (state.mode == Mode.CAPTURE) "Capture" else if (state.audioOnly) "Download Audio" else "Download Video",
                            vm::back
                        )
                        target == 2 && info != null ->
                            if (state.mode == Mode.PLAYLIST) PlaylistScreen(info, state, vm)
                            else if (state.mode == Mode.CAPTURE) CaptureScreen(info, state, vm)
                            else DownloadScreen(info, state, vm)
                        target == 4 -> HowToScreen { guide = false }
                        else -> HomeScreen(state, vm, onMenu = { openMenu() }) { guide = true }
                    }
                }
                StatusRow(state.download, page == 2 || page == 3, vm::cancel)
                Row(
                    Modifier.fillMaxWidth()
                        .background(BarColor, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                        .navigationBarsPadding().height(80.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Tab("HOME", R.drawable.ic_home, page == 0) {
                        downloadsTab = false
                        guide = false
                        if (state.open) vm.back()
                    }
                    Tab("DOWNLOADS", R.drawable.ic_download, page == 3) {
                        guide = false
                        downloadsTab = true
                    }
                }
            }
        }
    }
    // One popup for every error: search and input errors first, then failed downloads
    val error = state.error
    val download = state.download
    if (error != null) {
        ErrorPopup(
            error,
            onClose = vm::dismissError,
            // Only a failed search can be retried from here
            onRetry = if (error in Messages.all) null else vm::search
        )
    } else if (download is DownloadStatus.Failed) {
        ErrorPopup(download.message, onClose = vm::dismissDownloadError)
    }
    // Registered after the page, so Back closes the menu first
    BackHandler(drawer.isOpen) { closeMenu() }
    // Drawn last, so it covers the page, the bottom bar and the menu
    SlidingPanel(settings, onClose = { settings = false }) {
        SettingsScreen(state.download is DownloadStatus.Running) { settings = false }
    }
}

@Composable
private fun Tab(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.size(110.dp, 80.dp)
            .drawBehind {
                if (selected) {
                    // A faint, angled cone of light under the line (UNIVID 2)
                    val middle = size.width / 2
                    val bottom = size.height * 0.75f
                    val light = Brush.verticalGradient(
                        listOf(Color(0x0AFFFFFF), Color.Transparent), startY = 0f, endY = bottom
                    )
                    // Three close layers: straight angled sides with slightly soft edges
                    repeat(3) { layer ->
                        val top = (30 + layer * 2).dp.toPx()
                        val wide = (40 + layer * 3).dp.toPx()
                        val cone = Path().apply {
                            moveTo(middle - top, 0f)
                            lineTo(middle + top, 0f)
                            lineTo(middle + wide, bottom)
                            lineTo(middle - wide, bottom)
                            close()
                        }
                        drawPath(cone, light)
                    }
                }
            }
            // No ripple, so no dark box flashes on tap
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(73.dp, 2.dp).background(if (selected) Color.White else Color.Transparent))
        Spacer(Modifier.height(16.dp))
        Icon(painterResource(icon), null, Modifier.size(28.dp), tint = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun StatusRow(status: DownloadStatus, onDownloadPage: Boolean, cancel: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(status) {
        if (status is DownloadStatus.Done) Toast.makeText(context, "Saved to Download/UNIVID", Toast.LENGTH_SHORT).show()
    }
    when (status) {
        // The download page has its own card, so these rows are only for other pages
        is DownloadStatus.Running -> if (!onDownloadPage) {
            val progress by animateFloatAsState(status.progress, tween(400), label = "progress")
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f), color = Purple)
                TextButton(onClick = cancel) { Text("Cancel") }
            }
        }
        is DownloadStatus.Paused -> if (!onDownloadPage) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Download paused", Modifier.weight(1f), color = Color.White)
                TextButton(onClick = { DownloadService.start(context, status.request) }) { Text("Resume") }
                TextButton(onClick = cancel) { Text("Cancel") }
            }
        }
        else -> Unit
    }
}

@Composable
private fun LoadingScreen(title: String, back: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                Icon(painterResource(R.drawable.ic_back), "Back", Modifier.size(24.dp), tint = Color.White)
            }
            Text(title, color = Color.White, fontSize = 24.sp)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().elasticScroll(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(color = Purple)
            Spacer(Modifier.height(16.dp))
            Text("Getting details...", color = Color.White)
        }
    }
}