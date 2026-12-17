package com.alkhiwani.office

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.app.NotificationChannel
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.DocumentsContract
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.Layout as TextLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.FileProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import com.alkhiwani.office.data.ArchiveRecord
import com.alkhiwani.office.data.CaseRecord
import com.alkhiwani.office.data.ConsultationRecord
import com.alkhiwani.office.data.DocumentRecord
import com.alkhiwani.office.data.HearingRecord
import com.alkhiwani.office.data.InvoiceRecord
import com.alkhiwani.office.data.LawRepository
import com.alkhiwani.office.data.NotificationRecord
import com.alkhiwani.office.data.PickedFile
import com.alkhiwani.office.data.PortalData
import com.alkhiwani.office.data.Profile
import com.alkhiwani.office.data.SupabaseClient
import com.alkhiwani.office.data.SupabaseSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Silver = Color(0xFFC9CED6)
private val SilverSoft = Color(0xFFE9EDF3)
private val Background = Color(0xFF0F1114)
private val Surface = Color(0xFF191B20)
private val SurfaceLight = Color(0xFF1B1D23)
private val Border = Color(0xFF2D3038)
private val Cream = Color(0xFFF0F2F5)
private val Mint = Color(0xFF9DB4CC)
private val Danger = Color(0xFFFF8A80)
private val Muted = Color(0xFF9C9DA4)
private val WhatsAppGreen = Color(0xFF25D366)
private val TelegramBlue = Color(0xFF2AABEE)

private const val OFFICE_NAME = "المحامي.محمد الخيواني وشركاؤه"
private const val OFFICE_NAME_EN = "Lawyer Mohammed Al-Khiwani & Partners"

/** Windows an administrator can grant to an assistant account. */
private val PERMISSION_OPTIONS = listOf(
    "admin" to "صلاحيات مدير النظام كاملة",
    "cases" to "القضايا والجلسات",
    "clients" to "الموكلون",
    "documents" to "المستندات",
    "finance" to "الملف المالي",
    "consultations" to "الاستشارات",
    "archive" to "الأرشيف",
    "users" to "إدارة المستخدمين",
    "settings" to "الإعدادات",
    "edit" to "التعديل (قضايا، جلسات، فواتير، مستندات، استشارات)",
    "delete" to "الحذف (قضايا، جلسات، فواتير، مستندات، استشارات)"
)

private fun permissionLabel(key: String): String =
    PERMISSION_OPTIONS.firstOrNull { it.first == key }?.second ?: key

private val CairoFamily = FontFamily(
    Font(R.font.cairo_600, FontWeight.Normal),
    Font(R.font.cairo_600, FontWeight.Medium),
    Font(R.font.cairo_600, FontWeight.SemiBold),
    Font(R.font.cairo_700, FontWeight.Bold),
    Font(R.font.cairo_800, FontWeight.ExtraBold),
    Font(R.font.cairo_800, FontWeight.Black)
)

private val AppTypography: Typography = with(Typography()) {
    Typography(
        displayLarge = displayLarge.copy(fontFamily = CairoFamily),
        displayMedium = displayMedium.copy(fontFamily = CairoFamily),
        displaySmall = displaySmall.copy(fontFamily = CairoFamily),
        headlineLarge = headlineLarge.copy(fontFamily = CairoFamily),
        headlineMedium = headlineMedium.copy(fontFamily = CairoFamily),
        headlineSmall = headlineSmall.copy(fontFamily = CairoFamily),
        titleLarge = titleLarge.copy(fontFamily = CairoFamily),
        titleMedium = titleMedium.copy(fontFamily = CairoFamily),
        titleSmall = titleSmall.copy(fontFamily = CairoFamily),
        bodyLarge = bodyLarge.copy(fontFamily = CairoFamily),
        bodyMedium = bodyMedium.copy(fontFamily = CairoFamily),
        bodySmall = bodySmall.copy(fontFamily = CairoFamily),
        labelLarge = labelLarge.copy(fontFamily = CairoFamily),
        labelMedium = labelMedium.copy(fontFamily = CairoFamily),
        labelSmall = labelSmall.copy(fontFamily = CairoFamily)
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger(applicationContext)
        ensureNotificationChannel(this)
        setContent { NajjarLawRoot() }
    }
}

/**
 * Saves uncaught exceptions to a file so the next launch can show exactly
 * what went wrong (no device log needed).
 */
private fun installCrashLogger(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            val report = StringBuilder(throwable.toString()).append('\n')
            throwable.stackTrace.take(60).forEach { report.append("\tat ").append(it).append('\n') }
            var cause = throwable.cause
            var depth = 0
            while (cause != null && depth < 3) {
                report.append("Caused by: ").append(cause).append('\n')
                cause.stackTrace.take(30).forEach { report.append("\tat ").append(it).append('\n') }
                cause = cause.cause
                depth++
            }
            File(context.filesDir, "last_crash.txt").writeText(report.toString())
        }
        previous?.uncaughtException(thread, throwable)
    }
}

private const val NOTIF_CHANNEL_ID = "office_notifications"

/** Creates the office notification channel with the custom chime as its sound. */
private fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (manager.getNotificationChannel(NOTIF_CHANNEL_ID) != null) return
    val channel = NotificationChannel(
        NOTIF_CHANNEL_ID,
        "إشعارات المكتب",
        NotificationManager.IMPORTANCE_HIGH
    ).apply {
        description = "إشعارات الفواتير والاستشارات والمستندات"
        val sound = Uri.parse("android.resource://${context.packageName}/${R.raw.notification_chime}")
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        setSound(sound, attrs)
        enableVibration(true)
    }
    manager.createNotificationChannel(channel)
}

/** Posts a system notification (custom tone) or falls back to the in-app chime. */
private fun announceNotification(context: Context, id: String, title: String, body: String?) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val canPost = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!canPost || !manager.areNotificationsEnabled()) {
        playNotificationSound(context)
        return
    }
    val sound = Uri.parse("android.resource://${context.packageName}/${R.raw.notification_chime}")
    val builder = NotificationCompat.Builder(context, NOTIF_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_office)
        .setContentTitle(title)
        .setContentText(body.orEmpty())
        .setStyle(NotificationCompat.BigTextStyle().bigText(body.orEmpty()))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        builder.setSound(sound)
    }
    runCatching { manager.notify(id.hashCode(), builder.build()) }
        .onFailure { playNotificationSound(context) }
}

@Composable
private fun NajjarLawRoot() {
    val context = LocalContext.current
    val client = remember { SupabaseClient(context) }
    var session by remember { mutableStateOf(client.session) }
    // One repository per signed-in account: its cache must never leak between users.
    val repository = remember(session?.userId) { LawRepository(client, context) }
    val scope = rememberCoroutineScope()
    var showSplash by remember { mutableStateOf(true) }
    var lastCrash by remember {
        mutableStateOf(
            runCatching {
                File(context.filesDir, "last_crash.txt").takeIf { it.exists() }?.readText()
            }.getOrNull()
        )
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1800)
        showSplash = false
    }
    val notificationsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationsPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Silver,
            background = Background,
            surface = Surface,
            onBackground = Cream,
            onSurface = Cream
        ),
        typography = AppTypography
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(Modifier.fillMaxSize()) {
                if (showSplash) {
                    SplashScreen()
                } else if (session == null) {
                    AuthScreen(client = client, onAuthenticated = { session = it })
                } else {
                    AccountGate(
                        repository = repository,
                        client = client,
                        session = session!!,
                        onAuthenticated = { session = it },
                        onSignOut = {
                            scope.launch {
                                client.signOut()
                                session = null
                            }
                        }
                    )
                }
                lastCrash?.let { report ->
                    CrashReportCard(
                        report,
                        Modifier.align(Alignment.TopCenter)
                    ) {
                        lastCrash = null
                        runCatching { File(context.filesDir, "last_crash.txt").delete() }
                    }
                }
            }
        }
    }
}

/** Shows the last crash report so it can be copied and sent to the developer. */
@Composable
private fun CrashReportCard(report: String, modifier: Modifier = Modifier, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Card(
        modifier = modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D22)),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Danger.copy(alpha = 0.5f))
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                "آخر خطأ في التطبيق — أرسله للمطور",
                color = Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start
            )
            Text(
                report.take(1500),
                color = Cream, fontSize = 9.sp, lineHeight = 13.sp, textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState()).padding(vertical = 6.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    clip?.setPrimaryClip(android.content.ClipData.newPlainText("crash", report))
                    onDismiss()
                }) { Text("نسخ الخطأ", color = Silver, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                TextButton(onClick = onDismiss) { Text("إغلاق", color = Muted, fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    val scale = remember { Animatable(0.55f) }
    val alpha = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    var introDone by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Comes from far away: small and nearly transparent.
        launch { alpha.animateTo(1f, animationSpec = tween(600)) }
        scale.animateTo(1.16f, animationSpec = tween(650, easing = FastOutSlowInEasing))
        // Overshoots, then settles.
        scale.animateTo(1f, animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
        // Short silver flash once it is fully visible.
        flash.animateTo(1f, animationSpec = tween(150))
        flash.animateTo(0.35f, animationSpec = tween(500))
        introDone = true
    }

    val infinite = rememberInfiniteTransition(label = "splash")
    val pulseScale by infinite.animateFloat(
        1f, 1.05f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val pulseGlow by infinite.animateFloat(
        0.25f, 0.6f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseGlow"
    )
    val shownScale = if (introDone) scale.value * pulseScale else scale.value
    val glowAlpha = if (introDone) pulseGlow else flash.value

    Box(Modifier.fillMaxSize().background(Background)) {
        // Silver glow under the logo.
        Box(
            Modifier.align(Alignment.Center).size(320.dp)
                .graphicsLayer { this.alpha = glowAlpha }
                .background(
                    Brush.radialGradient(listOf(Silver.copy(alpha = 0.55f), Color.Transparent)),
                    CircleShape
                )
        )
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 62.dp)
                .graphicsLayer { this.alpha = alpha.value },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FitTitle(OFFICE_NAME, maxSize = 26.sp, color = Cream, modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp))
            FitTitle(OFFICE_NAME_EN, maxSize = 15.sp, color = Silver, weight = FontWeight.Normal, modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp))
        }
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = "شعار المكتب",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth(0.8f).align(Alignment.Center)
                .graphicsLayer {
                    scaleX = shownScale
                    scaleY = shownScale
                    this.alpha = alpha.value
                }
        )
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "تصميم وبرمجة م/احمد حسين محسون",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✆", color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Text("734840710", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✈", color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Text("771421919", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** True when the device currently has a network with internet access. */
private fun isOnline(context: Context): Boolean = runCatching {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching true
    val network = manager.activeNetwork ?: return@runCatching false
    val capabilities = manager.getNetworkCapabilities(network) ?: return@runCatching false
    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(true)

@Composable
private fun AuthScreen(client: SupabaseClient, onAuthenticated: (SupabaseSession) -> Unit) {
    val context = LocalContext.current
    // "حفظ تسجيل الدخول": the form comes back filled so the user only taps دخول.
    val savedLogin = remember { client.savedLogin() }
    val rememberedIdentifier = remember {
        savedLogin?.first ?: client.lastKnownIdentifier().orEmpty()
    }
    var identifier by remember { mutableStateOf(rememberedIdentifier) }
    var username by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf(savedLogin?.second.orEmpty()) }
    var isSignUp by remember { mutableStateOf(false) }
    var rememberLogin by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val canSubmit = !loading && password.length >= 6 && (if (isSignUp) {
        username.trim().length >= 3 && phone.trim().length >= 7
    } else {
        identifier.trim().isNotEmpty()
    })

    Box(modifier = Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(360.dp).alpha(0.04f)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = "شعار المكتب",
                modifier = Modifier.size(104.dp)
            )
            Spacer(Modifier.height(10.dp))
            FitTitle(OFFICE_NAME, maxSize = 21.sp, color = Cream, modifier = Modifier.fillMaxWidth())
            FitTitle(OFFICE_NAME_EN, maxSize = 13.sp, color = Silver, weight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(26.dp))
            Text(
                if (isSignUp) "إنشاء حساب جديد" else "تسجيل الدخول",
                color = Cream,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )
            Spacer(Modifier.height(14.dp))

            if (isSignUp) {
                AuthField(username, { username = it }, "اسم المستخدم", KeyboardType.Text)
                Spacer(Modifier.height(10.dp))
                AuthField(phone, { phone = it }, "رقم الجوال", KeyboardType.Phone)
            } else {
                AuthField(identifier, { identifier = it }, "رقم الجوال أو اسم المستخدم", KeyboardType.Text)
            }
            Spacer(Modifier.height(10.dp))
            AuthField(password, { password = it }, "كلمة المرور", KeyboardType.Password, isPassword = true)

            if (!isSignUp) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { rememberLogin = !rememberLogin },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = rememberLogin,
                        onCheckedChange = { rememberLogin = it },
                        colors = CheckboxDefaults.colors(checkedColor = Silver, uncheckedColor = Muted, checkmarkColor = Background)
                    )
                    Text("حفظ تسجيل الدخول", color = Color(0xFFD9DCE1), fontSize = 12.sp)
                }
            }

            error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            }
            notice?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Mint, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    // Check the connection first; never clear what was typed.
                    if (!isOnline(context)) {
                        error = "لا يوجد اتصال بالإنترنت"
                        notice = null
                    } else {
                        scope.launch {
                            loading = true
                            error = null
                            notice = null
                            try {
                                if (isSignUp) {
                                    client.register(username, phone, password)
                                    identifier = phone.trim()
                                    password = ""
                                    isSignUp = false
                                    notice = "تم إنشاء الحساب. حسابك الآن بانتظار اعتماد مدير النظام، وبعدها يمكنك تسجيل الدخول برقم الجوال أو اسم المستخدم."
                                } else {
                                    val newSession = client.signIn(identifier.trim(), password)
                                    runCatching {
                                        if (rememberLogin) client.saveLogin(identifier.trim(), password)
                                        else client.clearSavedLogin()
                                    }
                                    if (!rememberLogin) client.clearSavedSession(keepInMemory = true)
                                    onAuthenticated(newSession)
                                }
                            } catch (e: Exception) {
                                error = friendlyError(e)
                            } finally {
                                loading = false
                            }
                        }
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Silver, contentColor = Background),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Background, strokeWidth = 2.dp)
                } else {
                    Text(if (isSignUp) "إنشاء الحساب" else "دخول", fontWeight = FontWeight.ExtraBold)
                }
            }
            TextButton(onClick = { isSignUp = !isSignUp; error = null; notice = null }) {
                Text(if (isSignUp) "لدي حساب بالفعل" else "إنشاء حساب جديد", color = Silver, fontSize = 12.sp)
            }
            Text(
                if (isSignUp) "لا حاجة للبريد الإلكتروني — اسم المستخدم ورقم الجوال فقط." else "أدخل رقم الجوال أو اسم المستخدم وكلمة المرور.",
                color = Color(0xFF85878E),
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(26.dp))
            Text(
                "تصميم وبرمجة م/احمد حسين محسون",
                color = Color(0xFF85878E),
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AuthContact("734840710", "واتساب", WhatsAppGreen) {
                    openExternal(context, "https://wa.me/967734840710")
                }
                AuthContact("771421919", "تليقرام", TelegramBlue) {
                    openExternal(context, "https://t.me/+967771421919")
                }
            }
        }
    }
}

@Composable
private fun AuthContact(number: String, label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (label == "واتساب") "✆" else "✈", color = color, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(3.dp))
        Text(number, color = Color(0xFF85878E), fontSize = 10.sp)
    }
}

private enum class AccountState { Loading, Approved, Pending, Rejected, Failed }

@Composable
private fun AccountGate(
    repository: LawRepository,
    client: SupabaseClient,
    session: SupabaseSession,
    onAuthenticated: (SupabaseSession) -> Unit,
    onSignOut: () -> Unit
) {
    // Paint instantly from the persisted portal, then verify with the server.
    var state by remember(session.userId) {
        mutableStateOf(
            if (repository.cachedPortal?.profile?.status == "approved") AccountState.Approved
            else AccountState.Loading
        )
    }
    var profile by remember(session.userId) { mutableStateOf(repository.cachedPortal?.profile) }
    var reloadKey by remember(session.userId) { mutableStateOf(0) }

    LaunchedEffect(session.userId, reloadKey) {
        if (state != AccountState.Approved) state = AccountState.Loading
        runCatching { repository.loadProfile() }
            .onSuccess {
                profile = it
                it?.let { loaded -> repository.cacheProfile(loaded) }
                state = when (it?.status) {
                    "approved" -> AccountState.Approved
                    "rejected" -> AccountState.Rejected
                    else -> AccountState.Pending
                }
            }
            .onFailure {
                // No internet: keep working from the cached account instead of
                // blocking the whole app behind the error screen.
                val cached = profile ?: repository.cachedPortal?.profile
                if (cached?.status == "approved") {
                    profile = cached
                    state = AccountState.Approved
                } else {
                    state = AccountState.Failed
                }
            }
    }

    when (state) {
        AccountState.Loading -> Box(Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Silver)
        }
        AccountState.Approved -> NajjarLawApp(repository = repository, initialProfile = profile, onSignOut = onSignOut)
        AccountState.Pending -> AccountStatusScreen(
            title = "حسابك قيد المراجعة",
            message = "تم إنشاء حسابك بنجاح، وهو الآن بانتظار اعتماد مدير النظام. يمكنك الدخول إلى البوابة مباشرة بعد الموافقة.",
            symbol = "⏳",
            accent = Silver,
            onSignOut = onSignOut,
            onRetry = { reloadKey++ }
        )
        AccountState.Rejected -> AccountStatusScreen(
            title = "تم رفض الحساب",
            message = "لم يتم اعتماد حسابك من مدير النظام. يرجى التواصل مع مكتب المحامي للاستفسار.",
            symbol = "✕",
            accent = Danger,
            onSignOut = onSignOut
        )
        AccountState.Failed -> AuthScreen(client = client, onAuthenticated = onAuthenticated)
    }
}

