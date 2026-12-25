package com.univid.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.univid.app.R
import com.univid.app.domain.DownloadStatus
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

@Composable
fun UnividApp(sharedUrl: String?, vm: HomeViewModel = koinViewModel()) {
    var splash by rememberSaveable { mutableStateOf(true) }
    var downloadsTab by rememberSaveable { mutableStateOf(false) }
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { delay(1200); splash = false }
    LaunchedEffect(sharedUrl) { sharedUrl?.let(vm::onUrl) }

    if (splash) {
        SplashScreen()
        return
    }
    BackHandler(state.info != null || downloadsTab) {
        if (downloadsTab) downloadsTab = false else vm.back()
    }
    Column(Modifier.fillMaxSize().background(Background).statusBarsPadding()) {
        Box(Modifier.weight(1f)) {
            val info = state.info
            when {
                downloadsTab -> DownloadsScreen(state.history)
                info != null -> DownloadScreen(info, state, vm)
                else -> HomeScreen(state, vm)
            }
        }
        StatusRow(state.download, vm::cancel)
        Row(
            Modifier.fillMaxWidth()
                .background(BarColor, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .navigationBarsPadding().height(80.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Tab("HOME", R.drawable.ic_home, !downloadsTab) { downloadsTab = false }
            Tab("DOWNLOADS", R.drawable.ic_download, downloadsTab) { downloadsTab = true }
        }
    }
}

@Composable
private fun Tab(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp, 2.dp).background(if (selected) Color.White else Color.Transparent))
        Spacer(Modifier.height(12.dp))
        Icon(painterResource(icon), null, Modifier.size(28.dp), tint = Color.White)
        Text(label, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun StatusRow(status: DownloadStatus, cancel: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(status) {
        if (status is DownloadStatus.Done) Toast.makeText(context, "Saved to Download/UNIVID", Toast.LENGTH_SHORT).show()
    }
    when (status) {
        is DownloadStatus.Running -> Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(progress = { status.progress }, modifier = Modifier.weight(1f), color = Purple)
            TextButton(onClick = cancel) { Text("Cancel") }
        }
        is DownloadStatus.Failed -> Text(status.message, Modifier.padding(16.dp), color = Color(0xFFFF8A80), maxLines = 3)
        else -> Unit
    }
}
