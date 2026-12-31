package com.matin.vpn

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val Navy = Color(0xFF0A1424)
private val Panel = Color(0xFF14243A)
private val Blue = Color(0xFF238BFF)
private val Cyan = Color(0xFF55C7FF)
private val Muted = Color(0xFF9BAFC8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val sharedProfile = Regex("""(?:vless|vmess|ss)://\S+""", RegexOption.IGNORE_CASE)
            .find(sharedText)?.value ?: intent?.dataString
        setContent { MatinVpnScreen(initialProfile = sharedProfile) }
    }
}

@Composable
private fun MatinVpnScreen(initialProfile: String? = null) {
    val context = LocalContext.current
    val profileStore = remember(context) { ProfileStore(context) }
    var profileInput by remember(initialProfile) { mutableStateOf(initialProfile.orEmpty()) }
    var message by remember { mutableStateOf("برای شروع، یک پروفایل معتبر اضافه یا انتخاب کنید.") }
    var vpnStatus by remember { mutableStateOf("قطع") }
    var selectedProfile by remember { mutableIntStateOf(0) }
    val profiles = remember(profileStore) {
        mutableStateListOf<String>().apply { addAll(profileStore.load()) }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != MatinVpnService.ACTION_STATUS) return
                vpnStatus = intent.getStringExtra(MatinVpnService.EXTRA_STATUS) ?: "نامشخص"
                message = intent.getStringExtra(MatinVpnService.EXTRA_MESSAGE) ?: message
            }
        }
        val filter = IntentFilter(MatinVpnService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    fun startVpn(profile: String) {
        val serviceIntent = Intent(context, MatinVpnService::class.java).putExtra(MatinVpnService.EXTRA_PROFILE, profile)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(serviceIntent)
        else context.startService(serviceIntent)
        vpnStatus = "در حال اتصال"
        message = "پروفایل به موتور VPN ارسال شد؛ منتظر نتیجه هستیم."
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            profiles.getOrNull(selectedProfile)?.let(::startVpn) ?: run { message = "ابتدا یک پروفایل انتخاب کنید." }
        } else {
            vpnStatus = "قطع"
            message = "مجوز VPN صادر نشد."
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Blue, onPrimary = Color.White, background = Navy,
        surface = Panel, onSurface = Color.White, onSurfaceVariant = Muted
    )) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Navy) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("MATIN VPN", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text("فیلترشکن متین", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                            Text("اتصال امن، ساده و سریع", color = Muted, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    brush = Brush.linearGradient(listOf(Blue, Color(0xFF1552A5))),
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("M", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(116.dp).background(Brush.radialGradient(listOf(Color(0xFF245A91), Panel)), CircleShape), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(88.dp).background(Brush.linearGradient(listOf(Blue, Color(0xFF1764C5))), CircleShape), contentAlignment = Alignment.Center) {
                                    Text("⏻", color = Color.White, fontSize = 48.sp)
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(vpnStatus, color = if (vpnStatus == "هسته فعال") Cyan else Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text(message, color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
                            Spacer(Modifier.height(18.dp))
                            Button(onClick = {
                                val profile = profiles.getOrNull(selectedProfile)
                                if (profile == null) message = "ابتدا لینک سرور معتبر را اضافه و انتخاب کنید."
                                else {
                                    val permission = VpnService.prepare(context)
                                    if (permission == null) startVpn(profile) else vpnPermissionLauncher.launch(permission)
                                }
                            }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                                Text("اتصال به سرور انتخابی", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = {
                                context.stopService(Intent(context, MatinVpnService::class.java))
                                vpnStatus = "قطع"
                                message = "درخواست قطع اتصال ارسال شد."
                            }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(16.dp)) { Text("قطع اتصال") }
                        }
                    }

                    Text("وضعیت شبکه", Modifier.fillMaxWidth(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard("پینگ", "—", "ms", Modifier.weight(1f))
                        MetricCard("دانلود", "—", "Mbps", Modifier.weight(1f))
                        MetricCard("آپلود", "—", "Mbps", Modifier.weight(1f))
                    }
                    Text("سرور و پروفایل‌ها", Modifier.fillMaxWidth(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (profiles.isEmpty()) {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                            Text("هنوز پروفایلی ذخیره نشده است.", Modifier.padding(16.dp), color = Muted)
                        }
                    } else {
                        profiles.toList().forEachIndexed { index, saved ->
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = if (selectedProfile == index) Color(0xFF1B3C61) else Panel)) {
                                Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = selectedProfile == index, onClick = { selectedProfile = index }, colors = RadioButtonDefaults.colors(selectedColor = Cyan))
                                    Column(Modifier.weight(1f)) {
                                        Text("سرور " + (index + 1), color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text(saved.substringBefore("://").uppercase(), color = Muted, fontSize = 11.sp)
                                    }
                                    TextButton(onClick = {
                                        val updated = profiles.toList().filterNot { it == saved }
                                        if (profileStore.save(updated)) {
                                            profiles.remove(saved)
                                            selectedProfile = selectedProfile.coerceIn(0, (profiles.size - 1).coerceAtLeast(0))
                                            message = "پروفایل حذف شد."
                                        } else message = "حذف پروفایل ذخیره نشد."
                                    }) { Text("حذف", color = Color(0xFFFF8B8B)) }
                                }
                            }
                        }
                    }

                    OutlinedTextField(value = profileInput, onValueChange = { profileInput = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("لینک پروفایل سرور") }, placeholder = { Text("vless://  یا vmess://  یا ss://") },
                        minLines = 2, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Cyan, focusedLabelColor = Cyan,
                            unfocusedBorderColor = Color(0xFF38506B), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    Button(onClick = {
                        val candidate = profileInput.trim()
                        val supported = candidate.startsWith("vless://", true) || candidate.startsWith("vmess://", true) || candidate.startsWith("ss://", true)
                        when {
                            candidate.isEmpty() -> message = "لینک پروفایل را وارد کنید."
                            !supported -> message = "فقط لینک‌های VLESS، VMess و Shadowsocks پشتیبانی می‌شوند."
                            profiles.contains(candidate) -> message = "این پروفایل قبلاً اضافه شده است."
                            else -> {
                                val updated = profiles.toList() + candidate
                                if (profileStore.save(updated)) {
                                    profiles.add(candidate)
                                    selectedProfile = profiles.lastIndex
                                    profileInput = ""
                                    message = "پروفایل به‌صورت رمزگذاری‌شده ذخیره شد."
                                } else message = "ذخیره امن ناموفق بود."
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                        Text("＋ افزودن پروفایل", fontWeight = FontWeight.Bold)
                    }
                    Text("اتصال واقعی به یک سرور معتبر نیاز دارد. اعداد سرعت و پینگ تا زمان پیاده‌سازی سنجش زنده نمایش داده نمی‌شوند.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    AiAssistantCard()
                    Text("MATIN VPN  •  0.5.0", color = Color(0xFF60758E), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(5.dp))
            Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(unit, color = Muted, fontSize = 10.sp)
        }
    }
}


@Composable
private fun AiAssistantCard() {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("matin_ai_settings", Context.MODE_PRIVATE)
    }
    var serverUrl by remember { mutableStateOf(preferences.getString("server_url", "") ?: "") }
    var apiKey by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var sources by remember { mutableStateOf(emptyList<String>()) }
    var notes by remember { mutableStateOf(emptyList<String>()) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("دستیار هوشمند متین", color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                "درباره برنامه، پروفایل‌ها و خطاهای اتصال سؤال بپرس.",
                color = Muted,
                fontSize = 12.sp
            )
            OutlinedTextField(
                value = serverUrl,
                onValueChange = {
                    serverUrl = it
                    preferences.edit().putString("server_url", it.trim()).apply()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("آدرس سرور API") },
                placeholder = { Text("https://your-service.onrender.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("کلید API") },
                placeholder = { Text("کلید محرمانه سرور") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("سؤال شما") },
                placeholder = { Text("مثلاً چرا پروفایل من متصل نمی‌شود؟") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = {
                    val url = serverUrl.trim()
                    val key = apiKey.trim()
                    val prompt = question.trim()
                    when {
                        !url.startsWith("https://") -> error = "آدرس سرور باید با https:// شروع شود."
                        key.isBlank() -> error = "کلید API را وارد کنید."
                        prompt.length < 2 -> error = "سؤال را کامل‌تر بنویسید."
                        else -> {
                            error = ""
                            loading = true
                            scope.launch {
                                try {
                                    val result = AiAssistantClient.ask(url, key, prompt)
                                    answer = result.answer
                                    sources = result.sources
                                    notes = result.reviewNotes
                                } catch (exception: Exception) {
                                    error = exception.message ?: "ارتباط با دستیار برقرار نشد."
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(15.dp)
            ) {
                Text(if (loading) "در حال دریافت پاسخ..." else "پرسیدن از هوش مصنوعی")
            }
            if (error.isNotBlank()) {
                Text(error, color = Color(0xFFFF9292), fontSize = 12.sp)
            }
            if (answer.isNotBlank()) {
                Divider(color = Color(0xFF38506B))
                Text("پاسخ دستیار", color = Cyan, fontWeight = FontWeight.Bold)
                Text(answer, color = Color.White, fontSize = 13.sp, lineHeight = 21.sp)
                if (sources.isNotEmpty()) {
                    Text("منابع: " + sources.joinToString("، "), color = Muted, fontSize = 11.sp)
                }
                notes.forEach { note ->
                    Text(note, color = Color(0xFFFFD27A), fontSize = 11.sp)
                }
            }
            Text(
                "امنیت: کلید API فقط در حافظه موقت این صفحه نگهداری می‌شود؛ با بستن برنامه دوباره باید وارد شود. برای انتشار عمومی، احراز هویت کاربرمحور لازم است.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
        }
    }
}