@Composable
private fun AccountStatusScreen(
    title: String,
    message: String,
    symbol: String,
    accent: Color,
    onSignOut: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(340.dp).alpha(0.04f)
        )
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 30.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(84.dp).background(accent.copy(alpha = 0.14f), CircleShape).border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(symbol, color = accent, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold) }
            Spacer(Modifier.height(20.dp))
            Text(title, color = Cream, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(message, color = Color(0xFFA8A9AF), fontSize = 13.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(26.dp))
            if (onRetry != null) {
                PrimaryButton("تحديث الحالة", onClick = onRetry)
                Spacer(Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                shape = RoundedCornerShape(14.dp)
            ) { Text("تسجيل الخروج", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
    isPassword: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Cream, unfocusedTextColor = Cream,
            focusedBorderColor = Silver, unfocusedBorderColor = Border,
            focusedLabelColor = Silver, unfocusedLabelColor = Muted, cursorColor = Silver
        )
    )
}

private enum class Tab(val title: String, val icon: ImageVector) {
    Home("الرئيسية", Icons.Filled.Home),
    Cases("القضايا", Icons.Filled.AccountBalance),
    Clients("الموكلون", Icons.Filled.People),
    Documents("المستندات", Icons.Filled.Description),
    More("المزيد", Icons.Filled.MoreHoriz),
    Sessions("الجلسات", Icons.Filled.CalendarMonth),
    Profile("حسابي", Icons.Filled.Person)
}

@Composable
private fun NajjarLawApp(
    repository: LawRepository,
    initialProfile: Profile?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(Tab.Home) }
    val cachedPortal = remember { repository.cachedPortal }
    // Even without a cached portal, keep the signed-in identity so the app
    // never opens as an anonymous "user" after the network drops.
    var data by remember {
        mutableStateOf(cachedPortal ?: PortalData.Empty.copy(profile = initialProfile))
    }
    var loading by remember { mutableStateOf(cachedPortal == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var isAdmin by remember { mutableStateOf(initialProfile?.role == "admin") }
    var subScreen by remember { mutableStateOf<String?>(null) }
    var lastRefreshAt by remember { mutableStateOf(System.currentTimeMillis()) }
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    suspend fun refresh() {
        lastRefreshAt = System.currentTimeMillis()
        if (data.profile == null) loading = true
        // Reuse the profile AccountGate just fetched instead of requesting it twice.
        val knownProfile = if (data.profile == null) initialProfile else null
        runCatching { repository.loadPortal(prefetchedProfile = knownProfile) }
            .onSuccess { fresh ->
                data = fresh
                isAdmin = fresh.profile?.role == "admin"
                error = null
                if (fresh.profile?.role != "client" && DriveVault.isLinked(context)) {
                    scope.launch(Dispatchers.IO) { DriveVault.autoSync(context, repository, fresh) }
                }
            }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                error = friendlyError(it)
            }
        loading = false
    }

    val staffView = isAdmin ||
        data.profile?.role == "assistant" ||
        data.profile?.role == "lawyer"

    fun refreshNow() { scope.launch { refresh() } }
    fun showNotice(text: String) { notice = text }

    LaunchedEffect(Unit) { refresh() }

    // Pull fresh data when moving around the app, at most once a minute.
    LaunchedEffect(selected, subScreen) {
        if (subScreen == null && data.profile != null &&
            System.currentTimeMillis() - lastRefreshAt > 60_000
        ) {
            refresh()
        }
    }

    // Keep every account in sync automatically while the app stays open.
    LaunchedEffect(data.profile?.id) {
        if (data.profile == null) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(60_000)
            if (subScreen == null) refresh()
        }
    }

    // Alert (notification + custom chime) whenever a new notification arrives.
    var lastNotificationId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(data.notifications.firstOrNull()?.id) {
        val newest = data.notifications.firstOrNull()
        if (newest != null && lastNotificationId != null && newest.id != lastNotificationId) {
            announceNotification(context, newest.id, newest.title, newest.body)
        }
        lastNotificationId = newest?.id
    }

    // Opening a window clears the badge of its notifications.
    LaunchedEffect(selected, subScreen) {
        val kinds = when {
            subScreen == "consultations" -> listOf("consultation", "consultation_reply")
            subScreen == "finance" || subScreen?.startsWith("finance:") == true -> listOf("invoice", "payment")
            subScreen == "users" -> listOf("user")
            subScreen == "archive" -> listOf("document")
            subScreen == null && selected == Tab.Documents -> listOf("document")
            subScreen == null && selected == Tab.Profile ->
                listOf("general", "user", "invoice", "payment", "document", "consultation", "consultation_reply")
            else -> emptyList()
        }
        if (kinds.isNotEmpty() && data.notifications.any { !it.isRead && it.kind in kinds }) {
            runCatching { repository.markNotificationsRead(kinds) }
            refresh()
        }
    }

    val tabs = if (isAdmin || staffView) {
        buildList {
            add(Tab.Home)
            if (data.can("cases")) add(Tab.Cases)
            if (data.can("clients")) add(Tab.Clients)
            if (data.can("documents")) add(Tab.Documents)
            add(Tab.More)
        }
    } else {
        listOf(Tab.Home, Tab.Sessions, Tab.Documents, Tab.Profile)
    }
    LaunchedEffect(isAdmin, data.profile?.permissions) { if (selected !in tabs) selected = Tab.Home }
    // Back returns to the previous screen instead of closing the app.
    BackHandler(enabled = subScreen != null) { subScreen = null }
    BackHandler(enabled = subScreen == null && selected != Tab.Home) { selected = Tab.Home }
    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(3500)
            notice = null
        }
    }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF15181D), tonalElevation = 10.dp) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = selected == tab && subScreen == null,
                        onClick = { selected = tab; subScreen = null },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title, fontSize = if (isWide) 12.sp else 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Silver, selectedTextColor = Silver,
                            indicatorColor = Color(0x332E323A),
                            unselectedIconColor = Color(0xFF96989F), unselectedTextColor = Color(0xFF96989F)
                        )
                    )
                }
            }
        }
    ) { padding ->
        ScreenFrame(Modifier.padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                if (notice != null) {
                    Text(
                        notice!!,
                        color = Silver,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF24272D))
                            .border(1.dp, Silver.copy(alpha = 0.4f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        textAlign = TextAlign.Start
                    )
                }
                if (error != null) {
                    Text(
                        error!!.take(220),
                        color = Color(0xFFC9CED6),
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF191C21)).padding(horizontal = 16.dp, vertical = 8.dp),
                        textAlign = TextAlign.Start
                    )
                }
                Box(Modifier.fillMaxSize()) {
                    val sub = subScreen
                    if (sub != null) {
                        when {
                            sub == "agenda" -> AgendaScreen(
                                repository = repository, data = data, isAdmin = isAdmin || staffView,
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub == "calendar" -> CalendarScreen(
                                repository = repository, data = data, loading = loading,
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub == "consultations" -> ConsultationsScreen(
                                repository = repository, data = data,
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub == "finance" -> FinanceScreen(
                                repository = repository, data = data, clientIdFilter = null,
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub.startsWith("finance:") -> FinanceScreen(
                                repository = repository, data = data,
                                clientIdFilter = sub.removePrefix("finance:").ifBlank { null },
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub == "archive" -> ArchiveScreen(
                                repository = repository, data = data,
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub == "users" -> AdminUsersScreen(
                                repository = repository, onBack = { subScreen = null }
                            )
                            sub == "settings" -> AdminSettingsScreen(
                                repository = repository, data = data,
                                onRefresh = ::refreshNow, onMessage = ::showNotice, onBack = { subScreen = null }
                            )
                            sub == "about" -> AboutScreen(onBack = { subScreen = null })
                            sub == "mycases" -> CasesScreen(
                                repository = repository, data = data, isAdmin = false, loading = loading,
                                onRefresh = ::refreshNow, onMessage = ::showNotice,
                                onOpenCase = { subScreen = "case:${it.id}" }
                            )
                            sub.startsWith("case:") -> CaseDetailScreen(
                                repository = repository, data = data, caseId = sub.removePrefix("case:"),
                                isAdmin = isAdmin || data.can("cases"), onRefresh = ::refreshNow, onMessage = ::showNotice,
                                onBack = { subScreen = null }, onOpenSub = { subScreen = it }
                            )
                            sub.startsWith("client:") -> ClientDetailScreen(
                                repository = repository, data = data, clientId = sub.removePrefix("client:"),
                                onRefresh = ::refreshNow, onMessage = ::showNotice,
                                onBack = { subScreen = null }, onOpenSub = { subScreen = it }
                            )
                            else -> { subScreen = null }
                        }
                    } else {
                        when (selected) {
                            Tab.Home -> HomeScreen(
                                data = data, isAdmin = isAdmin || staffView, loading = loading,
                                onNavigate = { selected = it },
                                onOpenSub = { subScreen = it },
                                onOpenCase = { subScreen = "case:${it.id}" },
                                canAccess = { data.can(it) }
                            )
                            Tab.Cases -> CasesScreen(
                                repository = repository, data = data, isAdmin = isAdmin || data.can("cases"), loading = loading,
                                onRefresh = ::refreshNow, onMessage = ::showNotice,
                                onOpenCase = { subScreen = "case:${it.id}" }
                            )
                            Tab.Clients -> ClientsScreen(
                                repository = repository, data = data,
                                onRefresh = ::refreshNow, onMessage = ::showNotice,
                                onOpenClient = { subScreen = "client:${it.id}" }
                            )
                            Tab.Documents -> DocumentsScreen(
                                repository = repository, data = data, isAdmin = isAdmin || data.can("documents"),
                                onRefresh = ::refreshNow, onMessage = ::showNotice
                            )
                            Tab.Sessions -> SessionsScreen(data = data, isAdmin = false)
                            Tab.Profile -> ClientProfileScreen(
                                repository = repository, data = data,
                                onRefresh = ::refreshNow, onMessage = ::showNotice,
                                onSignOut = onSignOut
                            )
                            Tab.More -> MoreScreen(
                                data = data, onOpenSub = { subScreen = it },
                                canAccess = { data.can(it) },
                                onOpenUsers = { subScreen = "users" },
                                onOpenSettings = { subScreen = "settings" },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(Background)) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(300.dp).align(Alignment.Center).alpha(0.045f)
        )
        content()
    }
}

@Composable
private fun PageColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
private fun BrandHeader(subtitle: String? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(painter = painterResource(R.drawable.logo), contentDescription = "شعار المكتب", modifier = Modifier.size(76.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            if (subtitle != null) {
                Text(subtitle, color = Muted, fontSize = 11.sp, textAlign = TextAlign.Start, maxLines = 1)
            }
            FitTitle(OFFICE_NAME, maxSize = 19.sp, color = Cream, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            FitTitle(OFFICE_NAME_EN, maxSize = 13.sp, color = Silver, weight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
        }
    }
}

/**
 * Office title that always stays on one line: it starts at [maxSize] and
 * shrinks one sp at a time until the text fits the available width.
 */
@Composable
private fun FitTitle(
    text: String,
    maxSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.ExtraBold,
    textAlign: TextAlign = TextAlign.Center,
    minSize: TextUnit = 9.sp
) {
    var size by remember(text, maxSize) { mutableStateOf(maxSize) }
    Text(
        text = text,
        color = color,
        fontSize = size,
        fontWeight = weight,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier,
        onTextLayout = { layout ->
            if (layout.hasVisualOverflow && size > minSize) size = (size.value - 1).sp
        }
    )
}

@Composable
private fun Header(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "رجوع", tint = Silver) }
        } else {
            Image(painter = painterResource(R.drawable.logo), contentDescription = "شعار المكتب", modifier = Modifier.size(54.dp))
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Text(title, color = Cream, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
            if (subtitle != null) Text(subtitle, color = Muted, fontSize = 11.sp, textAlign = TextAlign.Start)
        }
    }
}

@Composable
private fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Cream, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
        if (action != null) {
            Text(action, color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onAction?.invoke() })
        }
    }
}

@Composable
private fun HomeScreen(
    data: PortalData,
    isAdmin: Boolean,
    loading: Boolean,
    onNavigate: (Tab) -> Unit,
    onOpenSub: (String) -> Unit,
    onOpenCase: (CaseRecord) -> Unit,
    canAccess: (String) -> Boolean = { true }
) {
    val cases = data.cases
    val hearings = data.hearings
    val documents = data.documents
    val activeCases = cases.count { it.status != "closed" && it.status != "archived" }
    val upcoming = hearings.count { it.status == "scheduled" }
    val nextHearing = hearings.firstOrNull { it.status == "scheduled" } ?: hearings.firstOrNull()

    PageColumn {
        BrandHeader(if (isAdmin) "لوحة مدير النظام" else null)

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(
                        "مرحبًا، ${data.profile?.fullName?.trim()?.ifBlank { data.profile.username.orEmpty() } ?: "مستخدم"}",
                        color = Silver, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start, maxLines = 1
                    )
                    Text(
                        if (isAdmin) "إدارة المكتب في مكان واحد" else "ملفك القانوني في مكان واحد",
                        color = Color(0xFFF2F4F6), fontSize = 21.sp, lineHeight = 27.sp,
                        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start, maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isAdmin) "القضايا والموكلون والجلسات والملفات والمالية." else "تابع جلساتك وملفاتك مع مدير النظام.",
                        color = Color(0xFFA8A9AF), fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Start, maxLines = 1
                    )
                }
            }
        }

        if (isAdmin && !loading) {
            SectionTitle("نظرة سريعة")
            Row(
                modifier = Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(18.dp)).border(1.dp, Border, RoundedCornerShape(18.dp)).padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Stat(activeCases.twoDigits(), "قضايا نشطة")
                Stat(upcoming.twoDigits(), "جلسة قادمة")
                Stat(data.clients.size.twoDigits(), "موكل")
            }
        }

        SectionTitle(if (isAdmin) "إجراءات سريعة" else "الإجراءات السريعة")
        val unreadKinds = data.notifications.filter { !it.isRead }.map { it.kind }.toSet()
        fun hasNew(vararg kinds: String) = kinds.any { it in unreadKinds }
        if (isAdmin) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (canAccess("cases")) QuickAction("قضية جديدة", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_new_case) { onNavigate(Tab.Cases) }
                if (canAccess("clients")) QuickAction("الموكلون", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_new_client) { onNavigate(Tab.Clients) }
                if (canAccess("cases")) QuickAction("الجلسات", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_session) { onOpenSub("calendar") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (canAccess("documents")) QuickAction("المستندات", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_document, badge = hasNew("document")) { onNavigate(Tab.Documents) }
                if (canAccess("finance")) QuickAction("الفواتير", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_invoice, badge = hasNew("invoice", "payment")) { onOpenSub("finance") }
                if (canAccess("consultations")) QuickAction("الاستشارات", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_consultation, badge = hasNew("consultation", "consultation_reply")) { onOpenSub("consultations") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (canAccess("archive")) QuickAction("الأرشيف", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_archive) { onOpenSub("archive") }
                if (canAccess("users")) QuickAction("المستخدمون", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_users, badge = hasNew("user")) { onOpenSub("users") }
                if (canAccess("settings")) QuickAction("الإعدادات", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_settings) { onOpenSub("settings") }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                QuickAction("قضاياي", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_new_case) { onOpenSub("mycases") }
                QuickAction("جلساتي", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_session) { onOpenSub("agenda") }
                QuickAction("ملفاتي", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_document, badge = hasNew("document")) { onNavigate(Tab.Documents) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                QuickAction("إعداداتي", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_settings, badge = hasNew("invoice", "payment")) { onNavigate(Tab.Profile) }
                QuickAction("الاستشارات", modifier = Modifier.weight(1f), iconRes = R.drawable.icon_consultation, badge = hasNew("consultation_reply")) { onOpenSub("consultations") }
                QuickAction("الإشعارات", "🔔", Modifier.weight(1f), iconSize = 30f, badge = unreadKinds.isNotEmpty()) { onNavigate(Tab.Profile) }
            }
        }

        if (isAdmin && data.notifications.isNotEmpty()) {
            SectionTitle("إشعارات مدير النظام", "الاستشارات") { onOpenSub("consultations") }
            data.notifications.take(4).forEach { notification -> NotificationRow(notification) }
        }

        SectionTitle("أقرب جلسة", "عرض الأجندة") { onOpenSub("agenda") }
        if (nextHearing == null) EmptyState("لا توجد جلسات مجدولة بعد.") else NextHearingCard(nextHearing, case = data.cases.firstOrNull { it.id == nextHearing.caseId }) { onOpenSub("agenda") }

        SectionTitle(if (isAdmin) "أحدث القضايا" else "قضاياي", "عرض الكل") { onNavigate(Tab.Cases) }
        if (cases.isEmpty()) {
            EmptyState("لا توجد قضايا مضافة بعد.")
        } else {
            cases.take(3).forEach { case ->
                CaseRow(case) { onOpenCase(case) }
            }
        }

        if (isAdmin && data.clients.isNotEmpty()) {
            SectionTitle("أحدث الموكلين", "عرض الكل") { onNavigate(Tab.Clients) }
            data.clients.take(3).forEach { ClientRow(it) { onNavigate(Tab.Clients) } }
        }
    }
}

@Composable
private fun MoreScreen(
    data: PortalData,
    onOpenSub: (String) -> Unit,
    canAccess: (String) -> Boolean = { true },
    onOpenUsers: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    PageColumn {
        BrandHeader("المزيد والإعدادات")
        MenuCard("الأجندة", "المواعيد والجلسات والتنبيهات", R.drawable.icon_session) { onOpenSub("agenda") }
        if (canAccess("cases")) MenuCard("الجلسات والقرارات", "متابعة الجلسات والقرارات", R.drawable.icon_session) { onOpenSub("calendar") }
        if (canAccess("consultations")) MenuCard("الاستشارات", "طلبات الاستشارة الواردة", R.drawable.icon_consultation) { onOpenSub("consultations") }
        if (canAccess("finance")) MenuCard("الملف المالي", "الفواتير والمدفوعات", R.drawable.icon_invoice) { onOpenSub("finance") }
        if (canAccess("archive")) MenuCard("الأرشيف", "المستندات المؤرشفة والاستعادة", R.drawable.icon_archive) { onOpenSub("archive") }
        if (canAccess("users")) MenuCard("إدارة المستخدمين", "الحسابات والصلاحيات", R.drawable.icon_users, onOpenUsers)
        if (canAccess("settings")) MenuCard("الإعدادات", "الحساب والمزامنة مع Google Drive", R.drawable.icon_settings, onOpenSettings)
        MenuCard("عن التطبيق", "مكتب المحامي.محمد الخيواني وشركاؤه", "ⓘ") { onOpenSub("about") }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            shape = RoundedCornerShape(14.dp)
        ) { Text("تسجيل الخروج", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    PageColumn {
        Header("عن التطبيق", "مكتب المحامي.محمد الخيواني وشركاؤه", onBack)
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Border)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FitTitle(OFFICE_NAME, maxSize = 18.sp, color = Silver, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                FitTitle(OFFICE_NAME_EN, maxSize = 13.sp, color = Cream, weight = FontWeight.Normal, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                Text("بوابة إدارة المكتب والمحاماة: القضايا، الموكلون، الجلسات والقرارات، المستندات والأرشيف، الاستشارات، والملف المالي.", color = Muted, fontSize = 12.sp, lineHeight = 20.sp, textAlign = TextAlign.Start)
                HorizontalDivider(color = Border)
                Text("تصميم وبرمجة المهندس/احمد حسين محسون", color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContactBadge("✆", "734840710", WhatsAppGreen, Modifier.weight(1f)) {
                        openExternal(context, "https://wa.me/967734840710")
                    }
                    ContactBadge("✈", "771421919", TelegramBlue, Modifier.weight(1f)) {
                        openExternal(context, "https://t.me/+967771421919")
                    }
                }
                Text("الإصدار V1.1", color = Silver, fontSize = 11.sp, textAlign = TextAlign.Start)
            }
        }
    }
}

@Composable
private fun ContactBadge(
    icon: String,
    number: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier.height(46.dp)
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(13.dp))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(26.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            Text(icon, color = Background, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(7.dp))
        Text(number, color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
    }
}

private fun openExternal(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

// ============================================================
//  Shared UI building blocks
// ============================================================
@Composable
private fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Silver, contentColor = Background),
        shape = RoundedCornerShape(13.dp)
    ) { Text(text, fontWeight = FontWeight.ExtraBold) }
}

@Composable
private fun UploadProgressButton(progress: Float, text: String, modifier: Modifier = Modifier) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xFF24272D))
            .border(1.dp, Silver.copy(alpha = 0.55f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction)
                .align(Alignment.CenterStart)
                .background(Silver)
        )
        Text(
            text,
            color = if (fraction > 0.55f) Background else Silver,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(46.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Silver),
        shape = RoundedCornerShape(13.dp)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
private fun InputCard(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun AppField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        singleLine = singleLine, minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Cream, unfocusedTextColor = Cream,
            focusedBorderColor = Silver, unfocusedBorderColor = Border,
            focusedLabelColor = Silver, unfocusedLabelColor = Muted, cursorColor = Silver
        )
    )
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String = "بحث...") {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, placeholder = { Text(placeholder, fontSize = 12.sp) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Cream, unfocusedTextColor = Cream,
            focusedBorderColor = Silver, unfocusedBorderColor = Border, cursorColor = Silver
        )
    )
}

@Composable
private fun StatusChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Text(
                label,
                color = if (isSelected) Background else Cream,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
                    .background(if (isSelected) Silver else Color(0xFF23262C), RoundedCornerShape(9.dp))
                    .clickable { onSelect(value) }
                    .padding(vertical = 9.dp, horizontal = 2.dp)
            )
        }
    }
}

@Composable
private fun FilterChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Text(
                label,
                color = if (isSelected) Background else Muted,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
                    .background(if (isSelected) Silver else Surface, RoundedCornerShape(9.dp))
                    .border(1.dp, if (isSelected) Silver else Border, RoundedCornerShape(9.dp))
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun ChoiceField(label: String, options: List<Pair<String, String>>, selectedId: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedId }?.second ?: "اختر"
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Cream),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(selectedLabel, modifier = Modifier.weight(1f), textAlign = TextAlign.Start, fontSize = 12.sp)
                Text("▾", color = Silver)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(SurfaceLight)) {
                options.forEach { (id, name) ->
                    DropdownMenuItem(text = { Text(name, color = Cream, fontSize = 12.sp) }, onClick = { onSelect(id); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Border)) {
        Text(message, color = Color(0xFF9A9CA3), fontSize = 12.sp, lineHeight = 19.sp, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth().padding(16.dp))
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(86.dp)) {
        Text(value, color = Silver, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Color(0xFF95969D), fontSize = 10.sp)
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: String = "",
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    iconSize: Float = 40f,
    badge: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.height(100.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f))
                )
            )
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box {
                if (iconRes != null) {
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = label,
                        modifier = Modifier.size(52.dp)
                    )
                } else {
                    Text(icon, color = Silver, fontSize = iconSize.sp, maxLines = 1)
                }
                if (badge) {
                    Box(
                        Modifier.align(Alignment.TopStart).offset(x = 2.dp, y = (-2).dp)
                            .size(16.dp).background(Color(0xFFE53935), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_stat_office),
                            contentDescription = "جديد",
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                label,
                color = Color(0xFFE8EAEE),
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun MenuCard(title: String, subtitle: String, icon: String, onClick: () -> Unit) =
    MenuCardFrame(title, subtitle, onClick) { Text(icon, color = Silver, fontSize = 19.sp) }

@Composable
private fun MenuCard(title: String, subtitle: String, iconRes: Int, onClick: () -> Unit) =
    MenuCardFrame(title, subtitle, onClick) {
        Image(painter = painterResource(iconRes), contentDescription = title, modifier = Modifier.size(26.dp))
    }

@Composable
private fun MenuCardFrame(title: String, subtitle: String, onClick: () -> Unit, iconContent: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SurfaceLight),
        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Border)
    ) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(Silver.copy(alpha = 0.13f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                iconContent()
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(title, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Text(subtitle, color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
            }
            Text("‹", color = Silver, fontSize = 24.sp)
        }
    }
}

