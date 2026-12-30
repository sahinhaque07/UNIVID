package com.univid.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.R
import android.content.Context
import android.content.ClipData
import android.content.pm.ApplicationInfo
import androidx.core.content.FileProvider
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val APP_LINK = "https://github.com/sahinhaque07/UNIVID"

// UNIVID 2C
@Composable
fun MenuScreen(onClose: () -> Unit, onHome: () -> Unit, onDownloads: () -> Unit, onGuide: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    var about by remember { mutableStateOf(false) }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }

    // Name and photo are saved on the phone
    val prefs = remember { context.getSharedPreferences("profile", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("name", null) ?: "Guest User") }
    var photoPath by remember { mutableStateOf(prefs.getString("photo", null)) }
    var options by remember { mutableStateOf(false) }
    var photoOptions by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val photo by produceState<ImageBitmap?>(null, photoPath) {
        value = withContext(Dispatchers.IO) { photoPath?.let { loadPhoto(File(it)) } }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    // Keep a copy, so the photo stays after the app restarts
                    val file = File(context.filesDir, "profile_${System.currentTimeMillis()}")
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    file.path
                }.getOrNull()
            }
            if (saved == null) {
                Toast.makeText(context, "Couldn't use that photo", Toast.LENGTH_SHORT).show()
            } else {
                photoPath?.let { File(it).delete() }
                photoPath = saved
                prefs.edit().putString("photo", saved).apply()
            }
        }
    }

    fun choosePhoto() =
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    fun removePhoto() {
        photoPath?.let { File(it).delete() }
        photoPath = null
        prefs.edit().remove("photo").apply()
    }


    // Sends the installed APK itself, so another phone can install it
    var sharing by remember { mutableStateOf(false) }
    fun shareApp() {
        if (sharing) return
        // Android Studio's Run button makes a test APK that other phones refuse to install
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_TEST_ONLY != 0) {
            Toast.makeText(context, "This is a test build. Install a built APK to share it", Toast.LENGTH_LONG).show()
            return
        }
        sharing = true
        Toast.makeText(context, "Preparing APK...", Toast.LENGTH_SHORT).show()
        scope.launch {
            val apk = withContext(Dispatchers.IO) {
                runCatching {
                    // A copy with a readable name, instead of "base.apk"
                    val copy = File(context.cacheDir, "share/UNIVID-$version.apk")
                    File(context.applicationInfo.sourceDir).copyTo(copy, overwrite = true)
                }.getOrNull()
            }
            sharing = false
            if (apk == null) {
                Toast.makeText(context, "Couldn't prepare the APK. Check free storage", Toast.LENGTH_LONG).show()
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", apk)
            val send = Intent(Intent.ACTION_SEND)
                .setType("application/vnd.android.package-archive")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("UNIVID", uri)
            context.startActivity(Intent.createChooser(send, "Share App"))
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Background)
            .background(Brush.radialGradient(listOf(Color(0x333D2A8C), Color.Transparent), Offset(150f, 250f), 800f))
            // Stops taps from reaching the page underneath
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
            IconButton(onClose, Modifier.align(Alignment.CenterStart)) {
                Icon(painterResource(R.drawable.ic_back), "Back", Modifier.size(24.dp), tint = Color.White)
            }
            Text("UNIVID", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(27.dp))

        Column(Modifier.weight(1f).elasticScroll().verticalScroll(rememberScrollState())) {
            Row(
                Modifier.fillMaxWidth().height(126.dp).menuCard().padding(start = 17.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Box(
                        Modifier.size(77.dp)
                            .background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFFD44CF5))), CircleShape)
                            .clip(CircleShape)
                            // Tapping the picture changes it
                            .clickable(onClickLabel = "Change photo") {
                                if (photoPath == null) choosePhoto() else photoOptions = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val picture = photo
                        if (picture == null) UserIcon()
                        else Image(picture, "Profile photo", Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    }
                    PopupMenu(photoOptions, { photoOptions = false }) {
                        DropdownMenuItem({ Text("Change photo", color = Color.White) }, {
                            photoOptions = false
                            choosePhoto()
                        }, leadingIcon = { PhotoIcon() })
                        DropdownMenuItem({ Text("Remove photo", color = Color(0xFFE5484D)) }, {
                            photoOptions = false
                            removePhoto()
                        }, leadingIcon = { TrashIcon() })
                    }
                }
                Spacer(Modifier.width(18.dp))
                Text(name, Modifier.weight(1f), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box {
                    IconButton({ options = true }) { Text("⋮", color = Color(0xFFB8B5C4), fontSize = 24.sp) }
                    PopupMenu(options, { options = false }) {
                        DropdownMenuItem({ Text("Edit name", color = Color.White) }, {
                            options = false
                            editing = name
                        }, leadingIcon = { PencilIcon() })
                        DropdownMenuItem({ Text("Change photo", color = Color.White) }, {
                            options = false
                            choosePhoto()
                        }, leadingIcon = { PhotoIcon() })
                        if (photoPath != null) DropdownMenuItem({ Text("Remove photo", color = Color(0xFFE5484D)) }, {
                            options = false
                            removePhoto()
                        }, leadingIcon = { TrashIcon() })
                    }
                }
            }

            Section("GENERAL")
            Column(Modifier.fillMaxWidth().menuCard()) {
                Entry("Home", { Picture(R.drawable.ic_home) }, onHome)
                Line()
                Entry("Downloads", { Picture(R.drawable.ic_download) }, onDownloads)
                Line()
                Entry("How to Download", { InfoIcon() }, onGuide)
                Line()
                Entry("Settings", { Picture(R.drawable.ic_settings) }, onSettings)
            }

            Section("MORE")
            Column(Modifier.fillMaxWidth().menuCard()) {
                Entry("About UNIVID", { InfoIcon() }) { about = true }
                Line()
                Entry("Share App", { Picture(R.drawable.ic_share) }) {
                    shareApp()
                }
            }

            Text(
                "Version $version", Modifier.fillMaxWidth().padding(vertical = 28.dp),
                color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center
            )
        }
    }

    editing?.let { text ->
        Dialog(onDismissRequest = { editing = null }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Glass)
                    .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(16.dp)).padding(22.dp)
            ) {
                Text("Edit name", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(text, { editing = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton({ editing = null }) { Text("Cancel", color = Color.White) }
                    TextButton({
                        name = text.trim()
                        prefs.edit().putString("name", name).apply()
                        editing = null
                    }, enabled = text.isNotBlank()) { Text("Save", color = Color(0xFFC9B8FF)) }
                }
            }
        }
    }

    if (about) GlassDialog(
        "About UNIVID",
        "A simple video and audio downloader, powered by yt-dlp.\n\nVersion $version\n$APP_LINK",
        { about = false }
    ) {
        TextButton({ about = false }) { Text("OK", color = Color(0xFFC9B8FF)) }
    }
}

