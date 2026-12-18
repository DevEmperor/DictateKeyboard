package dev.patrickgold.florisboard.tabletop

import android.Manifest
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.editor.FlorisEditorInfo
import dev.patrickgold.florisboard.ime.editor.InputAttributes
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.keyboardManager
import kotlinx.coroutines.delay
import java.io.File

internal const val SHARE_TTL_MS = 15 * 60 * 1000L

private var discardPractice: (() -> Unit)? = null

fun stopTabletopSession() {
    stopTabletopCamera()
    discardPractice?.invoke()
    discardPractice = null
}

private val Ink = Color(0xff101820)
private val Mint = Color(0xff7ce8ca)
private val Coral = Color(0xffff9787)

private fun FlorisEditorInfo.permitsCamera() = !isRawInputEditor &&
    base.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0 &&
    inputAttributes.variation !in setOf(
        InputAttributes.Variation.PASSWORD,
        InputAttributes.Variation.VISIBLE_PASSWORD,
        InputAttributes.Variation.WEB_PASSWORD,
    )

@Composable
private fun Action(label: String, color: Color = Mint, onClick: () -> Unit) {
    Text(label, color = color, fontSize = 14.sp, maxLines = 1,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp))
}

@Composable
fun TabletopEntry() {
    val context = LocalContext.current
    val keyboard by context.keyboardManager()
    val editor by context.editorInstance()
    val info by editor.activeInfoFlow.collectAsState()
    val state by keyboard.activeState.collectAsState()
    if (!info.permitsCamera() || state.isIncognitoMode) return
    Row(Modifier.fillMaxWidth().background(Ink), horizontalArrangement = Arrangement.Center) {
        Action("Tabletop  ·  Rear camera") { keyboard.activeState.imeUiMode = ImeUiMode.TABLETOP }
    }
}