@Composable
private fun SectionBanner(value: String, title: String, subtitle: String) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Border)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = Silver, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(title, color = Cream, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
                Text(subtitle, color = Color(0xFF85878E), fontSize = 10.sp, textAlign = TextAlign.Start)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.width(96.dp), textAlign = TextAlign.Start)
        Text(value.ifBlank { "—" }, color = Cream, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
    }
}

@Composable
private fun CaseRow(case: CaseRecord, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Surface),
        shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, Border)
    ) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).height(46.dp).background(if (case.status == "active") Silver else Mint, RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(case.title, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Text("رقم ${case.caseNumber} · ${case.clientName ?: "—"}", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
            }
            Text(statusLabel(case.status), color = if (case.status == "active") Silver else Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ClientRow(client: Profile, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Surface),
        shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, Border)
    ) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(Silver.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
                Text(client.fullName.firstOrNull()?.toString() ?: "م", color = Silver, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(client.fullName.ifBlank { client.username.orEmpty() }, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Text(listOfNotNull(client.phone, client.username).joinToString(" · ").ifBlank { "—" }, color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
            }
            Text("‹", color = Silver, fontSize = 22.sp)
        }
    }
}

@Composable
private fun NextHearingCard(hearing: HearingRecord, case: CaseRecord? = null, onClick: () -> Unit) {
    val (day, month, time) = splitDate(hearing.scheduledAt)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SilverSoft),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.size(56.dp, 64.dp).background(Color(0xFF1A1D22), RoundedCornerShape(13.dp)),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(day, color = Color(0xFFE9EDF3), fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                Text(month, color = Color(0xFFAAB0B9), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(hearing.caseTitle ?: case?.title ?: hearing.purpose ?: "جلسة", color = Color(0xFF1B1D21), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
                val caseLine = listOfNotNull(
                    case?.caseNumber?.takeIf { it.isNotBlank() }?.let { "القضية: $it" },
                    case?.court?.takeIf { it.isNotBlank() }?.let { "المحكمة: $it" }
                ).joinToString(" · ")
                if (caseLine.isNotBlank()) Text(caseLine, color = Color(0xFF5B616B), fontSize = 10.sp, textAlign = TextAlign.Start)
                Text("القاعة: ${hearing.courtroom ?: "—"} · $time", color = Color(0xFF5B616B), fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.judge.isNullOrBlank()) Text("القاضي: ${hearing.judge}", color = Color(0xFF1B1D21), fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.outcome.isNullOrBlank()) Text("القرار: ${hearing.outcome}", color = Color(0xFF1B1D21), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                if (!hearing.nextSteps.isNullOrBlank()) Text("التالي: ${hearing.nextSteps}", color = Color(0xFF5B616B), fontSize = 10.sp, textAlign = TextAlign.Start)
            }
        }
    }
}

@Composable
private fun NotificationRow(notification: NotificationRecord) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Border)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.padding(top = 5.dp).size(8.dp)
                    .background(if (notification.isRead) Muted else Silver, CircleShape)
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(notification.title, color = Cream, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                if (!notification.body.isNullOrBlank()) {
                    Text(notification.body, color = Color(0xFFB7B9C0), fontSize = 10.sp, lineHeight = 16.sp, textAlign = TextAlign.Start)
                }
                Text(shortDate(notification.createdAt), color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start)
            }
        }
    }
}

@Composable
private fun FilePickerField(file: PickedFile?, onPick: () -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (file == null) {
            SecondaryButton("إرفاق ملف PDF أو صورة") { onPick() }
        } else {
            Row(Modifier.fillMaxWidth().background(Color(0xFF23262C), RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(fileType(file.mimeType), color = Silver, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.background(Silver.copy(alpha = 0.12f), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 4.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(file.name, color = Cream, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Start)
                    Text(formatSize(file.size), color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start)
                }
                Text("حذف", color = Danger, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClear() })
            }
        }
    }
}

// ============================================================
//  Cases
// ============================================================
@Composable
private fun CasesScreen(
    repository: LawRepository,
    data: PortalData,
    isAdmin: Boolean,
    loading: Boolean,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onOpenCase: (CaseRecord) -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var number by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var court by remember { mutableStateOf("") }
    var judge by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf("0") }
    var status by remember { mutableStateOf("active") }
    var type by remember { mutableStateOf("other") }
    var clientId by remember { mutableStateOf("") }
    var plaintiff by remember { mutableStateOf("") }
    var defendant by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clients = data.clients
    val filtered = data.cases.filter { c ->
        (filter == "all" || c.status == filter) &&
            (search.isBlank() || c.title.contains(search, true) || c.caseNumber.contains(search, true) || (c.clientName ?: "").contains(search, true))
    }

    PageColumn {
        Header("القضايا", "سجل ودليل القضايا")
        SectionBanner(data.cases.size.twoDigits(), "إجمالي القضايا", "${data.cases.count { it.status == "active" }} نشطة · ${data.cases.count { it.status == "closed" }} مغلقة")

        if (isAdmin) {
            if (clients.isEmpty()) {
                EmptyState("أضف موكلًا أولًا من نافذة الموكلين ثم يمكنك تسجيل قضية.")
            } else {
                PrimaryButton(if (showAdd) "إغلاق النموذج" else "إضافة قضية جديدة") { showAdd = !showAdd }
            }
        }

        if (showAdd && isAdmin && clients.isNotEmpty()) {
            InputCard {
                ChoiceField("الموكل", clients.map { it.id to (it.fullName.ifBlank { it.username.orEmpty() }) }, clientId.ifBlank { clients.first().id }) { clientId = it }
                AppField(number, { number = it }, "رقم القضية")
                AppField(title, { title = it }, "عنوان القضية")
                ChoiceField("نوع القضية", listOf("commercial" to "تجارية", "civil" to "مدنية", "criminal" to "جزائية", "family" to "أحوال شخصية", "labor" to "عمالية", "administrative" to "إدارية", "other" to "أخرى"), type) { type = it }
                AppField(plaintiff, { plaintiff = it }, "اسم المدعي")
                AppField(defendant, { defendant = it }, "اسم المدعى عليه")
                AppField(court, { court = it }, "المحكمة")
                AppField(judge, { judge = it }, "القاضي (اختياري)")
                StatusChips(listOf("active" to "نشطة", "pending" to "قيد الانتظار", "on_hold" to "موقوفة", "closed" to "مغلقة"), status) { status = it }
                AppField(progress, { progress = it.filter { ch -> ch.isDigit() } }, "نسبة التقدم 0-100", KeyboardType.Number)
                AppField(description, { description = it }, "وصف القضية", singleLine = false)
                PrimaryButton(if (busy) "جارٍ الحفظ..." else "حفظ القضية", enabled = !busy && number.isNotBlank() && title.isNotBlank()) {
                    busy = true
                    val targetClientId = clientId.ifBlank { clients.first().id }
                    val caseNumber = number.trim()
                    val caseType = type
                    val plaintiffName = plaintiff.trim()
                    val defendantName = defendant.trim()
                    scope.launch {
                        runCatching {
                            repository.createCase(caseNumber, title, court, status, targetClientId, caseType, description, judge, progress.toIntOrNull() ?: 0, plaintiffName, defendantName)
                        }.onSuccess {
                            onMessage("تم حفظ القضية بنجاح.")
                            val phone = clients.firstOrNull { it.id == targetClientId }?.phone
                            sendClientSms(context, phone, smsCaseOpened(caseNumber, caseType, plaintiffName, defendantName), onMessage)
                            number = ""; title = ""; court = ""; judge = ""; description = ""; progress = "0"; status = "active"; plaintiff = ""; defendant = ""; showAdd = false
                            onRefresh()
                        }.onFailure { onMessage(friendlyError(it)) }
                        busy = false
                    }
                }
            }
        }

        SearchField(search, { search = it }, "بحث برقم أو عنوان القضية أو الموكل")
        FilterChips(listOf("all" to "الكل", "active" to "نشطة", "pending" to "قيد الانتظار", "closed" to "مغلقة"), filter) { filter = it }

        if (!loading && filtered.isEmpty()) EmptyState("لا توجد قضايا مطابقة.")
        filtered.forEach { case -> CaseRow(case) { onOpenCase(case) } }
    }
}

@Composable
private fun CaseDetailScreen(
    repository: LawRepository,
    data: PortalData,
    caseId: String,
    isAdmin: Boolean,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSub: (String) -> Unit
) {
    val case = data.cases.firstOrNull { it.id == caseId }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showHearing by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("09:00") }
    var room by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var judge by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }
    var confirmDeleteCase by remember { mutableStateOf(false) }
    var editHearing by remember { mutableStateOf<HearingRecord?>(null) }

    PageColumn {
        Header("ملف القضية", case?.caseNumber ?: "القضية", onBack)
        if (case == null) {
            EmptyState("تعذر العثور على القضية.")
            return@PageColumn
        }

        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Border)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(case.title, color = Cream, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
                Text(statusLabel(case.status), color = if (case.status == "active") Silver else Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Spacer(Modifier.height(2.dp))
                InfoRow("الموكل", case.clientName ?: "—")
                InfoRow("النوع", caseTypeLabel(case.caseType))
                if (!case.plaintiff.isNullOrBlank()) InfoRow("المدعي", case.plaintiff)
                if (!case.defendant.isNullOrBlank()) InfoRow("المدعى عليه", case.defendant)
                InfoRow("المحكمة", case.court ?: "—")
                InfoRow("القاضي", case.judge ?: "—")
                InfoRow("التقدم", "${case.progress}%")
                if (!case.description.isNullOrBlank()) InfoRow("الوصف", case.description)
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { case.progress.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth().height(5.dp), color = Silver, trackColor = Color(0xFF33373E))
            }
        }

        if (isAdmin) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(if (showHearing) "إغلاق" else "إضافة جلسة", modifier = Modifier.weight(1f)) { showHearing = !showHearing }
                OutlinedButton(
                    onClick = { confirmArchive = true },
                    modifier = Modifier.weight(1f).height(46.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC9CED6)),
                    shape = RoundedCornerShape(13.dp)
                ) { Text("أرشفة القضية", fontWeight = FontWeight.Bold) }
            }
            if (data.can("delete")) {
                OutlinedButton(
                    onClick = { confirmDeleteCase = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                    shape = RoundedCornerShape(13.dp)
                ) { Text("حذف القضية نهائيًا", fontWeight = FontWeight.Bold) }
            }
        }

        if (showHearing && isAdmin) {
            InputCard {
                AppField(date, { date = it }, "التاريخ (YYYY-MM-DD)")
                AppField(time, { time = it }, "الوقت (HH:MM)")
                AppField(room, { room = it }, "القاعة / المكان")
                AppField(judge, { judge = it }, "القاضي (اختياري)")
                AppField(purpose, { purpose = it }, "سبب الجلسة")
                AppField(outcome, { outcome = it }, "القرار / نتيجة الجلسة (اختياري)", singleLine = false)
                PrimaryButton(if (busy) "..." else "حفظ الجلسة", enabled = !busy && date.isNotBlank() && time.isNotBlank()) {
                    busy = true
                    val scheduledAt = "${date.trim()}T${time.trim()}:00"
                    val hearingNo = data.hearings.count { it.caseId == case.id } + 1
                    scope.launch {
                        runCatching { repository.createHearing(case.id, scheduledAt, room, purpose, judge, outcome) }
                            .onSuccess {
                                onMessage("تمت إضافة الجلسة.")
                                val phone = data.clients.firstOrNull { it.id == case.clientId }?.phone
                                sendClientSms(context, phone, smsHearing(case.caseNumber, hearingNo, scheduledAt), onMessage)
                                showHearing = false; date = ""; room = ""; purpose = ""; judge = ""; outcome = ""; onRefresh()
                            }
                            .onFailure { onMessage(friendlyError(it)) }
                        busy = false
                    }
                }
            }
        }

        SectionTitle("جلسات القضية", "التقويم") { if (isAdmin) onOpenSub("calendar") }
        val hearings = data.hearings.filter { it.caseId == case.id }
        if (hearings.isEmpty()) {
            EmptyState("لا توجد جلسات لهذه القضية.")
        } else {
            hearings.forEach { hearing ->
                HearingCard(hearing, isAdmin, case = case) { if (isAdmin && data.can("edit")) editHearing = hearing }
            }
        }

        SectionTitle("مستندات القضية")
        val docs = data.documents.filter { it.caseId == case.id }
        if (docs.isEmpty()) EmptyState("لا توجد مستندات مرتبطة بهذه القضية.") else docs.forEach { DocumentCard(repository, it, isAdmin, onMessage, canDelete = data.can("delete")) { } }

        SectionTitle("الملف المالي")
        val invoices = data.invoices.filter { it.clientId == case.clientId }
        if (invoices.isEmpty()) EmptyState("لا توجد فواتير لهذا الموكل.") else invoices.forEach { InvoiceCard(repository, it, isAdmin, onMessage, onRecordPayment = {}, canDelete = data.can("delete")) }
    }

    editHearing?.let { hearing ->
        HearingEditDialog(
            hearing = hearing,
            onDismiss = { editHearing = null },
            onSave = { date, time, room, purpose, judge, status, outcome, nextSteps ->
                scope.launch {
                    runCatching {
                        repository.updateHearing(
                            hearing.id, "${date.trim()}T${time.trim()}:00",
                            room, purpose, judge, status, outcome, nextSteps
                        )
                    }
                        .onSuccess { onMessage("تم تحديث بيانات الجلسة."); editHearing = null; onRefresh() }
                        .onFailure { onMessage(friendlyError(it)) }
                }
            },
            onDelete = if (data.can("delete")) {
                {
                    scope.launch {
                        runCatching { repository.deleteHearing(hearing.id) }
                            .onSuccess { onMessage("تم حذف الجلسة."); editHearing = null; onRefresh() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }
            } else null
        )
    }

    if (confirmDeleteCase && case != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCase = false },
            title = { Text("حذف القضية", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف القضية «${case.title}» وكل جلساتها نهائيًا. المستندات والفواتير المرتبطة تبقى في ملف الموكل. لا يمكن التراجع.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteCase = false
                    scope.launch {
                        runCatching { repository.deleteCase(case.id) }
                            .onSuccess { onMessage("تم حذف القضية."); onRefresh(); onBack() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteCase = false }) { Text("إلغاء", color = Muted) } }
        )
    }

    if (confirmArchive && case != null) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("أرشفة القضية", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم نقل القضية إلى الأرشيف مع الاحتفاظ بنسخة كاملة منها.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmArchive = false
                    scope.launch {
                        runCatching { repository.archiveCase(case.id, "أرشفة من التطبيق") }
                            .onSuccess { onMessage("تمت أرشفة القضية."); onRefresh(); onBack() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("أرشفة", color = Color(0xFFC9CED6), fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("إلغاء", color = Muted) } }
        )
    }
}