private val Glass = Brush.linearGradient(listOf(Color(0xB32C2B36), Color(0xB33D2A6E)))

// Loads a small version of the photo. ImageDecoder also turns sideways photos upright
private fun loadPhoto(file: File): ImageBitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 512))
        }.asImageBitmap()
    } else {
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
    }
}.getOrNull()

// The "Box Bar" style from Figma: the same glass card as the home page
private fun Modifier.menuCard() = glassCard()

@Composable
private fun Section(name: String) =
    Text(name, Modifier.padding(start = 17.dp, top = 30.dp, bottom = 14.dp), color = Color.White, fontSize = 16.sp)

@Composable
private fun Line() = HorizontalDivider(color = Color(0x26FFFFFF))

@Composable
private fun Entry(label: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).clickable(onClick = onClick).padding(horizontal = 19.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(14.dp))
        Text(label, Modifier.weight(1f), color = Color.White, fontSize = 20.sp)
        // Arrow on the right
        Canvas(Modifier.size(8.dp, 14.dp)) {
            val line = 2.dp.toPx()
            drawLine(Color(0xFFB8B5C4), Offset.Zero, Offset(size.width, size.height / 2), line, StrokeCap.Round)
            drawLine(Color(0xFFB8B5C4), Offset(size.width, size.height / 2), Offset(0f, size.height), line, StrokeCap.Round)
        }
    }
}

@Composable
private fun Picture(id: Int) = Icon(painterResource(id), null, Modifier.size(22.dp), tint = Color.White)

@Composable
private fun InfoIcon() {
    Canvas(Modifier.size(22.dp)) {
        drawCircle(Color.White)
        val x = size.width / 2
        drawLine(Background, Offset(x, size.height * 0.45f), Offset(x, size.height * 0.74f), 2.5.dp.toPx())
        drawCircle(Background, 1.6.dp.toPx(), Offset(x, size.height * 0.28f))
    }
}

@Composable
private fun UserIcon() {
    Canvas(Modifier.size(30.dp, 32.dp)) {
        val line = Stroke(3.dp.toPx())
        drawCircle(Color.White, size.width * 0.24f, Offset(size.width / 2, size.height * 0.25f), style = line)
        drawRoundRect(
            Color.White, Offset(size.width * 0.07f, size.height * 0.63f),
            Size(size.width * 0.86f, size.height * 0.34f), CornerRadius(size.width * 0.25f), style = line
        )
    }
}

@Composable
private fun PopupMenu(open: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onClose,
        modifier = Modifier.background(Glass),
        shape = RoundedCornerShape(16.dp),
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, Color(0x40FFFFFF)),
        content = content
    )
}

@Composable
private fun TrashIcon() {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val line = 1.6.dp.toPx()
        val red = Color(0xFFE5484D)
        drawRect(red, Offset(w * 0.22f, w * 0.28f), Size(w * 0.56f, w * 0.66f), style = Stroke(line))
        drawLine(red, Offset(w * 0.08f, w * 0.26f), Offset(w * 0.92f, w * 0.26f), line, StrokeCap.Round)
        drawLine(red, Offset(w * 0.36f, w * 0.1f), Offset(w * 0.64f, w * 0.1f), line, StrokeCap.Round)
    }
}

@Composable
private fun PencilIcon() {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val line = 1.6.dp.toPx()
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(Color.White, Offset(x1 * w, y1 * w), Offset(x2 * w, y2 * w), line, StrokeCap.Round)
        stroke(0.1f, 0.9f, 0.16f, 0.66f)
        stroke(0.1f, 0.9f, 0.34f, 0.84f)
        stroke(0.16f, 0.66f, 0.7f, 0.12f)
        stroke(0.34f, 0.84f, 0.88f, 0.3f)
        stroke(0.7f, 0.12f, 0.88f, 0.3f)
    }
}

@Composable
private fun PhotoIcon() {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val line = Stroke(1.6.dp.toPx())
        drawRoundRect(Color.White, Offset(w * 0.08f, w * 0.14f), Size(w * 0.84f, w * 0.72f), CornerRadius(w * 0.14f), style = line)
        drawCircle(Color.White, w * 0.08f, Offset(w * 0.64f, w * 0.38f))
        val hill = Path().apply {
            moveTo(w * 0.16f, w * 0.76f)
            lineTo(w * 0.4f, w * 0.5f)
            lineTo(w * 0.68f, w * 0.8f)
        }
        drawPath(hill, Color.White, style = line)
    }
}