@Composable
fun TabletopPanel() {
    val context = LocalContext.current
    val keyboard by context.keyboardManager()
    val editor by context.editorInstance()
    val info by editor.activeInfoFlow.collectAsState()
    val state by keyboard.activeState.collectAsState()
    val lock = remember { context.getSystemService(KeyguardManager::class.java) }
    fun exit() {
        stopTabletopSession()
        keyboard.activeState.imeUiMode = ImeUiMode.TEXT
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = exit()
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        onDispose { context.unregisterReceiver(receiver) }
    }

    Column(Modifier.fillMaxWidth().height(FlorisImeSizing.panelUiHeight()).background(Ink),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (!info.permitsCamera() || state.isIncognitoMode || lock.isKeyguardLocked) {
            Action("Camera unavailable here · Back to keys", onClick = ::exit)
        } else if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Action("Back to keys", onClick = ::exit)
            Text("Track your hands locally. Only practice recording saves frames.",
                Modifier.padding(16.dp), color = Color.White)
            Action("Allow rear camera") {
                exit()
                context.startActivity(Intent(context, CameraPermissionActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            LivePanel(::exit) { key ->
                if (keyboard.activeState.imeUiMode == ImeUiMode.TABLETOP &&
                    !keyboard.activeState.isIncognitoMode && editor.activeInfo === info &&
                    info.permitsCamera() && !lock.isKeyguardLocked
                ) editor.commitTextRaw(key.toString())
            }
        }
    }
}

private enum class Mode { PREVIEW, TYPE, RECORDING, SAVING, REVIEW }
private val prompts = listOf("asdf jkl", "the quick brown fox", "jump over lazy dogs", "Hover without tapping")

@Composable
private fun ColumnScope.LivePanel(exit: () -> Unit, insert: (Char) -> Unit) {
    val context = LocalContext.current
    val recognizer = remember { TapRecognizer() }
    val recorder = remember { PracticeRecorder(context) }
    var mode by remember { mutableStateOf(Mode.PREVIEW) }
    var preview by remember { mutableStateOf<Pair<Bitmap, HandsFrame>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var prompt by remember { mutableIntStateOf(0) }
    var seconds by remember { mutableIntStateOf(15) }
    var clip by remember { mutableStateOf<File?>(null) }
    DisposableEffect(recorder) {
        val discard: () -> Unit = {
            recorder.close()
            clip?.delete()
            clip = null
        }
        discardPractice = discard
        onDispose {
            if (discardPractice === discard) discardPractice = null
            discard()
        }
    }
    fun stopRecording() {
        if (mode != Mode.RECORDING) return
        mode = Mode.SAVING
        recorder.stop { result ->
            clip = result.getOrNull()
            mode = if (clip == null) Mode.PREVIEW else Mode.REVIEW
            if (clip == null) message = "Could not save practice. Check free space."
        }
    }
    LaunchedEffect(mode) {
        if (mode == Mode.RECORDING) {
            while (seconds > 0) {
                delay(1000)
                seconds--
            }
            stopRecording()
        }
    }
    if (message == null && mode != Mode.REVIEW && mode != Mode.SAVING) {
        TrackingCamera(onFrame = { bitmap, frame ->
            val key = recognizer.accept(frame, bitmap.width.toFloat() / bitmap.height)
            preview = bitmap to frame
            if (mode == Mode.RECORDING) recorder.append(bitmap, frame, key)
            if (!recognizer.ready && mode == Mode.TYPE) {
                typed = ""
                mode = Mode.PREVIEW
            }
            if (key != null) {
                typed = (typed + key).takeLast(24)
                if (mode == Mode.TYPE) insert(key)
            }
        }, onError = {
            message = it
            if (mode == Mode.RECORDING) stopRecording() else mode = Mode.PREVIEW
            typed = ""
        })
    }

    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Action("‹ Keys", onClick = exit)
        when (mode) {
            Mode.PREVIEW -> if (message == null) {
                if (recognizer.ready) Action("Type") {
                    recognizer.awaitRelease()
                    typed = ""
                    mode = Mode.TYPE
                }
                Action("Reset") { recognizer.reset(); typed = ""; preview = null }
                if (preview != null) Action("Record 15s", Coral) {
                    typed = ""
                    seconds = 15
                    recognizer.awaitRelease()
                    recorder.start(prompts[prompt])
                    mode = Mode.RECORDING
                }
                Action("Next drill") { prompt = (prompt + 1) % prompts.size }
            }
            Mode.TYPE -> Action("Typing · Pause", Coral) {
                typed = ""
                mode = Mode.PREVIEW
            }
            Mode.RECORDING -> Action("● Recording  ${seconds}s · Stop", Coral, ::stopRecording)
            Mode.SAVING -> Text("Saving…", color = Color.White)
            Mode.REVIEW -> {
                Action("Share ZIP") {
                    val file = clip ?: return@Action
                    runCatching { share(context, file) }.onSuccess {
                        // The chooser may be cancelled. Bound retention either way.
                        Handler(Looper.getMainLooper()).postDelayed({ file.delete() }, SHARE_TTL_MS)
                        clip = null
                        exit()
                    }.onFailure { message = "Could not open Android sharing." }
                }
                Action("Delete", Coral) {
                    clip?.delete()
                    clip = null
                    preview = null
                    recognizer.reset()
                    mode = Mode.PREVIEW
                }
            }
        }
    }

    val current = preview
    val status = when {
        message != null -> message.orEmpty()
        mode == Mode.REVIEW -> "Practice saved locally · Share or discard before leaving"
        mode == Mode.SAVING -> "Finishing practice"
        current == null -> "Starting rear camera…"
        current.second.hands.size != 2 -> "Fit both hands in view · Fingers pointing up"
        !recognizer.ready -> "Hover over ASDF  JKL; for 2s · ${(100 * recognizer.progress).toInt()}%"
        mode == Mode.TYPE -> "Live input · Tap and lift"
        else -> "Practice only · Tap and lift"
    }
    Text(status, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        if (current != null) HandPreview(current.first, current.second, recognizer.keys)
    }
    Text(if (mode == Mode.TYPE) "Detected: $typed" else "${prompts[prompt]}   →   $typed",
        color = Mint, fontSize = 14.sp, maxLines = 1)
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.tabletop", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/zip")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share practice frames")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun HandPreview(bitmap: Bitmap, frame: HandsFrame, keys: Map<Char, Point3>) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK)
    } }
    Canvas(Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
        drawImage(bitmap.asImageBitmap(), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        fun Point3.at() = Offset(x * size.width, y * size.height)
        for (hand in frame.hands) {
            for (i in 1..20) {
                val parent = if (i % 4 == 1) 0 else i - 1
                drawLine(Mint, hand[parent].at(), hand[i].at(), 1.dp.toPx())
                if (i % 4 == 0) drawCircle(Coral, 3.dp.toPx(), hand[i].at())
            }
        }
        paint.textSize = minOf(14.dp.toPx(), size.width / 18f)
        for ((key, center) in keys) {
            val pos = center.at()
            drawContext.canvas.nativeCanvas.drawText(if (key == ' ') "␣" else key.uppercase(),
                pos.x, pos.y + paint.textSize / 3, paint)
        }
    }
}