// ============================================================
//  Clients
// ============================================================
@Composable
private fun ClientsScreen(
    repository: LawRepository,
    data: PortalData,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onOpenClient: (Profile) -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val filtered = data.clients.filter {
        search.isBlank() || it.fullName.contains(search, true) || (it.phone ?: "").contains(search, true) || (it.username ?: "").contains(search, true)
    }

    PageColumn {
        Header("الموكلون", "دليل الموكلين")
        SectionBanner(data.clients.size.twoDigits(), "إجمالي الموكلين", "يمكنك إنشاء حساب موكل معتمد مباشرة")
        PrimaryButton(if (showAdd) "إغلاق النموذج" else "إضافة موكل جديد") { showAdd = !showAdd }

        if (showAdd) {
            InputCard {
                Text("بيانات الموكل", color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                AppField(fullName, { fullName = it }, "اسم الموكل الكامل")
                AppField(username, { username = it }, "اسم المستخدم للدخول")
                AppField(phone, { phone = it }, "رقم الجوال", KeyboardType.Phone)
                AppField(password, { password = it }, "كلمة المرور", KeyboardType.Password)
                Text("كلمة المرور: 4 أحرف على الأقل", color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start)
                AppField(code, { code = it }, "رقم/كود الملف (اختياري)")
                AppField(notes, { notes = it }, "ملاحظات (اختياري)", singleLine = false)
                PrimaryButton(if (busy) "جارٍ الإنشاء..." else "إنشاء حساب الموكل", enabled = !busy && fullName.isNotBlank() && username.trim().length >= 3 && phone.trim().length >= 7 && password.length >= 4) {
                    busy = true
                    scope.launch {
                        runCatching { repository.adminCreateClient(fullName, username, phone, password) }
                            .onSuccess { newId ->
                                if ((code.isNotBlank() || notes.isNotBlank()) && newId.isNotBlank()) {
                                    runCatching { repository.adminUpdateClient(newId, fullName, username, phone, code, notes) }
                                }
                                onMessage("تم إنشاء حساب الموكل واعتماده.")
                                fullName = ""; username = ""; phone = ""; password = ""; code = ""; notes = ""; showAdd = false
                                onRefresh()
                            }
                            .onFailure { onMessage(friendlyError(it)) }
                        busy = false
                    }
                }
            }
        }

        SearchField(search, { search = it }, "بحث بالاسم أو الجوال أو اسم المستخدم")
        if (filtered.isEmpty()) EmptyState("لا يوجد موكلون مطابقون.")
        filtered.forEach { ClientRow(it) { onOpenClient(it) } }
    }
}

@Composable
private fun ClientDetailScreen(
    repository: LawRepository,
    data: PortalData,
    clientId: String,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSub: (String) -> Unit
) {
    val client = data.clients.firstOrNull { it.id == clientId }
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf(false) }
    var fullName by remember(clientId) { mutableStateOf(client?.fullName.orEmpty()) }
    var username by remember(clientId) { mutableStateOf(client?.username.orEmpty()) }
    var phone by remember(clientId) { mutableStateOf(client?.phone.orEmpty()) }
    var code by remember(clientId) { mutableStateOf(client?.clientCode.orEmpty()) }
    var notes by remember(clientId) { mutableStateOf(client?.notes.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    PageColumn {
        Header("ملف الموكل", client?.fullName ?: "الموكل", onBack)
        if (client == null) {
            EmptyState("تعذر العثور على الموكل.")
            return@PageColumn
        }

        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Border)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(client.fullName.ifBlank { client.username.orEmpty() }, color = Cream, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
                InfoRow("اسم المستخدم", client.username ?: "—")
                InfoRow("الجوال", client.phone ?: "—")
                InfoRow("كود الملف", client.clientCode ?: "—")
                InfoRow("ملاحظات", client.notes ?: "—")
                InfoRow("الحالة", if (client.status == "approved") "معتمد" else client.status)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (data.can("edit")) {
                SecondaryButton(if (edit) "إغلاق" else "تعديل البيانات", modifier = Modifier.weight(1f)) { edit = !edit }
            }
            if (data.can("delete")) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f).height(46.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                    shape = RoundedCornerShape(13.dp)
                ) { Text("حذف الموكل", fontWeight = FontWeight.Bold) }
            }
        }

        if (edit) {
            InputCard {
                AppField(fullName, { fullName = it }, "الاسم")
                AppField(username, { username = it }, "اسم المستخدم")
                AppField(phone, { phone = it }, "رقم الجوال", KeyboardType.Phone)
                AppField(code, { code = it }, "كود الملف")
                AppField(notes, { notes = it }, "ملاحظات", singleLine = false)
                PrimaryButton(if (busy) "..." else "حفظ التعديلات", enabled = !busy) {
                    busy = true
                    scope.launch {
                        runCatching { repository.adminUpdateClient(client.id, fullName, username, phone, code, notes) }
                            .onSuccess { onMessage("تم تحديث بيانات الموكل."); edit = false; onRefresh() }
                            .onFailure { onMessage(friendlyError(it)) }
                        busy = false
                    }
                }
            }
        }

        SectionTitle("قضايا الموكل")
        val cases = data.cases.filter { it.clientId == client.id }
        if (cases.isEmpty()) EmptyState("لا توجد قضايا مسجلة.") else cases.forEach { CaseRow(it) { } }

        SectionTitle("المستندات")
        val docs = data.documents.filter { it.clientId == client.id || it.clientName == client.fullName }
        if (docs.isEmpty()) EmptyState("لا توجد مستندات.") else docs.take(8).forEach { DocumentCard(repository, it, true, onMessage, canDelete = data.can("delete")) { } }

        SectionTitle("الملف المالي")
        FinanceContent(
            repository = repository,
            data = data,
            clientIdFilter = client.id,
            onRefresh = onRefresh,
            onMessage = onMessage
        )

        SectionTitle("الاستشارات")
        val consultations = data.consultations.filter { it.clientId == client.id }
        if (consultations.isEmpty()) {
            EmptyState("لا توجد استشارات.")
        } else {
            consultations.forEach { ConsultationCard(it, repository, isAdmin = true, onMessage = onMessage) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف الموكل", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف حساب «${client?.fullName}» نهائيًا إن لم تكن لديه قضايا أو مستندات أو فواتير.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val id = client?.id ?: return@TextButton
                    scope.launch {
                        runCatching { repository.adminDeleteClient(id) }
                            .onSuccess { onMessage("تم حذف الموكل."); onRefresh(); onBack() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء", color = Muted) } }
        )
    }
}

// ============================================================
//  Documents
// ============================================================
@Composable
private fun DocumentsScreen(
    repository: LawRepository,
    data: PortalData,
    isAdmin: Boolean,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("all") }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("other") }
    var caseId by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf("to_client") }
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0f) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { readPickedFile(context, uri) }
                    .onSuccess { picked = it }
                    .onFailure { onMessage("تعذر قراءة الملف المحدد.") }
            }
        }
    }

    val list = data.documents.filter {
        filter == "all" || it.direction == filter
    }

    PageColumn {
        Header("المستندات", if (isAdmin) "الملفات والأرشيف الإلكتروني" else "ملفاتك المرسلة والمستلمة")
        SectionBanner(data.documents.size.twoDigits(), "ملف محفوظ", "PDF وصور — محفوظة بأمان في قاعدة البيانات")
        PrimaryButton(if (showAdd) "إغلاق" else if (isAdmin) "إضافة مستند" else "إرسال ملف إلى مدير النظام") { showAdd = !showAdd }

        if (showAdd) {
            InputCard {
                AppField(title, { title = it }, "عنوان المستند")
                ChoiceField("التصنيف", listOf("contract" to "عقد", "memo" to "مذكرة", "power_of_attorney" to "توكيل", "judgment" to "حكم", "notice" to "إنذار", "evidence" to "دليل", "invoice" to "فاتورة", "other" to "أخرى"), category) { category = it }
                if (isAdmin) {
                    ChoiceField("الموكل", data.clients.map { it.id to (it.fullName.ifBlank { it.username.orEmpty() }) }, clientId.ifBlank { data.clients.firstOrNull()?.id.orEmpty() }) { clientId = it }
                    val clientCases = data.cases.filter { it.clientId == (clientId.ifBlank { data.clients.firstOrNull()?.id }) }
                    ChoiceField("القضية (اختياري)", listOf("" to "بدون قضية") + clientCases.map { it.id to "${it.title} (${it.caseNumber})" }, caseId) { caseId = it }
                    StatusChips(listOf("to_client" to "إلى الموكل", "to_admin" to "من الموكل"), direction) { direction = it }
                }
                FilePickerField(picked, onPick = { picker.launch(arrayOf("application/pdf", "image/*")) }, onClear = { picked = null })
                if (busy) {
                    UploadProgressButton(progress = uploadProgress, text = "جارٍ الرفع...")
                } else {
                    PrimaryButton("حفظ المستند", enabled = title.isNotBlank() && picked != null) {
                        uploadProgress = 0f
                        busy = true
                        scope.launch {
                            runCatching {
                                repository.createDocument(
                                    title = title,
                                    category = category,
                                    caseId = caseId.ifBlank { null },
                                    targetClientId = if (isAdmin) clientId.ifBlank { data.clients.firstOrNull()?.id } else null,
                                    direction = if (isAdmin) direction else "to_admin",
                                    file = picked,
                                    onProgress = { uploadProgress = (it * 100).toInt() / 100f }
                                )
                            }.onSuccess {
                                onMessage("تم حفظ المستند بنجاح.")
                                if (isAdmin && picked != null && DriveVault.isLinked(context)) {
                                    val mirror = picked!!
                                    val ownerId = clientId.ifBlank { data.clients.firstOrNull()?.id }
                                    val ownerName = data.clients.firstOrNull { it.id == ownerId }?.fullName ?: "بدون موكل"
                                    scope.launch(Dispatchers.IO) {
                                        DriveVault.save(context, "${title.trim()} - $ownerName", mirror.mimeType, mirror.bytes)
                                    }
                                }
                                title = ""; category = "other"; caseId = ""; picked = null; showAdd = false
                                onRefresh()
                            }.onFailure { onMessage(friendlyError(it)) }
                            busy = false
                        }
                    }
                }
            }
        }

        FilterChips(
            if (isAdmin) listOf("all" to "الكل", "to_client" to "الصادرة", "to_admin" to "الواردة") else listOf("all" to "الكل", "to_admin" to "المرسلة", "to_client" to "المستلمة"),
            filter
        ) { filter = it }

        if (list.isEmpty()) EmptyState("لا توجد مستندات بعد.")
        list.forEach { doc -> DocumentCard(repository, doc, isAdmin, onMessage, canDelete = data.can("delete")) { onRefresh() } }
    }
}

@Composable
private fun DocumentCard(
    repository: LawRepository,
    doc: DocumentRecord,
    isAdmin: Boolean,
    onMessage: (String) -> Unit,
    canDelete: Boolean = isAdmin,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fileType(doc.mimeType), color = Silver, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.background(Silver.copy(alpha = 0.12f), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 4.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(doc.title, color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                    Text(
                        listOfNotNull(doc.clientName, categoryLabel(doc.category), formatSize(doc.sizeBytes), shortDate(doc.createdAt)).joinToString(" · "),
                        color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start
                    )
                }
                Text(if (doc.direction == "to_admin") "واردة" else "صادرة", color = if (doc.direction == "to_admin") Mint else Silver, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (doc.storagePath != null) {
                    SecondaryButton("فتح الملف", modifier = Modifier.weight(1f)) {
                        scope.launch {
                            runCatching {
                                openStorageFile(context, repository, doc.storagePath, doc.fileName ?: doc.title, doc.mimeType)
                            }.onFailure { onMessage(friendlyError(it)) }
                        }
                    }
                }
                if (isAdmin) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching { repository.archiveDocument(doc.id, "أرشفة من التطبيق") }
                                    .onSuccess { onMessage("تمت أرشفة المستند."); onChanged() }
                                    .onFailure { onMessage(friendlyError(it)) }
                            }
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC9CED6)),
                        shape = RoundedCornerShape(13.dp)
                    ) { Text("أرشفة", fontWeight = FontWeight.Bold) }
                }
            }
            if (canDelete) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                    shape = RoundedCornerShape(13.dp)
                ) { Text("حذف المستند", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف المستند", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف «${doc.title}» نهائيًا مع ملفه المحفوظ. لا يمكن التراجع عن العملية.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { repository.deleteDocument(doc.id, doc.storagePath) }
                            .onSuccess { onMessage("تم حذف المستند."); onChanged() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء", color = Muted) } }
        )
    }
}

// ============================================================
//  Sessions / calendar
// ============================================================
@Composable
private fun SessionsScreen(data: PortalData, isAdmin: Boolean) {
    PageColumn {
        Header("الجلسات والقرارات", "جلسات قضاياك وقراراتها")
        val hearings = data.hearings.sortedBy { it.scheduledAt }
        if (hearings.isEmpty()) EmptyState("لا توجد جلسات بعد.")
        hearings.forEach { HearingCard(it, isAdmin, case = data.cases.firstOrNull { c -> c.id == it.caseId }) {} }
    }
}

// ============================================================
//  Agenda
// ============================================================
@Composable
private fun AgendaScreen(
    repository: LawRepository,
    data: PortalData,
    isAdmin: Boolean,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = remember { Calendar.getInstance() }
    var year by remember { mutableStateOf(today.get(Calendar.YEAR)) }
    var month by remember { mutableStateOf(today.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableStateOf(today.get(Calendar.DAY_OF_MONTH)) }
    var decisionFor by remember { mutableStateOf<HearingRecord?>(null) }

    val monthStart = remember(year, month) {
        Calendar.getInstance().apply {
            clear()
            set(year, month, 1)
        }
    }
    val daysInMonth = monthStart.getActualMaximum(Calendar.DAY_OF_MONTH)
    val leading = monthStart.get(Calendar.DAY_OF_WEEK) - 1
    val monthKey = String.format(Locale.US, "%04d-%02d", year, month + 1)
    val todayKey = String.format(Locale.US, "%04d-%02d-%02d", today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH))
    val selectedKey = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, selectedDay)
    val monthHearings = data.hearings.filter { it.scheduledAt.take(7) == monthKey }
    val byDay = monthHearings.groupBy { it.scheduledAt.take(10) }
    val selectedHearings = byDay[selectedKey].orEmpty().sortedBy { it.scheduledAt }
    val cells: List<Int?> = List(leading) { null } + (1..daysInMonth).toList()

    fun shiftMonth(delta: Int) {
        val shifted = Calendar.getInstance().apply {
            clear()
            set(year, month, 1)
            add(Calendar.MONTH, delta)
        }
        year = shifted.get(Calendar.YEAR)
        month = shifted.get(Calendar.MONTH)
        selectedDay = 1
    }

    PageColumn {
        Header("الأجندة", "المواعيد والجلسات والتنبيهات", onBack)

        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, Border)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "‹", color = Silver, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.size(36.dp).clickable { shiftMonth(1) }, textAlign = TextAlign.Center
                    )
                    Text(
                        "${monthName(month + 1)} $year",
                        color = Cream, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center
                    )
                    Text(
                        "›", color = Silver, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.size(36.dp).clickable { shiftMonth(-1) }, textAlign = TextAlign.Center
                    )
                }

                Row(Modifier.fillMaxWidth()) {
                    listOf("ح", "ن", "ث", "ر", "خ", "ج", "س").forEach { label ->
                        Text(label, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }

                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        week.forEach { day ->
                            if (day == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val key = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                                val hasEvents = byDay.containsKey(key)
                                val isSelected = day == selectedDay
                                val isToday = key == todayKey
                                Column(
                                    modifier = Modifier.weight(1f).padding(2.dp)
                                        .background(if (isSelected) Silver else Color.Transparent, RoundedCornerShape(11.dp))
                                        .border(1.dp, if (isToday && !isSelected) Silver.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(11.dp))
                                        .clickable { selectedDay = day }
                                        .padding(vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        day.toString(),
                                        color = if (isSelected) Background else Cream,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.Normal
                                    )
                                    Box(
                                        Modifier.padding(top = 2.dp).size(4.dp)
                                            .background(
                                                if (!hasEvents) Color.Transparent else if (isSelected) Background else Mint,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        SectionTitle("مواعيد ${selectedDay} ${monthName(month + 1)}")
        if (selectedHearings.isEmpty()) {
            EmptyState("لا توجد مواعيد في هذا اليوم. اختر يومًا آخر من الأجندة.")
        } else {
            selectedHearings.forEach { hearing ->
                AgendaEventCard(hearing, isAdmin, case = data.cases.firstOrNull { c -> c.id == hearing.caseId }) { if (isAdmin) decisionFor = hearing }
            }
        }

        SectionTitle("مواعيد الشهر", "${monthHearings.size.twoDigits()} موعد")
        if (monthHearings.isEmpty()) {
            EmptyState("لا توجد جلسات مسجلة في هذا الشهر.")
        } else {
            monthHearings.sortedBy { it.scheduledAt }.forEach { hearing ->
                AgendaEventCard(hearing, isAdmin, case = data.cases.firstOrNull { c -> c.id == hearing.caseId }) { if (isAdmin) decisionFor = hearing }
            }
        }
    }

    decisionFor?.let { hearing ->
        HearingDecisionDialog(
            hearing = hearing,
            onDismiss = { decisionFor = null },
            onSave = { o, n, s ->
                scope.launch {
                    runCatching { repository.updateHearingOutcome(hearing.id, o, n, s) }
                        .onSuccess { onMessage("تم تحديث قرار الجلسة."); decisionFor = null; onRefresh() }
                        .onFailure { onMessage(friendlyError(it)) }
                }
            }
        )
    }
}

@Composable
private fun AgendaEventCard(hearing: HearingRecord, isAdmin: Boolean, case: CaseRecord? = null, onClick: () -> Unit) {
    val (day, month, time) = splitDate(hearing.scheduledAt)
    val tag = agendaTag(hearing.scheduledAt)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = isAdmin, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Surface),
        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Border)
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.size(52.dp, 60.dp).background(Color(0xFF23262C), RoundedCornerShape(13.dp)),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(day, color = Silver, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(month, color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(hearing.caseTitle ?: case?.title ?: hearing.purpose ?: "جلسة", color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                val caseLine = listOfNotNull(
                    case?.caseNumber?.takeIf { it.isNotBlank() }?.let { "القضية: $it" },
                    case?.court?.takeIf { it.isNotBlank() }?.let { "المحكمة: $it" }
                ).joinToString(" · ")
                if (caseLine.isNotBlank()) Text(caseLine, color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                Text("القاعة: ${hearing.courtroom ?: "—"} · $time · ${statusLabel(hearing.status)}", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.judge.isNullOrBlank()) Text("القاضي: ${hearing.judge}", color = Color(0xFFD9DCE1), fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.outcome.isNullOrBlank()) Text("القرار: ${hearing.outcome}", color = Mint, fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.nextSteps.isNullOrBlank()) Text("التالي: ${hearing.nextSteps}", color = Color(0xFFAAB0B9), fontSize = 10.sp, textAlign = TextAlign.Start)
            }
            if (tag.isNotBlank()) {
                Text(
                    tag, color = if (tag == "اليوم") Background else Silver, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(if (tag == "اليوم") Silver else Silver.copy(alpha = 0.13f), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun agendaTag(iso: String): String {
    val dateKey = iso.take(10)
    val diff = dayDifference(dateKey) ?: return ""
    return when {
        diff == 0 -> "اليوم"
        diff == 1 -> "غدًا"
        diff == -1 -> "أمس"
        diff > 1 -> "بعد $diff أيام"
        diff < -1 -> "متأخر"
        else -> ""
    }
}

private fun dayDifference(dateKey: String): Int? {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val target = runCatching { format.parse(dateKey) }.getOrNull() ?: return null
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val targetDay = Calendar.getInstance().apply {
        time = target
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return ((targetDay.timeInMillis - today.timeInMillis) / 86_400_000L).toInt()
}

@Composable
private fun CalendarScreen(
    repository: LawRepository,
    data: PortalData,
    loading: Boolean,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var caseId by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("09:00") }
    var room by remember { mutableStateOf("") }
    var judge by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var decisionFor by remember { mutableStateOf<HearingRecord?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    PageColumn {
        Header("التقويم القضائي", "الجلسات والمواعيد والقرارات", onBack)
        PrimaryButton(if (showAdd) "إغلاق" else "إضافة جلسة", enabled = data.cases.isNotEmpty()) { showAdd = !showAdd }
        if (data.cases.isEmpty()) EmptyState("أضف قضية أولًا من نافذة القضايا.")

        if (showAdd && data.cases.isNotEmpty()) {
            InputCard {
                ChoiceField("القضية", data.cases.map { it.id to "${it.title} (${it.caseNumber})" }, caseId.ifBlank { data.cases.first().id }) { caseId = it }
                AppField(date, { date = it }, "التاريخ (YYYY-MM-DD)")
                AppField(time, { time = it }, "الوقت (HH:MM)")
                AppField(room, { room = it }, "القاعة / المكان")
                AppField(judge, { judge = it }, "القاضي (اختياري)")
                AppField(purpose, { purpose = it }, "سبب الجلسة")
                AppField(outcome, { outcome = it }, "القرار (اختياري)", singleLine = false)
                PrimaryButton(if (busy) "..." else "حفظ الجلسة", enabled = !busy && date.isNotBlank() && time.isNotBlank()) {
                    busy = true
                    val targetCase = data.cases.firstOrNull { it.id == caseId.ifBlank { data.cases.first().id } }
                    val scheduledAt = "${date.trim()}T${time.trim()}:00"
                    val hearingNo = data.hearings.count { it.caseId == targetCase?.id } + 1
                    scope.launch {
                        runCatching {
                            repository.createHearing(targetCase?.id ?: return@runCatching false, scheduledAt, room, purpose, judge, outcome)
                        }.onSuccess {
                            onMessage("تمت إضافة الجلسة.")
                            if (targetCase != null) {
                                val phone = data.clients.firstOrNull { it.id == targetCase.clientId }?.phone
                                sendClientSms(context, phone, smsHearing(targetCase.caseNumber, hearingNo, scheduledAt), onMessage)
                            }
                            date = ""; room = ""; purpose = ""; judge = ""; outcome = ""; showAdd = false
                            onRefresh()
                        }.onFailure { onMessage(friendlyError(it)) }
                        busy = false
                    }
                }
            }
        }

        if (!loading && data.hearings.isEmpty()) EmptyState("لا توجد جلسات مضافة بعد.")
        data.hearings.forEach { hearing ->
            HearingCard(hearing, true, case = data.cases.firstOrNull { c -> c.id == hearing.caseId }) { decisionFor = hearing }
        }
    }

    decisionFor?.let { hearing ->
        HearingDecisionDialog(
            hearing = hearing,
            onDismiss = { decisionFor = null },
            onSave = { o, n, s ->
                scope.launch {
                    runCatching { repository.updateHearingOutcome(hearing.id, o, n, s) }
                        .onSuccess { onMessage("تم تحديث قرار الجلسة."); decisionFor = null; onRefresh() }
                        .onFailure { onMessage(friendlyError(it)) }
                }
            }
        )
    }
}

@Composable
private fun HearingDecisionDialog(
    hearing: HearingRecord,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var outcome by remember { mutableStateOf(hearing.outcome.orEmpty()) }
    var nextSteps by remember { mutableStateOf(hearing.nextSteps.orEmpty()) }
    var status by remember { mutableStateOf(hearing.status) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("قرار الجلسة", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hearing.caseTitle ?: "جلسة", color = Silver, fontSize = 12.sp)
                AppField(outcome, { outcome = it }, "القرار / النتيجة", singleLine = false)
                AppField(nextSteps, { nextSteps = it }, "الخطوات القادمة", singleLine = false)
                StatusChips(listOf("scheduled" to "مجدولة", "postponed" to "مؤجلة", "completed" to "مكتملة", "cancelled" to "ملغاة"), status) { status = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(outcome, nextSteps, status) }) { Text("حفظ", color = Silver, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Muted) } }
    )
}

@Composable
private fun HearingEditDialog(
    hearing: HearingRecord,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var date by remember(hearing.id) { mutableStateOf(hearing.scheduledAt.take(10)) }
    var time by remember(hearing.id) {
        mutableStateOf(if (hearing.scheduledAt.length >= 16) hearing.scheduledAt.substring(11, 16) else "09:00")
    }
    var room by remember(hearing.id) { mutableStateOf(hearing.courtroom.orEmpty()) }
    var purpose by remember(hearing.id) { mutableStateOf(hearing.purpose.orEmpty()) }
    var judge by remember(hearing.id) { mutableStateOf(hearing.judge.orEmpty()) }
    var status by remember(hearing.id) { mutableStateOf(hearing.status) }
    var outcome by remember(hearing.id) { mutableStateOf(hearing.outcome.orEmpty()) }
    var nextSteps by remember(hearing.id) { mutableStateOf(hearing.nextSteps.orEmpty()) }
    var confirmDelete by remember(hearing.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل الجلسة", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(hearing.caseTitle ?: "جلسة", color = Silver, fontSize = 12.sp, textAlign = TextAlign.Start)
                AppField(date, { date = it }, "التاريخ (YYYY-MM-DD)")
                AppField(time, { time = it }, "الوقت (HH:MM)")
                AppField(room, { room = it }, "القاعة / المكان")
                AppField(judge, { judge = it }, "القاضي")
                AppField(purpose, { purpose = it }, "سبب الجلسة")
                StatusChips(
                    listOf("scheduled" to "مجدولة", "postponed" to "مؤجلة", "completed" to "مكتملة", "cancelled" to "ملغاة"),
                    status
                ) { status = it }
                AppField(outcome, { outcome = it }, "القرار / نتيجة الجلسة", singleLine = false)
                AppField(nextSteps, { nextSteps = it }, "الخطوات القادمة", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(
                enabled = date.isNotBlank() && time.isNotBlank(),
                onClick = { onSave(date, time, room, purpose, judge, status, outcome, nextSteps) }
            ) { Text("حفظ التعديلات", color = Silver, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = {
                        if (confirmDelete) onDelete() else confirmDelete = true
                    }) {
                        Text(
                            if (confirmDelete) "تأكيد الحذف" else "حذف الجلسة",
                            color = Danger, fontWeight = FontWeight.Bold
                        )
                    }
                }
                TextButton(onClick = onDismiss) { Text("إلغاء", color = Muted) }
            }
        }
    )
}

@Composable
private fun HearingCard(hearing: HearingRecord, isAdmin: Boolean, case: CaseRecord? = null, onClick: () -> Unit) {
    val (day, month, time) = splitDate(hearing.scheduledAt)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = isAdmin, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Surface),
        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Border)
    ) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(48.dp)) {
                Text(day, color = Silver, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(month, color = Muted, fontSize = 9.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(hearing.caseTitle ?: case?.title ?: hearing.purpose ?: "جلسة", color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                val caseLine = listOfNotNull(
                    case?.caseNumber?.takeIf { it.isNotBlank() }?.let { "القضية: $it" },
                    case?.court?.takeIf { it.isNotBlank() }?.let { "المحكمة: $it" }
                ).joinToString(" · ")
                if (caseLine.isNotBlank()) Text(caseLine, color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                Text("القاعة: ${hearing.courtroom ?: "—"} · $time · ${statusLabel(hearing.status)}", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.judge.isNullOrBlank()) Text("القاضي: ${hearing.judge}", color = Color(0xFFD9DCE1), fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.outcome.isNullOrBlank()) Text("القرار: ${hearing.outcome}", color = Mint, fontSize = 10.sp, textAlign = TextAlign.Start)
                if (!hearing.nextSteps.isNullOrBlank()) Text("التالي: ${hearing.nextSteps}", color = Color(0xFFAAB0B9), fontSize = 10.sp, textAlign = TextAlign.Start)
            }
            if (isAdmin) Text("تعديل", color = Silver, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ============================================================
//  Consultations
// ============================================================
@Composable
private fun ConsultationsScreen(
    repository: LawRepository,
    data: PortalData,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isAdmin = data.can("consultations")
    var mode by remember { mutableStateOf("in_person") }
    var subject by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var replyFor by remember { mutableStateOf<ConsultationRecord?>(null) }
    var deleteFor by remember { mutableStateOf<ConsultationRecord?>(null) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { readPickedFile(context, uri) }
                    .onSuccess { picked = it }
                    .onFailure { onMessage("تعذر قراءة الملف المحدد.") }
            }
        }
    }

    PageColumn {
        Header("الاستشارات", if (isAdmin) "الطلبات الواردة" else "طلب استشارة", onBack)
        if (!isAdmin) {
            InputCard {
                StatusChips(listOf("in_person" to "حضورية", "video" to "مرئية", "written" to "مكتوبة"), mode) { mode = it }
                AppField(subject, { subject = it }, "موضوع الاستشارة")
                AppField(details, { details = it }, "تفاصيل الاستشارة", singleLine = false)
                FilePickerField(picked, onPick = { picker.launch(arrayOf("application/pdf", "image/*")) }, onClear = { picked = null })
                PrimaryButton(if (busy) "جارٍ الإرسال..." else "إرسال طلب الاستشارة", enabled = !busy && subject.isNotBlank()) {
                    busy = true
                    scope.launch {
                        runCatching { repository.requestConsultation(mode, subject, details, picked) }
                            .onSuccess {
                                onMessage("تم إرسال طلب الاستشارة وأُشعر مدير النظام بها.")
                                subject = ""; details = ""; picked = null
                                onRefresh()
                            }
                            .onFailure { onMessage(friendlyError(it)) }
                        busy = false
                    }
                }
            }
        }

        if (data.consultations.isEmpty()) EmptyState("لا توجد استشارات.")
        data.consultations.forEach { consultation ->
            ConsultationCard(
                consultation = consultation,
                repository = repository,
                isAdmin = isAdmin,
                onMessage = onMessage,
                onReply = if (isAdmin && data.can("edit")) { { replyFor = consultation } } else null
            )
            if (isAdmin) {
                if (data.can("edit")) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("confirmed" to "تأكيد", "completed" to "إكمال", "cancelled" to "إلغاء").forEach { (value, label) ->
                        Text(
                            label, color = Silver, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).background(Surface, RoundedCornerShape(9.dp)).border(1.dp, Border, RoundedCornerShape(9.dp))
                                .clickable {
                                    scope.launch {
                                        runCatching { repository.updateConsultationStatus(consultation.id, value) }
                                            .onSuccess { onMessage("تم تحديث حالة الاستشارة."); onRefresh() }
                                            .onFailure { onMessage(friendlyError(it)) }
                                    }
                                }.padding(vertical = 8.dp)
                        )
                    }
                }
                }
                if (data.can("delete")) {
                    Text(
                        "حذف الاستشارة", color = Danger, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(9.dp)).border(1.dp, Danger.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                            .clickable { deleteFor = consultation }.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }

    replyFor?.let { consultation ->
        var replyText by remember(consultation.id) { mutableStateOf(consultation.reply.orEmpty()) }
        AlertDialog(
            onDismissRequest = { replyFor = null },
            title = { Text("الرد على الاستشارة", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(consultation.subject, color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (!consultation.details.isNullOrBlank()) {
                        Text(consultation.details, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    }
                    AppField(replyText, { replyText = it }, "نص الرد / الإفادة", singleLine = false)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = replyText.isNotBlank(),
                    onClick = {
                        scope.launch {
                            runCatching { repository.replyConsultation(consultation.id, replyText) }
                                .onSuccess {
                                    onMessage("تم إرسال الرد إلى الموكل وإشعاره.")
                                    replyFor = null
                                    onRefresh()
                                }
                                .onFailure { onMessage(friendlyError(it)) }
                        }
                    }
                ) { Text("إرسال الرد", color = Silver, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { replyFor = null }) { Text("إلغاء", color = Muted) } }
        )
    }

    deleteFor?.let { consultation ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("حذف الاستشارة", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف الاستشارة «${consultation.subject}» ومرفقها نهائيًا. لا يمكن التراجع.") },
            confirmButton = {
                TextButton(onClick = {
                    val target = consultation
                    deleteFor = null
                    scope.launch {
                        runCatching { repository.deleteConsultation(target.id, target.attachmentPath) }
                            .onSuccess { onMessage("تم حذف الاستشارة."); onRefresh() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteFor = null }) { Text("إلغاء", color = Muted) } }
        )
    }
}

@Composable
private fun ConsultationCard(
    consultation: ConsultationRecord,
    repository: LawRepository,
    isAdmin: Boolean = false,
    onMessage: (String) -> Unit,
    onReply: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(consultation.subject, color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                Text(statusLabel(consultation.status), color = Silver, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                listOfNotNull(consultation.clientName, modeLabel(consultation.mode), shortDate(consultation.createdAt ?: "")).joinToString(" · "),
                color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start
            )
            if (!consultation.details.isNullOrBlank()) Text(consultation.details, color = Color(0xFFB7B9C0), fontSize = 10.sp, textAlign = TextAlign.Start)

            if (consultation.attachmentPath != null) {
                SecondaryButton("فتح مرفق الاستشارة", modifier = Modifier.fillMaxWidth()) {
                    scope.launch {
                        runCatching {
                            openStorageFile(
                                context = context,
                                repository = repository,
                                path = consultation.attachmentPath,
                                fileName = consultation.attachmentName,
                                mimeType = consultation.attachmentMime
                            )
                        }.onFailure { onMessage(friendlyError(it)) }
                    }
                }
            }

            if (!consultation.reply.isNullOrBlank()) {
                Column(
                    Modifier.fillMaxWidth().background(Silver.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .border(1.dp, Silver.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("رد مدير النظام", color = Silver, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                    Text(consultation.reply, color = Cream, fontSize = 11.sp, lineHeight = 18.sp, textAlign = TextAlign.Start)
                    if (!consultation.repliedAt.isNullOrBlank()) {
                        Text("تاريخ الرد: ${shortDate(consultation.repliedAt)}", color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start)
                    }
                }
            }

            if (isAdmin && onReply != null) {
                SecondaryButton(if (consultation.reply.isNullOrBlank()) "الرد وإرسال إفادة للموكل" else "تعديل الرد") { onReply() }
            }
        }
    }
}

// ============================================================
//  Finance
// ============================================================
@Composable
private fun FinanceScreen(
    repository: LawRepository,
    data: PortalData,
    clientIdFilter: String? = null,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    PageColumn {
        Header(
            "الملف المالي",
            clientIdFilter?.let { id -> data.clients.firstOrNull { it.id == id }?.fullName }?.let { "ملف $it" }
                ?: "الفواتير والمدفوعات — مدير النظام",
            onBack
        )
        FinanceContent(repository, data, clientIdFilter, onRefresh, onMessage)
    }
}

@Composable
private fun ColumnScope.FinanceContent(
    repository: LawRepository,
    data: PortalData,
    clientIdFilter: String? = null,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusClient = clientIdFilter?.let { id -> data.clients.firstOrNull { it.id == id } }
    val invoices = if (clientIdFilter == null) data.invoices else data.invoices.filter { it.clientId == clientIdFilter }
    var showAdd by remember { mutableStateOf(false) }
    var clientId by remember(clientIdFilter) { mutableStateOf(clientIdFilter.orEmpty()) }
    var total by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("unpaid") }
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var paymentFor by remember { mutableStateOf<InvoiceRecord?>(null) }
    var editFor by remember { mutableStateOf<InvoiceRecord?>(null) }
    var invoiceCaseId by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { readPickedFile(context, uri) }.onSuccess { picked = it }.onFailure { onMessage("تعذر قراءة الملف.") }
            }
        }
    }

    /** Next sequential invoice number for a client: 1, 2, 3 ... */
    fun nextInvoiceNumber(forClientId: String): String {
        val highest = data.invoices
            .filter { it.clientId == forClientId }
            .mapNotNull { it.invoiceNumber.trim().toIntOrNull() }
            .maxOrNull() ?: 0
        return (highest + 1).toString()
    }

    fun statementText(): String {
        val totalAll = invoices.sumOf { it.total }
        val paidAll = invoices.sumOf { it.paid }
        val remainingAll = (totalAll - paidAll).coerceAtLeast(0.0)
        return buildString {
            appendLine("كشف مالي — مكتب المحامي.محمد الخيواني وشركاؤه")
            focusClient?.let { appendLine("الموكل: ${it.fullName}") }
            appendLine("عدد الفواتير: ${invoices.size}")
            invoices.forEach { invoice ->
                appendLine(
                    "• فاتورة ${invoice.invoiceNumber}: الإجمالي ${money(invoice.total)}، " +
                        "المدفوع ${money(invoice.paid)}، المتبقي ${money((invoice.total - invoice.paid).coerceAtLeast(0.0))}"
                )
            }
            appendLine("إجمالي الأتعاب: ${money(totalAll)}")
            appendLine("إجمالي المدفوع: ${money(paidAll)}")
            append("المبلغ المتبقي: ${money(remainingAll)}")
        }
    }

    val totalAll = invoices.sumOf { it.total }
    val paidAll = invoices.sumOf { it.paid }
    val remainingAll = (totalAll - paidAll).coerceAtLeast(0.0)

    Card(colors = CardDefaults.cardColors(containerColor = SilverSoft), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            FinanceStat("المتبقي", money(remainingAll))
            FinanceStat("المدفوع", money(paidAll))
            FinanceStat("إجمالي الأتعاب", money(totalAll))
        }
    }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("تصدير كشف PDF", modifier = Modifier.weight(1f)) {
                scope.launch {
                    exportStatement(
                        context = context,
                        clientName = focusClient?.fullName,
                        clients = data.clients,
                        invoices = invoices,
                        onMessage = onMessage
                    )
                }
            }
            val phone = focusClient?.phone
            if (!phone.isNullOrBlank()) {
                SecondaryButton("إرسال الكشف SMS", modifier = Modifier.weight(1f)) {
                    sendClientSms(context, phone, statementText(), onMessage)
                }
            }
        }

        PrimaryButton(if (showAdd) "إغلاق" else "إضافة فاتورة") { showAdd = !showAdd }
        if (showAdd) {
            if (data.clients.isEmpty()) {
                EmptyState("أضف موكلًا أولًا.")
            } else {
                InputCard {
                    if (clientIdFilter == null) {
                        ChoiceField("الموكل", data.clients.map { it.id to (it.fullName.ifBlank { it.username.orEmpty() }) }, clientId.ifBlank { data.clients.first().id }) { clientId = it; invoiceCaseId = "" }
                    }
                    val formClientId = clientId.ifBlank { data.clients.first().id }
                    Text(
                        "رقم الفاتورة التلقائي: ${nextInvoiceNumber(formClientId)}",
                        color = Silver, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start
                    )
                    val formCases = data.cases.filter { it.clientId == formClientId }
                    if (formCases.isNotEmpty()) {
                        ChoiceField("القضية (اختياري)", listOf("" to "بدون قضية") + formCases.map { it.id to "${it.caseNumber} · ${caseTypeLabel(it.caseType)}" }, invoiceCaseId) { invoiceCaseId = it }
                    }
                    AppField(total, { total = it.filter { c -> c.isDigit() || c == '.' } }, "إجمالي المبلغ", KeyboardType.Number)
                    AppField(paid, { paid = it.filter { c -> c.isDigit() || c == '.' } }, "المبلغ المدفوع", KeyboardType.Number)
                    StatusChips(listOf("unpaid" to "غير مدفوعة", "partial" to "جزئية", "paid" to "مدفوعة"), status) { status = it }
                    FilePickerField(picked, onPick = { picker.launch(arrayOf("application/pdf", "image/*")) }, onClear = { picked = null })
                    PrimaryButton(if (busy) "جارٍ الحفظ..." else "حفظ الفاتورة وإشعار الموكل", enabled = !busy) {
                        busy = true
                        val targetId = clientId.ifBlank { data.clients.first().id }
                        val target = data.clients.firstOrNull { it.id == targetId }
                        val invoiceNumber = nextInvoiceNumber(targetId)
                        val totalValue = total.toDoubleOrNull() ?: 0.0
                        val paidValue = paid.toDoubleOrNull() ?: 0.0
                        scope.launch {
                            runCatching {
                                repository.createInvoice(invoiceNumber, targetId, totalValue, paidValue, status, picked, invoiceCaseId)
                            }.onSuccess {
                                onMessage("تم حفظ الفاتورة.")
                                if (picked != null && DriveVault.isLinked(context)) {
                                    val mirror = picked!!
                                    scope.launch(Dispatchers.IO) {
                                        DriveVault.save(context, "فاتورة $invoiceNumber - ${target?.fullName ?: "موكل"}", mirror.mimeType, mirror.bytes)
                                    }
                                }
                                val linkedCase = data.cases.firstOrNull { it.id == invoiceCaseId }
                                sendClientSms(
                                    context, target?.phone,
                                    smsInvoice(totalValue, paidValue, linkedCase?.caseNumber, linkedCase?.caseType,
                                        (totalValue - paidValue).coerceAtLeast(0.0)),
                                    onMessage
                                )
                                total = ""; paid = ""; status = "unpaid"; picked = null; invoiceCaseId = ""; showAdd = false
                                onRefresh()
                            }.onFailure { onMessage(friendlyError(it)) }
                            busy = false
                        }
                    }
                }
            }
        }

        SectionTitle("الفواتير", "${invoices.size.twoDigits()} فاتورة")
        if (invoices.isEmpty()) EmptyState("لا توجد فواتير بعد.")
        invoices.forEach { invoice ->
            InvoiceCard(
                repository = repository,
                invoice = invoice,
                isAdmin = true,
                onMessage = onMessage,
                onRecordPayment = { paymentFor = invoice },
                onEdit = if (data.can("edit")) ({ editFor = invoice }) else null,
                onDeleted = onRefresh,
                canDelete = data.can("delete")
            )
        }

    paymentFor?.let { invoice ->
        PaymentDialog(
            invoice = invoice,
            onDismiss = { paymentFor = null },
            onSave = { amount, method, reference ->
                scope.launch {
                    runCatching { repository.recordPayment(invoice.id, amount, method, reference) }
                        .onSuccess { result ->
                            onMessage("تم قيد الدفعة. المتبقي: ${money(result.remaining)}")
                            paymentFor = null
                            val linkedCase = invoice.caseId?.let { cid -> data.cases.firstOrNull { it.id == cid } }
                            sendClientSms(
                                context,
                                result.clientPhone ?: data.clients.firstOrNull { it.id == invoice.clientId }?.phone,
                                smsInvoice(0.0, amount, linkedCase?.caseNumber, linkedCase?.caseType, result.remaining),
                                onMessage
                            )
                            onRefresh()
                        }
                        .onFailure { onMessage(friendlyError(it)) }
                }
            }
        )
    }

    editFor?.let { invoice ->
        InvoiceEditDialog(
            invoice = invoice,
            clients = data.clients,
            onDismiss = { editFor = null },
            onSave = { newNumber, newClientId, newTotal, newPaid, newStatus, file ->
                scope.launch {
                    runCatching { repository.updateInvoice(invoice.id, newNumber, newClientId, newTotal, newPaid, newStatus, file) }
                        .onSuccess {
                            onMessage("تم تحديث الفاتورة.")
                            if (file != null && DriveVault.isLinked(context)) {
                                scope.launch(Dispatchers.IO) {
                                    DriveVault.save(context, "فاتورة $newNumber - ${data.clients.firstOrNull { it.id == newClientId }?.fullName ?: "موكل"}", file.mimeType, file.bytes)
                                }
                            }
                            editFor = null
                            onRefresh()
                        }
                        .onFailure { onMessage(friendlyError(it)) }
                }
            }
        )
    }
}

@Composable
private fun InvoiceEditDialog(
    invoice: InvoiceRecord,
    clients: List<Profile>,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, String, PickedFile?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var number by remember(invoice.id) { mutableStateOf(invoice.invoiceNumber) }
    var clientId by remember(invoice.id) { mutableStateOf(invoice.clientId) }
    var total by remember(invoice.id) { mutableStateOf(invoice.total.toBigDecimal().stripTrailingZeros().toPlainString()) }
    var paid by remember(invoice.id) { mutableStateOf(invoice.paid.toBigDecimal().stripTrailingZeros().toPlainString()) }
    var status by remember(invoice.id) { mutableStateOf(invoice.status) }
    var picked by remember(invoice.id) { mutableStateOf<PickedFile?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { readPickedFile(context, uri) }.onSuccess { picked = it }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل الفاتورة", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (clients.isNotEmpty()) {
                    ChoiceField("الموكل", clients.map { it.id to (it.fullName.ifBlank { it.username.orEmpty() }) }, clientId) { clientId = it }
                }
                AppField(number, { number = it }, "رقم الفاتورة")
                AppField(total, { total = it.filter { c -> c.isDigit() || c == '.' } }, "إجمالي المبلغ", KeyboardType.Number)
                AppField(paid, { paid = it.filter { c -> c.isDigit() || c == '.' } }, "المبلغ المدفوع", KeyboardType.Number)
                StatusChips(listOf("unpaid" to "غير مدفوعة", "partial" to "جزئية", "paid" to "مدفوعة"), status) { status = it }
                FilePickerField(picked, onPick = { picker.launch(arrayOf("application/pdf", "image/*")) }, onClear = { picked = null })
            }
        },
        confirmButton = {
            TextButton(
                enabled = number.isNotBlank(),
                onClick = {
                    onSave(
                        number.trim(),
                        clientId,
                        total.toDoubleOrNull() ?: 0.0,
                        paid.toDoubleOrNull() ?: 0.0,
                        status,
                        picked
                    )
                }
            ) { Text("حفظ التعديلات", color = Silver, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Muted) } }
    )
}

@Composable
private fun PaymentDialog(
    invoice: InvoiceRecord,
    onDismiss: () -> Unit,
    onSave: (Double, String, String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("cash") }
    var reference by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل دفعة", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("فاتورة ${invoice.invoiceNumber} — ${invoice.clientName ?: ""}", color = Silver, fontSize = 11.sp)
                Text("المتبقي: ${money((invoice.total - invoice.paid).coerceAtLeast(0.0))}", color = Cream, fontSize = 12.sp)
                AppField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, "المبلغ المدفوع", KeyboardType.Number)
                StatusChips(listOf("cash" to "نقدًا", "transfer" to "تحويل", "card" to "شبكة"), method) { method = it }
                AppField(reference, { reference = it }, "مرجع الدفعة (اختياري)")
            }
        },
        confirmButton = {
            TextButton(
                enabled = (amount.toDoubleOrNull() ?: 0.0) > 0,
                onClick = { onSave(amount.toDoubleOrNull() ?: 0.0, method, reference) }
            ) { Text("قيد الدفعة وإشعار الموكل", color = Silver, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Muted) } }
    )
}

@Composable
private fun InvoiceCard(
    repository: LawRepository,
    invoice: InvoiceRecord,
    isAdmin: Boolean,
    onMessage: (String) -> Unit,
    onRecordPayment: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDeleted: () -> Unit = {},
    canDelete: Boolean = isAdmin
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text("فاتورة ${invoice.invoiceNumber}", color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                    Text(invoice.clientName ?: "—", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                }
                Text(statusLabel(invoice.status), color = when (invoice.status) {
                    "paid" -> Mint; "overdue" -> Danger; else -> Silver
                }, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text("الإجمالي ${money(invoice.total)} · المدفوع ${money(invoice.paid)} · المتبقي ${money((invoice.total - invoice.paid).coerceAtLeast(0.0))}", color = Color(0xFFB7B9C0), fontSize = 10.sp, textAlign = TextAlign.Start)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (invoice.attachmentPath != null) {
                    SecondaryButton("فتح المرفق", modifier = Modifier.weight(1f)) {
                        scope.launch {
                            runCatching {
                                openStorageFile(
                                    context, repository, invoice.attachmentPath,
                                    invoice.attachmentName ?: "invoice-${invoice.invoiceNumber}",
                                    invoice.attachmentMime
                                )
                            }.onFailure { onMessage(friendlyError(it)) }
                        }
                    }
                }
                if (isAdmin && invoice.status != "paid") {
                    SecondaryButton("تسجيل دفعة", modifier = Modifier.weight(1f)) { onRecordPayment() }
                }
            }
            if (isAdmin && onEdit != null) {
                SecondaryButton("تعديل الفاتورة", modifier = Modifier.fillMaxWidth()) { onEdit() }
            }
            if (canDelete) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                    shape = RoundedCornerShape(13.dp)
                ) { Text("حذف الفاتورة", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف الفاتورة", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف الفاتورة ${invoice.invoiceNumber} مع دفعاتها المرتبطة نهائيًا. لا يمكن التراجع.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { repository.deleteInvoice(invoice.id) }
                            .onSuccess { onMessage("تم حذف الفاتورة."); onDeleted() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء", color = Muted) } }
        )
    }
}

@Composable
private fun FinanceStat(title: String, amount: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(amount, color = Background, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text(title, color = Color(0xFF5B616B), fontSize = 9.sp)
    }
}

// ============================================================
//  Archive
// ============================================================
@Composable
private fun ArchiveScreen(
    repository: LawRepository,
    data: PortalData,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var docs by remember { mutableStateOf<List<DocumentRecord>>(emptyList()) }
    var records by remember { mutableStateOf<List<ArchiveRecord>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var detailsFor by remember { mutableStateOf<DocumentRecord?>(null) }
    var deleteFor by remember { mutableStateOf<DocumentRecord?>(null) }

    val names = remember(data.clients, data.profile) {
        HashMap<String, String>().apply {
            data.clients.forEach { put(it.id, it.fullName.ifBlank { it.username.orEmpty() }) }
            data.profile?.let { put(it.id, it.fullName.ifBlank { it.username.orEmpty() }) }
        }
    }

    LaunchedEffect(reloadKey) {
        loading = true
        runCatching { repository.loadArchivedDocuments(names) }
            .onSuccess { docs = it; error = null }
            .onFailure { error = friendlyError(it) }
        runCatching { repository.listArchive() }.onSuccess { records = it }
        loading = false
    }

    PageColumn {
        Header("الأرشيف الإلكتروني", "المستندات المؤرشفة والاستعادة", onBack)
        if (loading) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Silver) }
        if (error != null) Text(error!!, color = Danger, fontSize = 11.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
        if (!loading && docs.isEmpty()) EmptyState("الأرشيف فارغ.")
        docs.forEach { doc ->
            val sender = documentSender(doc, names)
            Card(
                modifier = Modifier.fillMaxWidth().clickable { detailsFor = doc },
                colors = CardDefaults.cardColors(containerColor = Surface),
                shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Border)
            ) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(doc.title, color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                        Text(fileType(doc.mimeType), color = Silver, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("المرسل: $sender", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                    Text(
                        listOfNotNull(doc.clientName, formatSize(doc.sizeBytes), shortDate(doc.createdAt)).joinToString(" · "),
                        color = Color(0xFFB7B9C0), fontSize = 9.sp, textAlign = TextAlign.Start
                    )
                }
            }
        }
    }

    detailsFor?.let { doc ->
        val record = records.firstOrNull { it.entityId == doc.id && it.entityType == "document" && it.restoredAt == null }
        AlertDialog(
            onDismissRequest = { detailsFor = null },
            title = { Text(doc.title, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    InfoRow("المرسل", documentSender(doc, names))
                    InfoRow("الموكل", doc.clientName ?: "—")
                    InfoRow("النوع", "${fileType(doc.mimeType)} · ${formatSize(doc.sizeBytes)}")
                    InfoRow("التصنيف", categoryLabel(doc.category))
                    InfoRow("التاريخ", shortDate(doc.createdAt))
                    if (record != null) InfoRow("الأرشفة", shortDate(record.archivedAt))
                }
            },
            confirmButton = {
                if (doc.storagePath != null) {
                    TextButton(onClick = {
                        scope.launch {
                            runCatching {
                                openStorageFile(context, repository, doc.storagePath, doc.title, doc.mimeType)
                            }.onFailure { onMessage(friendlyError(it)) }
                        }
                    }) { Text("فتح المستند", color = Silver, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                Row {
                    if (record != null) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { repository.restoreArchive(record.id) }
                                    .onSuccess { onMessage("تمت الاستعادة."); detailsFor = null; reloadKey++; onRefresh() }
                                    .onFailure { onMessage(friendlyError(it)) }
                            }
                        }) { Text("استعادة", color = Mint, fontWeight = FontWeight.Bold) }
                    }
                    if (data.can("delete")) {
                        TextButton(onClick = { deleteFor = doc }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
                    }
                    TextButton(onClick = { detailsFor = null }) { Text("إغلاق", color = Muted) }
                }
            }
        )
    }

    deleteFor?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("حذف المستند نهائيًا", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف «${doc.title}» وملفه المحفوظ نهائيًا. لا يمكن التراجع.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteFor = null
                    detailsFor = null
                    scope.launch {
                        runCatching { repository.deleteDocument(doc.id, doc.storagePath) }
                            .onSuccess { onMessage("تم حذف المستند."); reloadKey++; onRefresh() }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteFor = null }) { Text("إلغاء", color = Muted) } }
        )
    }
}

// ============================================================
//  User administration
// ============================================================
@Composable
private fun AdminUsersScreen(repository: LawRepository, onBack: () -> Unit) {
    var users by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<Profile?>(null) }
    var permissionsFor by remember { mutableStateOf<Profile?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var newUsername by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf("assistant") }
    var reloadKey by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loading = true
        runCatching { repository.listUsers() }
            .onSuccess { users = it; error = null }
            .onFailure { error = friendlyError(it) }
        loading = false
    }

    fun decide(user: Profile, status: String) {
        if (busyId != null) return
        scope.launch {
            busyId = user.id
            message = null
            runCatching { repository.setUserStatus(user.id, status) }
                .onSuccess { message = if (status == "approved") "تم اعتماد المستخدم بنجاح." else "تم رفض المستخدم." }
                .onFailure { message = friendlyError(it) }
            busyId = null
            reload()
        }
    }

    LaunchedEffect(reloadKey) { reload() }

    ScreenFrame {
        PageColumn {
            Header("إدارة المستخدمين", "الحسابات والصلاحيات", onBack)
            PrimaryButton(if (showCreate) "إغلاق النموذج" else "إضافة حساب مساعد") { showCreate = !showCreate }
            if (showCreate) {
                InputCard {
                    AppField(newUsername, { newUsername = it }, "اسم المستخدم")
                    AppField(newPhone, { newPhone = it }, "رقم الجوال", KeyboardType.Phone)
                    AppField(newPassword, { newPassword = it }, "كلمة المرور", KeyboardType.Password)
                    StatusChips(listOf("assistant" to "مساعد", "lawyer" to "محامٍ"), newRole) { newRole = it }
                    Text(
                        "اسم المستخدم 3 أحرف على الأقل، ورقم الجوال 7 أرقام على الأقل، وكلمة المرور 6 أحرف على الأقل.",
                        color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()
                    )
                    PrimaryButton(if (busyId == "create") "جارٍ الإنشاء..." else "إنشاء الحساب", enabled = busyId == null && newUsername.trim().length >= 3 && newPhone.trim().length >= 7 && newPassword.length >= 6) {
                        scope.launch {
                            busyId = "create"
                            message = null
                            val createdName = newUsername.trim()
                            val createdRole = newRole
                            runCatching { repository.adminCreateStaff("", newUsername, newPhone, newPassword, newRole) }
                                .onSuccess {
                                    message = "تم إنشاء حساب ${if (createdRole == "lawyer") "محامٍ" else "مساعد"} «$createdName». يسجّل الدخول باسم المستخدم أو رقم الجوال مع كلمة المرور التي أدخلتها."
                                    newUsername = ""; newPhone = ""; newPassword = ""; newRole = "assistant"
                                    showCreate = false
                                }
                                .onFailure { message = friendlyError(it) }
                            busyId = null
                            reload()
                        }
                    }
                }
            }
            if (loading) Box(Modifier.fillMaxWidth().padding(vertical = 30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Silver) }
            error?.let { Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
            message?.let { Text(it, color = Mint, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
            if (!loading && users.isEmpty()) EmptyState("لا يوجد مستخدمون لعرضهم.")

            users.forEach { user ->
                AdminUserCard(
                    user = user, busy = busyId == user.id,
                    onApprove = { decide(user, "approved") },
                    onReject = { decide(user, "rejected") },
                    onDelete = { deleteTarget = user },
                    onPermissions = { permissionsFor = user }
                )
            }

            SecondaryButton("تحديث القائمة") { message = null; reloadKey++ }
        }
    }

    permissionsFor?.let { user ->
        var draft by remember(user.id) { mutableStateOf(user.permissions) }
        AlertDialog(
            onDismissRequest = { permissionsFor = null },
            title = { Text("صلاحيات ${user.fullName.ifBlank { user.username.orEmpty() }}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("اختر النوافذ التي يستطيع هذا الحساب استخدامها.", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                    PERMISSION_OPTIONS.forEach { (key, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { draft = draft + (key to !(draft[key] ?: false)) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = draft[key] ?: false,
                                onCheckedChange = { draft = draft + (key to it) },
                                colors = CheckboxDefaults.colors(checkedColor = Silver, uncheckedColor = Muted, checkmarkColor = Background)
                            )
                            Text(label, color = Cream, fontSize = 12.sp, textAlign = TextAlign.Start)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { repository.adminSetPermissions(user.id, draft) }
                            .onSuccess { message = "تم حفظ الصلاحيات."; permissionsFor = null }
                            .onFailure { message = friendlyError(it) }
                        reload()
                    }
                }) { Text("حفظ الصلاحيات", color = Silver, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { permissionsFor = null }) { Text("إلغاء", color = Muted) } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (busyId == null) deleteTarget = null },
            title = { Text("حذف المستخدم", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف حساب «${target.username ?: target.fullName.ifBlank { "مستخدم" }}» نهائيًا. لا يمكن التراجع عن هذه العملية.") },
            confirmButton = {
                TextButton(
                    enabled = busyId == null,
                    onClick = {
                        scope.launch {
                            busyId = target.id
                            message = null
                            runCatching { repository.deleteUser(target.id) }
                                .onSuccess { message = "تم حذف المستخدم." }
                                .onFailure { message = friendlyError(it) }
                            busyId = null
                            deleteTarget = null
                            reload()
                        }
                    }
                ) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }, enabled = busyId == null) { Text("إلغاء", color = Muted) } }
        )
    }
}

@Composable
private fun AdminUserCard(
    user: Profile,
    busy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDelete: () -> Unit,
    onPermissions: () -> Unit
) {
    val isAdmin = user.role == "admin"
    val statusColor = when (user.status) { "approved" -> Mint; "rejected" -> Danger; else -> Silver }
    val statusText = when (user.status) { "approved" -> "معتمد"; "rejected" -> "مرفوض"; else -> "بانتظار الاعتماد" }
    val granted = user.permissions.filterValues { it }.keys

    Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(17.dp), border = BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(statusText, color = statusColor, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.background(statusColor.copy(alpha = 0.14f), RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 4.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(user.username?.takeIf { it.isNotBlank() } ?: user.fullName.ifBlank { "مستخدم" }, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
                    Text(listOfNotNull(user.phone?.takeIf { it.isNotBlank() }, roleLabel(user.role)).joinToString(" · "), color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                }
            }
            if (isAdmin) {
                Text("حساب مدير النظام — لا يمكن تعديله من هنا.", color = Color(0xFF85878E), fontSize = 10.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            } else {
                if (user.role != "client") {
                    Text(
                        if (granted.isEmpty()) "لا توجد صلاحيات ممنوحة" else "الصلاحيات: ${granted.joinToString("، ") { permissionLabel(it) }}",
                        color = if (granted.isEmpty()) Muted else Mint,
                        fontSize = 10.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    AdminAction(if (busy) "..." else "اعتماد", Mint, !busy && user.status != "approved", Modifier.weight(1f), onApprove)
                    AdminAction("رفض", Color(0xFFC9CED6), !busy && user.status != "rejected", Modifier.weight(1f), onReject)
                    AdminAction("حذف", Danger, !busy, Modifier.weight(1f), onDelete)
                }
                if (user.role != "client") {
                    AdminAction("الصلاحيات", Silver, !busy, Modifier.fillMaxWidth(), onPermissions)
                }
            }
        }
    }
}

@Composable
private fun AdminAction(text: String, color: Color, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = if (enabled) color else Color(0xFF6A6C74), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.background(color.copy(alpha = if (enabled) 0.14f else 0.05f), RoundedCornerShape(11.dp))
            .border(1.dp, color.copy(alpha = if (enabled) 0.5f else 0.15f), RoundedCornerShape(11.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp)
    )
}

// ============================================================
//  Settings (admin) + client profile
// ============================================================
@Composable
private fun AdminSettingsScreen(
    repository: LawRepository,
    data: PortalData,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var gEmail by remember { mutableStateOf("") }
    var gPass by remember { mutableStateOf("") }
    var gPassVisible by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var backupJson by remember { mutableStateOf<String?>(null) }
    var driveLinked by remember { mutableStateOf(DriveVault.isLinked(context)) }
    var driveFiles by remember { mutableStateOf<List<DriveEntry>>(emptyList()) }
    var driveFilesOpen by remember { mutableStateOf(false) }
    var deleteDriveEntry by remember { mutableStateOf<DriveEntry?>(null) }
    var uploading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { repository.getSetting("google_drive") }
            .onSuccess { json ->
                if (json != null) {
                    gEmail = json.optString("email")
                    gPass = json.optString("app_password")
                }
            }
        if (DriveVault.isLinked(context)) {
            driveFiles = withContext(Dispatchers.IO) { DriveVault.list(context) }
        }
        loaded = true
    }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = backupJson
        if (uri != null && json != null) {
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) } }
                .onSuccess { onMessage("تم حفظ النسخة الاحتياطية.") }
                .onFailure { onMessage("تعذر حفظ النسخة الاحتياطية.") }
        }
    }

    val pickDriveFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && DriveVault.connect(context, uri)) {
            driveLinked = true
            // Sync every file and the backup automatically right after linking.
            scope.launch(Dispatchers.IO) {
                driveFiles = DriveVault.list(context)
                runCatching { DriveVault.autoSync(context, repository, data) }
            }
            onMessage("تم ربط Google Drive وبدأت المزامنة التلقائية لمجلد Al-Khiwani.")
        } else if (uri != null) {
            onMessage("تعذر ربط المجلد، اختر مجلدًا داخل Google Drive.")
        }
    }

    PageColumn {
        Header("الإعدادات", "حساب المكتب والمزامنة", onBack)

        AccountEditor(repository, data.profile, onRefresh, onMessage)

        SectionTitle("Google Drive / Gmail")
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Silver.copy(alpha = 0.35f))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("ربط Google Drive الخاص بمدير النظام", color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Text("تُحفظ الملفات والنسخ الاحتياطية تلقائيًا في مجلد Al-Khiwani داخل Google Drive.", color = Muted, fontSize = 10.sp, lineHeight = 17.sp, textAlign = TextAlign.Start)

                if (driveLinked) {
                    Text("المزامنة مفعّلة مع مجلد Al-Khiwani داخل Google Drive.", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                } else {
                    Text("لم يتم تفعيل مجلد Google Drive بعد.", color = Color(0xFFC9CED6), fontSize = 10.sp, textAlign = TextAlign.Start)
                    SecondaryButton("ربط حساب Google Drive الخاص بمدير النظام", modifier = Modifier.fillMaxWidth()) {
                        pickDriveFolder.launch(null)
                    }
                }

                PrimaryButton(if (uploading) "جارٍ الرفع..." else "نسخ احتياطي كامل إلى Drive", enabled = driveLinked && !uploading) {
                    uploading = true
                    scope.launch {
                        val result = runCatching { DriveVault.autoSync(context, repository, data, forceBackup = true) }
                            .onFailure { onMessage(friendlyError(it)) }
                            .getOrNull()
                        if (result != null) {
                            onMessage(
                                if (result.backupSaved) "تم حفظ النسخة الاحتياطية في Google Drive."
                                else "تعذر الحفظ في Drive، أعد ربط المجلد وحاول مرة أخرى."
                            )
                        }
                        uploading = false
                    }
                }

                SecondaryButton(if (uploading) "جارٍ رفع الملفات..." else "مزامنة جميع الملفات إلى Drive", enabled = driveLinked && !uploading) {
                    uploading = true
                    scope.launch {
                        val result = runCatching { DriveVault.autoSync(context, repository, data) }
                            .onFailure { onMessage(friendlyError(it)) }
                            .getOrNull()
                        if (result != null) {
                            onMessage(
                                when {
                                    result.saved == 0 && result.failed == 0 -> "كل الملفات مزامنة بالفعل مع Drive."
                                    result.failed > 0 -> "تم رفع ${result.saved} ملف إلى Drive وتعذر رفع ${result.failed}."
                                    else -> "تم رفع ${result.saved} ملف إلى Drive."
                                }
                            )
                        }
                        driveFiles = withContext(Dispatchers.IO) { DriveVault.list(context) }
                        uploading = false
                    }
                }

                Text(
                    "آخر نسخة احتياطية: ${if (DriveVault.lastBackupAt(context) == 0L) "لم تُنشأ بعد" else SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(DriveVault.lastBackupAt(context)))} · " +
                        "ملفات مزامنة: ${DriveVault.syncedCount(context)}",
                    color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start
                )

                HorizontalDivider(color = Border)

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier.weight(1f).clickable { driveFilesOpen = !driveFilesOpen },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (driveFilesOpen) "▴" else "▾", color = Silver, fontSize = 12.sp)
                        Spacer(Modifier.width(5.dp))
                        Text("ملفات Google Drive (${driveFiles.size})", color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                    }
                    Text("تحديث", color = Silver, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                        scope.launch(Dispatchers.IO) { driveFiles = DriveVault.list(context) }
                    })
                }
                if (driveFilesOpen) {
                    if (driveFiles.isEmpty()) {
                        Text("لا توجد ملفات في المجلد المرتبط بعد.", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Start)
                    } else {
                        driveFiles.take(40).forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(Surface, RoundedCornerShape(11.dp))
                                .border(1.dp, Border, RoundedCornerShape(11.dp))
                                .clickable {
                                    if (!DriveVault.open(context, entry)) onMessage("لا يوجد تطبيق لعرض هذا الملف.")
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(fileType(entry.mimeType), color = Silver, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                                Text(entry.name, color = Cream, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start, maxLines = 1)
                                Text(
                                    "${formatSize(entry.size)} · ${if (entry.modifiedAt > 0) SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(entry.modifiedAt)) else "—"}",
                                    color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start
                                )
                            }
                            if (entry.size == 0L && entry.mimeType != DocumentsContract.Document.MIME_TYPE_DIR) {
                                Text(
                                    "حذف تالف",
                                    color = Danger, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { deleteDriveEntry = entry }.padding(4.dp)
                                )
                            }
                        }
                    }
                    }
                }

                HorizontalDivider(color = Border)

                Text("بيانات بريد مدير النظام", color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                Text("تُستخدم لإرسال النسخة الاحتياطية إلى بريد المدير فقط، ولا تمنح التطبيق وصولاً إلى Google Drive — للمزامنة اربط حساب Drive مرة واحدة من الزر أعلاه. تُخزَّن في قاعدة البيانات بصلاحية مدير النظام فقط.", color = Muted, fontSize = 10.sp, lineHeight = 17.sp, textAlign = TextAlign.Start)
                AppField(gEmail, { gEmail = it }, "عنوان Gmail", KeyboardType.Email)
                AppField(
                    gPass, { gPass = it }, "كلمة مرور Gmail", KeyboardType.Password,
                    visualTransformation = if (gPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(
                            if (gPassVisible) "إخفاء" else "إظهار",
                            color = Silver, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { gPassVisible = !gPassVisible }.padding(6.dp)
                        )
                    }
                )
                PrimaryButton(if (!loaded) "..." else "حفظ بيانات Google") {
                    scope.launch {
                        runCatching { repository.saveSetting("google_drive", JSONObject().put("email", gEmail.trim()).put("app_password", gPass.trim())) }
                            .onSuccess {
                                onMessage(
                                    if (driveLinked) "تم حفظ بيانات Google."
                                    else "تم حفظ بيانات البريد. لمزامنة الملفات مع Drive اربط حساب Drive مرة واحدة من الزر أعلاه."
                                )
                            }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("نسخة عبر تطبيق Drive", modifier = Modifier.weight(1f)) {
                        scope.launch {
                            runCatching { repository.buildBackup() }
                                .onSuccess { backupJson = it; createBackup.launch("نسخة احتياطية - مكتب المحامي.محمد الخيواني وشركاؤه.json") }
                                .onFailure { onMessage(friendlyError(it)) }
                        }
                    }
                    SecondaryButton("إرسال للبريد", modifier = Modifier.weight(1f)) {
                        scope.launch {
                            runCatching { repository.buildBackup() }
                                .onSuccess { json ->
                                    runCatching { shareBackup(context, json, gEmail) }
                                        .onFailure { onMessage("تعذر فتح تطبيق البريد.") }
                                }
                                .onFailure { onMessage(friendlyError(it)) }
                        }
                    }
                }
            }
        }

    }

    deleteDriveEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteDriveEntry = null },
            title = { Text("حذف ملف تالف", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف «${entry.name}» نهائيًا من مجلد Google Drive لأنه بحجم 0 بايت ولا يمكن فتحه.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteDriveEntry = null
                    scope.launch(Dispatchers.IO) {
                        val ok = DriveVault.delete(context, entry)
                        driveFiles = DriveVault.list(context)
                        withContext(Dispatchers.Main) {
                            onMessage(if (ok) "تم حذف الملف التالف." else "تعذر حذف الملف.")
                        }
                    }
                }) { Text("حذف", color = Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteDriveEntry = null }) { Text("إلغاء", color = Muted) } }
        )
    }
}

@Composable
private fun ClientProfileScreen(
    repository: LawRepository,
    data: PortalData,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = data.profile
    // RLS already limits invoices to the signed-in client; filter explicitly as well.
    val myInvoices = remember(data.invoices, profile?.id) {
        if (profile == null) data.invoices else data.invoices.filter { it.clientId == profile.id }
    }
    val total = myInvoices.sumOf { it.total }
    val paid = myInvoices.sumOf { it.paid }
    val remaining = (total - paid).coerceAtLeast(0.0)

    PageColumn {
        Header("حسابي", "بياناتي وإشعاراتي")
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Border)) {
            Row(Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(Silver.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                    Text(profile?.fullName?.firstOrNull()?.toString() ?: "م", color = Silver, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(profile?.fullName?.ifBlank { profile.username.orEmpty() } ?: "مستخدم", color = Cream, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Start)
                    Text(profile?.phone ?: profile?.username ?: "—", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Start)
                }
            }
        }

        AccountEditor(repository, profile, onRefresh, onMessage)

        SectionTitle("الملف المالي")
        Card(colors = CardDefaults.cardColors(containerColor = SilverSoft), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                FinanceStat("المتبقي", money(remaining))
                FinanceStat("المدفوع", money(paid))
                FinanceStat("الإجمالي", money(total))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("كشف حسابي PDF", modifier = Modifier.weight(1f)) {
                scope.launch {
                    exportStatement(
                        context = context,
                        clientName = profile?.fullName,
                        clients = listOfNotNull(profile),
                        invoices = myInvoices,
                        onMessage = onMessage
                    )
                }
            }
            SecondaryButton("تحديث البيانات", modifier = Modifier.weight(1f)) { onRefresh() }
        }
        if (myInvoices.isEmpty()) EmptyState("لا توجد فواتير بعد.") else myInvoices.forEach { InvoiceCard(repository, it, false, onMessage, onRecordPayment = {}) }

        SectionTitle("الإشعارات")
        if (data.notifications.isEmpty()) {
            EmptyState("لا توجد إشعارات.")
        } else {
            data.notifications.take(12).forEach { n ->
                Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, Border)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(n.title, color = Silver, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
                        if (!n.body.isNullOrBlank()) Text(n.body, color = Cream, fontSize = 11.sp, textAlign = TextAlign.Start)
                        Text(shortDate(n.createdAt), color = Muted, fontSize = 9.sp, textAlign = TextAlign.Start)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            shape = RoundedCornerShape(14.dp)
        ) { Text("تسجيل الخروج", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun AccountEditor(
    repository: LawRepository,
    profile: Profile?,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var showEdit by remember { mutableStateOf(false) }
    var name by remember(profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var username by remember(profile?.username) { mutableStateOf(profile?.username.orEmpty()) }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var newPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { showEdit = !showEdit },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D22)),
        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Border)
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (showEdit) "▾" else "‹", color = Silver, fontSize = 22.sp)
            Spacer(Modifier.weight(1f))
            Text("بياناتي وتغيير كلمة المرور", color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (showEdit) {
        InputCard {
            AppField(username, { username = it }, "اسم المستخدم")
            AppField(phone, { phone = it }, "رقم الجوال", KeyboardType.Phone)
            PrimaryButton(if (busy) "..." else "حفظ البيانات", enabled = !busy) {
                busy = true
                scope.launch {
                    runCatching { repository.updateMyProfile(name, username, phone) }
                        .onSuccess { onMessage("تم حفظ البيانات."); onRefresh() }
                        .onFailure { onMessage(friendlyError(it)) }
                    busy = false
                }
            }
            Spacer(Modifier.height(4.dp))
            AppField(newPassword, { newPassword = it }, "كلمة المرور الجديدة", KeyboardType.Password)
            SecondaryButton("تغيير كلمة المرور", enabled = newPassword.isNotBlank()) {
                if (newPassword.length < 6) {
                    onMessage("كلمة المرور يجب أن تكون 6 أحرف على الأقل.")
                } else {
                    scope.launch {
                        runCatching { repository.updatePassword(newPassword) }
                            .onSuccess { onMessage("تم تحديث كلمة المرور."); newPassword = "" }
                            .onFailure { onMessage(friendlyError(it)) }
                    }
                }
            }
        }
    }
}

// ============================================================
//  Helpers
// ============================================================
/** True when the signed-in account may use a window (admin, or a granted permission). */
private fun PortalData.can(key: String): Boolean =
    isAdmin ||
        profile?.permissions?.get("admin") == true ||
        profile?.permissions?.get(key) == true

/** Name of the person who uploaded a document, falling back to its direction. */
private fun documentSender(doc: DocumentRecord, names: Map<String, String>): String =
    doc.uploadedBy?.let { names[it] }
        ?: if (doc.direction == "to_admin") (doc.clientName ?: "الموكل") else "المكتب"

private fun friendlyError(error: Throwable): String {
    val message = error.message.orEmpty()
    return when {
        message.contains("IDENTIFIER_NOT_FOUND") -> "لا يوجد حساب بهذا رقم الجوال أو اسم المستخدم."
        message.contains("USERNAME_TAKEN") -> "اسم المستخدم مستخدم بالفعل."
        message.contains("PHONE_TAKEN") -> "رقم الجوال مسجّل بالفعل."
        message.contains("IDENTIFIER_TAKEN") -> "اسم المستخدم أو رقم الجوال مسجّل مسبقًا."
        message.contains("USERNAME_NUMERIC") -> "لا يمكن أن يكون اسم المستخدم أرقامًا فقط."
        message.contains("USERNAME_INVALID") -> "اسم المستخدم يجب أن يكون بين 3 و40 حرفًا."
        message.contains("PHONE_INVALID") -> "رقم الجوال غير صالح."
        message.contains("PASSWORD_TOO_SHORT") -> "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
        message.contains("CLIENT_REQUIRED") -> "اختر الموكل أولًا."
        message.contains("NOT_ADMIN") -> "هذه العملية متاحة لمدير النظام فقط."
        message.contains("CANNOT_MODIFY_SELF") -> "لا يمكنك تعديل حسابك من هنا."
        message.contains("CANNOT_DELETE_SELF") -> "لا يمكنك حذف حسابك الخاص."
        message.contains("CANNOT_DELETE_ADMIN") -> "لا يمكن حذف حساب مدير النظام."
        message.contains("USER_HAS_RECORDS") -> "لا يمكن الحذف لوجود قضايا أو مستندات أو فواتير مرتبطة."
        message.contains("USER_NOT_FOUND") -> "المستخدم غير موجود."
        message.contains("INVALID_STATUS") -> "حالة غير صالحة."
        message.contains("INVOICE_NOT_FOUND") -> "الفاتورة غير موجودة."
        message.contains("INVALID_AMOUNT") -> "المبلغ غير صالح."
        message.contains("Invalid login credentials", true) -> "رقم الجوال/اسم المستخدم أو كلمة المرور غير صحيحة."
        message.contains("Unable to resolve host", true) ||
            message.contains("UnknownHost", true) ||
            message.contains("No address associated", true) ||
            message.contains("Failed to connect", true) ||
            message.contains("ConnectException", true) ||
            message.contains("Network is unreachable", true) ||
            message.contains("SocketException", true) ||
            message.contains("timeout", true) ||
            message.contains("timed out", true) ->
            "لا يوجد اتصال بالإنترنت."
        message.contains("already registered", true) -> "هذا الحساب مسجّل مسبقًا."
        message.contains("Password should be", true) -> "كلمة المرور ضعيفة (6 أحرف على الأقل)."
        message.contains("row-level security", true) -> "ليست لديك صلاحية لهذه العملية."
        message.contains("permission denied", true) -> "ليست لديك صلاحية لهذه العملية."
        message.contains("duplicate key", true) -> "توجد قيمة مكررة (رقم قضية أو فاتورة أو مستخدم)."
        message.contains("JWT", true) -> "انتهت الجلسة، أعد تسجيل الدخول."
        message.contains("InvalidKey", true) ->
            "اسم الملف يحتوي رموزًا غير مدعومة في التخزين. أعد المحاولة بعد إعادة تسمية الملف."
        message.contains("Object not found", true) ||
            message.contains("NoSuchKey", true) ||
            message.contains("statusCode\":404", true) ->
            "الملف غير موجود في مساحة التخزين أو تم حذفه. أعد رفعه ثم حاول مرة أخرى."
        message.startsWith("Supabase [401]") -> "انتهت الجلسة، أعد تسجيل الدخول."
        message.startsWith("Supabase [404]") -> "العنصر غير موجود أو تم حذفه."
        else -> message.ifBlank { "تعذر تنفيذ العملية." }.take(200)
    }
}

private fun roleLabel(role: String): String = when (role) {
    "admin" -> "مدير النظام"
    "assistant" -> "مساعد"
    "lawyer" -> "محامٍ"
    else -> "موكل"
}

private fun statusLabel(status: String): String = when (status) {
    "active" -> "نشطة"
    "pending" -> "قيد الانتظار"
    "on_hold" -> "موقوفة"
    "closed" -> "مغلقة"
    "appealed" -> "استئناف"
    "archived" -> "مؤرشفة"
    "unpaid" -> "غير مدفوعة"
    "partial" -> "مدفوعة جزئيًا"
    "paid" -> "مدفوعة"
    "overdue" -> "متأخرة"
    "cancelled" -> "ملغاة"
    "scheduled" -> "مجدولة"
    "postponed" -> "مؤجلة"
    "completed" -> "مكتملة"
    "requested" -> "مطلوبة"
    "confirmed" -> "مؤكدة"
    "approved" -> "معتمد"
    "rejected" -> "مرفوض"
    else -> status
}

private fun caseTypeLabel(type: String): String = when (type) {
    "commercial" -> "تجارية"
    "civil" -> "مدنية"
    "criminal" -> "جزائية"
    "family" -> "أحوال شخصية"
    "labor" -> "عمالية"
    "administrative" -> "إدارية"
    else -> "أخرى"
}

private fun categoryLabel(category: String): String = when (category) {
    "power_of_attorney" -> "توكيل"
    "contract" -> "عقد"
    "memo" -> "مذكرة"
    "notice" -> "إنذار"
    "judgment" -> "حكم"
    "evidence" -> "دليل"
    "invoice" -> "فاتورة"
    else -> "أخرى"
}

private fun modeLabel(mode: String): String = when (mode) {
    "in_person" -> "حضورية"
    "video" -> "مرئية"
    else -> "مكتوبة"
}

private fun Int.twoDigits(): String = toString().padStart(2, '0')

private fun splitDate(iso: String): Triple<String, String, String> {
    val parts = iso.take(10).split("-")
    val day = parts.getOrNull(2)?.toIntOrNull()?.toString() ?: "—"
    val month = monthName(parts.getOrNull(1)?.toIntOrNull() ?: 0)
    val time = if (iso.contains("T")) iso.substringAfter('T').take(5).ifBlank { "—" } else "—"
    return Triple(day, month, time)
}

private fun monthName(month: Int): String = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
).getOrElse(month - 1) { "" }

private fun shortDate(iso: String): String = if (iso.length >= 10) iso.take(10) else "—"

private fun fileType(mimeType: String?): String =
    when {
        mimeType == null -> "FILE"
        mimeType.contains("pdf", true) -> "PDF"
        mimeType.startsWith("image/") -> "IMG"
        else -> mimeType.substringAfterLast('/').uppercase(Locale.US)
    }

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024 -> String.format(Locale.US, "%d KB", bytes / 1024)
    else -> "$bytes B"
}

private fun money(value: Double): String =
    java.text.NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 0 }.format(value)

private suspend fun readPickedFile(context: Context, uri: Uri): PickedFile = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    var name = "ملف"
    var size = 0L
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }
    }
    val mime = resolver.getType(uri) ?: "application/octet-stream"
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
    if (bytes.isEmpty()) throw IllegalStateException("الملف فارغ أو غير قابل للقراءة.")
    if (bytes.size > 45 * 1024 * 1024) throw IllegalStateException("حجم الملف أكبر من 45 ميجابايت.")
    PickedFile(bytes = bytes, name = name, mimeType = mime, size = if (size > 0) size else bytes.size.toLong())
}

/**
 * Downloads a Storage object into the app cache and opens it through FileProvider.
 *
 * Supabase signed URLs point at the Storage API, and the in-app viewer/apps often
 * receive a 404 ("Object not found" / NoSuchKey) for them, so the bytes are fetched
 * with an authenticated request and handed to the system as a local file instead.
 */
private suspend fun openStorageFile(
    context: Context,
    repository: LawRepository,
    path: String,
    fileName: String?,
    mimeType: String?
) {
    val bytes = withContext(Dispatchers.IO) { repository.downloadFile(path) }
    if (bytes.isEmpty()) throw IllegalStateException("الملف غير موجود أو فارغ.")
    val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
    val rawName = fileName?.takeIf { it.isNotBlank() } ?: path.substringAfterLast('/')
    val withExtension = if (rawName.contains('.')) rawName else rawName + extensionFor(resolvedMime)
    val safeName = withExtension.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
    val dir = File(context.cacheDir, "opened").apply { mkdirs() }
    pruneOpenedFiles(dir)
    val file = File(dir, "${System.currentTimeMillis()}_$safeName")
    withContext(Dispatchers.IO) { file.writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, resolvedMime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "فتح الملف").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Deletes cached opened files older than a week so the app does not grow forever. */
private fun pruneOpenedFiles(dir: File) {
    runCatching {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        dir.listFiles()?.forEach { file -> if (file.lastModified() < cutoff) file.delete() }
    }
}

/**
 * Builds a branded A4 PDF statement and opens the share sheet so it can be
 * saved to Google Drive, sent on WhatsApp, or printed.
 */
private suspend fun exportStatement(
    context: Context,
    clientName: String?,
    clients: List<Profile>,
    invoices: List<InvoiceRecord>,
    onMessage: (String) -> Unit
) = withContext(Dispatchers.IO) {
    try {
        val file = buildStatementPdf(context, clientName, clients, invoices)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "كشف حساب مالي — مكتب المحامي.محمد الخيواني وشركاؤه")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "حفظ أو مشاركة كشف الحساب")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        withContext(Dispatchers.Main) { onMessage("تم إنشاء كشف الحساب PDF.") }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        withContext(Dispatchers.Main) { onMessage(friendlyError(e)) }
    }
}

private fun buildStatementPdf(
    context: Context,
    clientName: String?,
    clients: List<Profile>,
    invoices: List<InvoiceRecord>
): File {
    val pdf = StatementPdf(context)
    pdf.header()

    val nameById = LinkedHashMap<String, String>()
    clients.forEach { nameById[it.id] = it.fullName.ifBlank { it.username.orEmpty() } }
    invoices.forEach { invoice ->
        if (!invoice.clientName.isNullOrBlank()) nameById.putIfAbsent(invoice.clientId, invoice.clientName)
    }

    val grouped = invoices.groupBy { it.clientId }
    if (grouped.isEmpty()) {
        pdf.paragraph("لا توجد فواتير مسجلة حتى الآن.", 11f, color = 0xFF5E6167.toInt())
    }
    grouped.forEach { (clientId, list) ->
        val name = if (grouped.size == 1 && !clientName.isNullOrBlank()) {
            clientName
        } else {
            nameById[clientId] ?: "موكل"
        }
        // Oldest invoice first (1, 2, 3 ...): the source list is newest-first.
        val ordered = if (list.all { it.invoiceNumber.trim().toIntOrNull() != null }) {
            list.sortedBy { it.invoiceNumber.trim().toInt() }
        } else {
            list.reversed()
        }
        pdf.clientSection(name, ordered)
    }

    val total = invoices.sumOf { it.total }
    val paid = invoices.sumOf { it.paid }
    pdf.totalsBlock(total, paid, (total - paid).coerceAtLeast(0.0))

    val balances = LinkedHashMap<String, Double>()
    grouped.forEach { (clientId, list) ->
        val name = nameById[clientId] ?: "موكل"
        balances[name] = (balances[name] ?: 0.0) + list.sumOf { (it.total - it.paid).coerceAtLeast(0.0) }
    }
    pdf.balancesList(balances)

    val reportName = if (grouped.size == 1 && !clientName.isNullOrBlank()) {
        "كشف حساب الموكل ($clientName)"
    } else if (clientName.isNullOrBlank()) {
        "كشف حساب (كافة الموكلين)"
    } else {
        "كشف حساب الموكل ($clientName)"
    }
    return pdf.writeToFile(File(context.cacheDir, "opened"), reportName)
}

/**
 * Tiny A4 PDF writer for the branded financial statement.
 *
 * Text goes through StaticLayout with an RTL text direction so Arabic is
 * shaped and ordered correctly (raw Canvas.drawText would not be).
 */
private class StatementPdf(private val context: Context) {
    val document = PdfDocument()
    private val pageWidth = 595
    private val pageHeight = 842
    private val margin = 36f
    private val footerSpace = 46f
    private val contentWidth = (pageWidth - margin * 2).toInt()

    private var pageNo = 0
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var y = 0f

    private val regular: Typeface =
        ResourcesCompat.getFont(context, R.font.cairo_600) ?: Typeface.DEFAULT
    private val boldFace: Typeface =
        ResourcesCompat.getFont(context, R.font.cairo_700) ?: Typeface.DEFAULT_BOLD

    private val ink = 0xFF1F2126.toInt()
    private val mutedInk = 0xFF5E6167.toInt()
    private val silverInk = 0xFF565C66.toInt()
    private val line = 0xFFD5D8DD.toInt()
    private val headerBg = 0xFFEDEFF2.toInt()
    private val silverBg = 0xFFF0F2F5.toInt()

    private fun startPage() {
        pageNo++
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNo).create())
        canvas = page?.canvas
        y = margin
    }

    private fun ensure(space: Float) {
        if (canvas == null) {
            startPage()
            return
        }
        if (y + space > pageHeight - margin - footerSpace) {
            closePage()
            startPage()
        }
    }

    private fun closePage() {
        val current = page ?: return
        val footerY = pageHeight - margin - 18f
        drawOn(current.canvas, "مكتب المحامي.محمد الخيواني وشركاؤه · واتساب 734840710 · تليقرام 771421919", 8f, regular, mutedInk, TextLayout.Alignment.ALIGN_CENTER, footerY)
        drawOn(current.canvas, "صفحة $pageNo", 7.5f, regular, mutedInk, TextLayout.Alignment.ALIGN_CENTER, footerY + 10f)
        document.finishPage(current)
        page = null
        canvas = null
    }

    private fun drawOn(
        target: Canvas,
        text: String,
        size: Float,
        tf: Typeface,
        color: Int,
        align: TextLayout.Alignment = TextLayout.Alignment.ALIGN_NORMAL,
        atY: Float,
        width: Int = contentWidth,
        x: Float = margin
    ) {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = tf
            this.color = color
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(false)
            .build()
        target.save()
        target.translate(x, atY)
        layout.draw(target)
        target.restore()
    }

    fun paragraph(
        text: String,
        size: Float,
        isBold: Boolean = false,
        color: Int = ink,
        align: TextLayout.Alignment = TextLayout.Alignment.ALIGN_NORMAL,
        leading: Float = 3f,
        inset: Float = 0f
    ) {
        val tf = if (isBold) boldFace else regular
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = tf
        }
        val width = (contentWidth - inset * 2).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(false)
            .build()
        ensure(layout.height + leading)
        canvas!!.save()
        canvas!!.translate(margin + inset, y)
        layout.draw(canvas!!)
        canvas!!.restore()
        y += layout.height + leading
    }

    private fun divider() {
        ensure(10f)
        val paint = Paint().apply {
            this.color = line
            strokeWidth = 0.8f
        }
        canvas!!.drawLine(margin, y, margin + contentWidth, y, paint)
        y += 9f
    }

    fun header() {
        startPage()
        val rawLogo = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.logo) }.getOrNull()
        if (rawLogo != null) {
            val logoHeight = 80f
            val logoWidth = logoHeight * rawLogo.width / rawLogo.height
            // Compress the logo before embedding: flatten it on white (no alpha mask),
            // drop to RGB_565 and keep 240 px of height, which is still sharper than
            // the printed size. This keeps each statement well under 1 MB.
            val targetH = 240
            val targetW = (targetH * rawLogo.width / rawLogo.height).coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(rawLogo, targetW, targetH, true)
            val flat = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val painter = Canvas(flat)
            painter.drawColor(android.graphics.Color.WHITE)
            painter.drawBitmap(scaled, 0f, 0f, null)
            scaled.recycle()
            val dst = Rect(
                ((pageWidth - logoWidth) / 2f).toInt(),
                y.toInt(),
                ((pageWidth + logoWidth) / 2f).toInt(),
                (y + logoHeight).toInt()
            )
            canvas!!.drawBitmap(flat, Rect(0, 0, flat.width, flat.height), dst, Paint(Paint.FILTER_BITMAP_FLAG))
            flat.recycle()
            y += logoHeight + 8f
        }
        paragraph(OFFICE_NAME, 17f, isBold = true, align = TextLayout.Alignment.ALIGN_CENTER, leading = 2f)
        paragraph(OFFICE_NAME_EN, 10f, color = silverInk, align = TextLayout.Alignment.ALIGN_CENTER, leading = 6f)
        val silverLine = Paint().apply {
            color = silverBg
            strokeWidth = 1.4f
        }
        canvas!!.drawLine(margin, y, margin + contentWidth, y, silverLine)
        y += 10f
        divider()
        paragraph("كشف حساب مالي تفصيلي", 13.5f, isBold = true, align = TextLayout.Alignment.ALIGN_CENTER, leading = 2f)
        val stamp = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date())
        paragraph("تاريخ التصدير: $stamp", 9f, color = mutedInk, align = TextLayout.Alignment.ALIGN_CENTER, leading = 6f)
    }

    fun clientSection(name: String, list: List<InvoiceRecord>) {
        ensure(52f)
        y += 6f
        val barHeight = 21f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerBg }
        canvas!!.drawRoundRect(margin, y, margin + contentWidth, y + barHeight, 6f, 6f, barPaint)
        drawOn(
            canvas!!, "الموكل: $name", 10.5f, boldFace, ink,
            TextLayout.Alignment.ALIGN_NORMAL, y + 4f,
            width = contentWidth - 16, x = margin + 8f
        )
        y += barHeight + 5f

        list.forEach { invoice ->
            val remaining = (invoice.total - invoice.paid).coerceAtLeast(0.0)
            val date = invoice.issueDate?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            paragraph("فاتورة ${invoice.invoiceNumber}$date", 9.5f, isBold = true, leading = 1f)
            paragraph(
                "الإجمالي: ${money(invoice.total)}     المدفوع: ${money(invoice.paid)}     " +
                    "المتبقي: ${money(remaining)}     الحالة: ${statusLabel(invoice.status)}",
                9f, color = mutedInk, leading = 2f
            )
        }
        val total = list.sumOf { it.total }
        val paid = list.sumOf { it.paid }
        paragraph(
            "إجمالي الموكل: ${money(total)} · المدفوع: ${money(paid)} · " +
                "المتبقي: ${money((total - paid).coerceAtLeast(0.0))}",
            9.5f, isBold = true, color = silverInk, leading = 4f
        )
    }

    fun totalsBlock(total: Double, paid: Double, remaining: Double) {
        ensure(140f)
        y += 8f
        val boxHeight = 74f
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = silverBg }
        canvas!!.drawRoundRect(margin, y, margin + contentWidth, y + boxHeight, 8f, 8f, boxPaint)
        val top = y
        y += 8f
        paragraph("إجمالي المستحقات: ${money(total)}", 10.5f, isBold = true, inset = 14f, leading = 2f)
        paragraph("إجمالي المدفوع: ${money(paid)}", 10.5f, isBold = true, inset = 14f, leading = 2f)
        paragraph("إجمالي المتبقي: ${money(remaining)}", 11.5f, isBold = true, color = silverInk, inset = 14f, leading = 2f)
        y = top + boxHeight + 8f
    }

    fun balancesList(balances: Map<String, Double>) {
        ensure(60f)
        y += 6f
        paragraph("ملخص أرصدة الموكلين", 12f, isBold = true, align = TextLayout.Alignment.ALIGN_CENTER, leading = 3f)
        divider()
        if (balances.isEmpty()) {
            paragraph("لا توجد أرصدة مستحقة.", 9.5f, color = mutedInk)
        }
        balances.entries.sortedByDescending { it.value }.forEach { (name, remaining) ->
            ensure(18f)
            paragraph("$name  —  المتبقي: ${money(remaining)}", 10f, leading = 2f)
        }
    }

    fun writeToFile(directory: File, reportName: String): File {
        closePage()
        directory.mkdirs()
        pruneOpenedFiles(directory)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val file = File(directory, "$reportName - $stamp.pdf")
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }
}

private var notificationPlayer: MediaPlayer? = null

/** Plays the office's custom chime when a new notification arrives. */
private fun playNotificationSound(context: Context) {
    runCatching {
        notificationPlayer?.release()
        notificationPlayer = MediaPlayer.create(context.applicationContext, R.raw.notification_chime)?.apply {
            setOnCompletionListener { it.release() }
            start()
        }
    }
}

private fun normalizePhone(phone: String): String {
    val trimmed = phone.trim()
    val digits = trimmed.filter { it.isDigit() || (it == '+' && trimmed.startsWith("+")) }
    return digits
}

private const val SMS_PREFIX = "مكتب المحامي.محمد الخيواني وشركاؤه يشعركم"

/** Opens the phone's SMS app with the recipient and the message already filled in. */
private fun openSmsComposer(context: Context, phone: String, message: String): Boolean {
    val number = normalizePhone(phone)
    if (number.length < 7) return false
    val sendTo = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
        putExtra("sms_body", message)
        putExtra(Intent.EXTRA_TEXT, message)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(sendTo); true }.getOrElse {
        runCatching {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(share, "إرسال الرسالة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}

/** Prepares the SMS for the client, or explains why it could not be opened. */
private fun sendClientSms(context: Context, phone: String?, message: String, onMessage: (String) -> Unit) {
    if (phone.isNullOrBlank()) {
        onMessage("لا يوجد رقم جوال مسجّل لهذا الموكل.")
        return
    }
    if (openSmsComposer(context, phone, message)) {
        onMessage("تم تجهيز رسالة SMS للموكل — اضغط إرسال في تطبيق الرسائل.")
    } else {
        onMessage("تعذر فتح تطبيق الرسائل النصية على هذا الجهاز.")
    }
}

private fun smsCaseOpened(caseNumber: String, caseType: String, plaintiff: String, defendant: String): String = buildString {
    append("$SMS_PREFIX بأنه تم قيد القضية رقم ${caseNumber.trim()} ${caseTypeLabel(caseType)}")
    if (plaintiff.isNotBlank()) append(" المدعي ${plaintiff.trim()}")
    if (defendant.isNotBlank()) append(" ضد المدعى عليه ${defendant.trim()}")
}

private fun smsHearing(caseNumber: String, hearingNumber: Int, scheduledAt: String): String =
    "$SMS_PREFIX بموعد جلسة القضية ${caseNumber.trim()} الجلسة رقم $hearingNumber ${arabicDateTime(scheduledAt)}"

private fun smsInvoice(
    charged: Double,
    credited: Double,
    caseNumber: String?,
    caseType: String?,
    remaining: Double
): String = buildString {
    append(SMS_PREFIX)
    if (charged > 0) {
        append(" بأنه تم قيد مبلغ ${money(charged)} عليكم")
        if (credited > 0) append(" وتم قيد مبلغ ${money(credited)} لكم في حسابكم")
    } else {
        append(" بأنه تم قيد مبلغ ${money(credited)} لكم في حسابكم")
    }
    if (!caseNumber.isNullOrBlank()) {
        append(" في القضية ${caseNumber.trim()} ${caseTypeLabel(caseType ?: "other")}")
    }
    append(" والمتبقي عندكم ${money(remaining)}")
}

private fun arabicDateTime(value: String): String {
    val normalized = value.trim().replace(' ', 'T')
    val formats = listOf("yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd")
    val date = formats.firstNotNullOfOrNull { pattern ->
        runCatching { SimpleDateFormat(pattern, Locale.US).parse(normalized) }.getOrNull()
    } ?: return value
    val dayName = SimpleDateFormat("EEEE", Locale("ar")).format(date)
    val datePart = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(date)
    val timePart = SimpleDateFormat("HH:mm", Locale.US).format(date)
    return "يوم $dayName $datePart الساعة $timePart"
}

private fun shareBackup(context: Context, json: String, email: String) {
    val dir = File(context.cacheDir, "backups").apply { mkdirs() }
    val file = File(dir, "alkhiwani-backup.json")
    file.writeText(json, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية — مكتب المحامي.محمد الخيواني وشركاؤه")
        if (email.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "إرسال النسخة الاحتياطية").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private data class DriveEntry(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mimeType: String,
    val modifiedAt: Long
)

private data class DriveSyncResult(val saved: Int, val failed: Int, val backupSaved: Boolean)

/**
 * Minimal Google Drive bridge built on the Storage Access Framework.
 *
 * The administrator picks a Google Drive folder once; its tree URI is persisted
 * and every PDF/image plus the full JSON backup is written straight into that
 * folder through the Drive document provider.
 */
private object DriveVault {
    private const val PREFS = "alkhiwani_drive"
    private const val KEY_TREE = "tree_uri"
    private const val KEY_NAME = "folder_name"
    private const val KEY_SYNCED = "synced_paths"
    private const val KEY_LAST_BACKUP = "last_backup_at"
    private const val KEY_TARGET = "target_doc_id"
    private const val TARGET_FOLDER = "Al-Khiwani"
    private const val BACKUP_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isLinked(context: Context): Boolean = treeUri(context) != null

    /** True when the persisted Drive folder permission is still granted. */
    fun hasAccess(context: Context): Boolean {
        val tree = treeUri(context) ?: return false
        return context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
    }

    fun treeUri(context: Context): Uri? =
        prefs(context).getString(KEY_TREE, null)?.takeIf { it.isNotBlank() }?.let(Uri::parse)

    /**
     * The effective folder for every file: a "Al-Khiwani" folder inside the
     * linked Drive folder (created automatically when missing).
     */
    fun targetUri(context: Context): Uri? {
        val tree = treeUri(context) ?: return null
        val prefs = prefs(context)
        if (!documentExists(context, tree)) {
            // The linked Drive folder itself is gone: drop the dead link so it
            // can be connected again from settings.
            prefs.edit().remove(KEY_TREE).remove(KEY_NAME).remove(KEY_TARGET).apply()
            return null
        }
        val cached = prefs.getString(KEY_TARGET, null)?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (cached != null) {
            // Reuse the cached folder only while it still exists in Drive;
            // if it was deleted or moved, drop the cache and resolve again.
            if (documentExists(context, cached)) return cached
            prefs.edit().remove(KEY_TARGET).apply()
        }
        if (folderName(context).equals(TARGET_FOLDER, true)) {
            prefs.edit().putString(KEY_TARGET, tree.toString()).apply()
            return tree
        }
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        var target: Uri? = null
        runCatching {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR &&
                        cursor.getString(1)?.equals(TARGET_FOLDER, true) == true
                    ) {
                        target = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
                        break
                    }
                }
            }
        }
        if (target == null) {
            target = runCatching {
                DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, TARGET_FOLDER)
            }.getOrNull()
        }
        target?.let { prefs.edit().putString(KEY_TARGET, it.toString()).apply() }
        return target
    }

    /** True when a cached Drive document still exists and is reachable. */
    private fun documentExists(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null, null, null
        )?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    fun folderName(context: Context): String =
        prefs(context).getString(KEY_NAME, "").orEmpty()

    fun lastBackupAt(context: Context): Long = prefs(context).getLong(KEY_LAST_BACKUP, 0L)

    fun syncedCount(context: Context): Int =
        prefs(context).getStringSet(KEY_SYNCED, null)?.size ?: 0

    fun connect(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        prefs(context).edit()
            .putString(KEY_TREE, uri.toString())
            .putString(KEY_NAME, uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/').orEmpty())
            .remove(KEY_TARGET)
            .apply()
        // Create the "Al-Khiwani" folder right away so backups and every
        // synced file land in one place.
        targetUri(context)
        true
    }.getOrDefault(false)

    fun disconnect(context: Context) {
        val uri = treeUri(context)
        if (uri != null) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        prefs(context).edit().remove(KEY_TREE).remove(KEY_NAME).remove(KEY_TARGET).apply()
    }

    /** Writes [bytes] as a new file inside the linked Drive folder, verifying the write. */
    fun save(context: Context, name: String, mimeType: String, bytes: ByteArray): Boolean {
        val parent = targetUri(context) ?: return false
        val resolver = context.contentResolver
        val safeMime = mimeType.ifBlank { "application/octet-stream" }
        val docUri = runCatching {
            DocumentsContract.createDocument(resolver, parent, safeMime, safeFileName(name, safeMime))
        }.getOrNull() ?: return false
        val written = runCatching {
            resolver.openOutputStream(docUri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
        if (!written) {
            // Never leave an empty 0-byte file behind in Drive.
            runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
            return false
        }
        return true
    }

    /** Lists the files currently stored in the linked Drive folder. */
    fun list(context: Context): List<DriveEntry> {
        val tree = treeUri(context) ?: return emptyList()
        val target = targetUri(context) ?: return emptyList()
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getDocumentId(target)
        )
        val entries = ArrayList<DriveEntry>()
        runCatching {
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    entries.add(
                        DriveEntry(
                            uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                            name = cursor.getString(1) ?: "ملف",
                            size = if (cursor.isNull(2)) 0L else cursor.getLong(2),
                            mimeType = cursor.getString(3) ?: "application/octet-stream",
                            modifiedAt = if (cursor.isNull(4)) 0L else cursor.getLong(4)
                        )
                    )
                }
            }
        }
        return entries.sortedByDescending { it.modifiedAt }
    }

    fun open(context: Context, entry: DriveEntry): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(entry.uri, entry.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)

    fun delete(context: Context, entry: DriveEntry): Boolean = runCatching {
        DocumentsContract.deleteDocument(context.contentResolver, entry.uri)
    }.getOrDefault(false)

    /**
     * Mirrors every file that is not yet in Drive (incoming, outgoing and
     * archived), and writes a fresh JSON backup at most once every 24 hours.
     */
    suspend fun autoSync(
        context: Context,
        repository: LawRepository,
        data: PortalData,
        forceBackup: Boolean = false
    ): DriveSyncResult {
        if (!isLinked(context)) return DriveSyncResult(0, 0, false)
        val prefs = prefs(context)
        val synced = prefs.getStringSet(KEY_SYNCED, null)?.toMutableSet() ?: mutableSetOf()

        val pending = LinkedHashMap<String, Pair<String, String>>()
        fun add(path: String?, name: String, mime: String?) {
            if (path.isNullOrBlank()) return
            pending.putIfAbsent(path, name to (mime ?: "application/octet-stream"))
        }
        data.documents.forEach { doc ->
            add(doc.storagePath, "${doc.title} - ${doc.clientName ?: "بدون موكل"}", doc.mimeType)
        }
        runCatching { repository.loadArchivedDocuments() }.getOrDefault(emptyList()).forEach { doc ->
            add(doc.storagePath, "${doc.title} - ${doc.clientName ?: "بدون موكل"} (مؤرشف)", doc.mimeType)
        }
        data.invoices.forEach { invoice ->
            add(invoice.attachmentPath, "فاتورة ${invoice.invoiceNumber} - ${invoice.clientName ?: "بدون موكل"}", invoice.attachmentMime)
        }
        data.consultations.forEach { consultation ->
            add(consultation.attachmentPath, "استشارة - ${consultation.clientName ?: "موكل"} - ${consultation.subject}", consultation.attachmentMime)
        }

        var saved = 0
        var failed = 0
        pending.forEach { (path, meta) ->
            if (synced.contains(path)) return@forEach
            val ok = try {
                val bytes = repository.downloadFile(path)
                bytes.isNotEmpty() && save(context, meta.first, meta.second, bytes)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (ok) {
                synced.add(path)
                saved++
            } else {
                failed++
            }
        }
        if (saved > 0) prefs.edit().putStringSet(KEY_SYNCED, synced).apply()

        var backupSaved = false
        val now = System.currentTimeMillis()
        if (forceBackup || now - prefs.getLong(KEY_LAST_BACKUP, 0L) >= BACKUP_INTERVAL_MS) {
            backupSaved = runCatching {
                val json = repository.buildBackup()
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                save(
                    context,
                    "نسخة احتياطية - مكتب المحامي.محمد الخيواني وشركاؤه - $stamp.json",
                    "application/json",
                    json.toByteArray(Charsets.UTF_8)
                )
            }.getOrDefault(false)
            if (backupSaved) prefs.edit().putLong(KEY_LAST_BACKUP, now).apply()
        }
        return DriveSyncResult(saved, failed, backupSaved)
    }

    private fun safeFileName(name: String, mimeType: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "file" }
        if (cleaned.contains('.')) return cleaned
        return cleaned + extensionFor(mimeType)
    }
}

private fun extensionFor(mimeType: String?): String = when {
    mimeType == null -> ""
    mimeType.contains("pdf", true) -> ".pdf"
    mimeType.contains("jpeg", true) || mimeType.contains("jpg", true) -> ".jpg"
    mimeType.contains("png", true) -> ".png"
    mimeType.contains("word", true) -> ".docx"
    mimeType.contains("json", true) -> ".json"
    else -> ""
}
