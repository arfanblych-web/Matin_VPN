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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import java.util.Locale

private val Navy = Color(0xFF071426)
private val Panel = Color(0xFF10243D)
private val Panel2 = Color(0xFF163252)
private val Blue = Color(0xFF168BFF)
private val Cyan = Color(0xFF43D7FF)
private val Muted = Color(0xFF9DB3CC)
private val Green = Color(0xFF28D987)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val sharedProfile = Regex("""(?:vless|vmess|ss|trojan)://\\S+""", RegexOption.IGNORE_CASE).find(shared)?.value ?: intent?.dataString
        setContent { MatinVpnScreen(sharedProfile) }
    }
}

@Composable
private fun MatinVpnScreen(initialProfile: String? = null) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val store = remember(context) { ProfileStore(context) }
    val profiles = remember(store) { mutableStateListOf<String>().apply { addAll(store.load()) } }
    var input by remember(initialProfile) { mutableStateOf(initialProfile.orEmpty()) }
    var selected by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("قطع") }
    var message by remember { mutableStateOf("برای شروع، یک سرور اضافه یا انتخاب کنید.") }
    var rx by remember { mutableLongStateOf(0L) }
    var tx by remember { mutableLongStateOf(0L) }
    var rxRate by remember { mutableLongStateOf(0L) }
    var txRate by remember { mutableLongStateOf(0L) }
    var previousRx by remember { mutableLongStateOf(0L) }
    var previousTx by remember { mutableLongStateOf(0L) }
    var connectedSince by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                if (i?.action != MatinVpnService.ACTION_STATUS) return
                status = i.getStringExtra(MatinVpnService.EXTRA_STATUS) ?: status
                message = i.getStringExtra(MatinVpnService.EXTRA_MESSAGE) ?: message
                val nextRx = i.getLongExtra(MatinVpnService.EXTRA_RX, rx)
                val nextTx = i.getLongExtra(MatinVpnService.EXTRA_TX, tx)
                rxRate = (nextRx - previousRx).coerceAtLeast(0L)
                txRate = (nextTx - previousTx).coerceAtLeast(0L)
                previousRx = nextRx
                previousTx = nextTx
                rx = nextRx
                tx = nextTx
                if (status == "تونل فعال" && connectedSince == 0L) connectedSince = System.currentTimeMillis()
                if (status == "قطع" || status == "خطا") { connectedSince = 0L; elapsed = 0L; rxRate = 0L; txRate = 0L; previousRx = 0L; previousTx = 0L }
            }
        }
        val filter = IntentFilter(MatinVpnService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    LaunchedEffect(connectedSince) {
        while (connectedSince != 0L) {
            elapsed = (System.currentTimeMillis() - connectedSince) / 1000
            kotlinx.coroutines.delay(1000)
        }
    }

    fun start(profile: String) {
        val i = Intent(context, MatinVpnService::class.java).putExtra(MatinVpnService.EXTRA_PROFILE, profile)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
        status = "در حال اتصال"
        message = "درخواست اتصال به sing-box ارسال شد."
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) profiles.getOrNull(selected)?.let(::start)
        else { status = "قطع"; message = "مجوز VPN صادر نشد." }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Blue, secondary = Cyan, background = Navy, surface = Panel)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Navy) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                    contentPadding = PaddingValues(top = 22.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("MATIN VPN", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                Text("فیلترشکن متین", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                                Text("اتصال امن با هسته sing-box", color = Muted, fontSize = 12.sp)
                            }
                            Box(Modifier.size(58.dp).background(Brush.linearGradient(listOf(Color(0xFF35C9FF), Color(0xFF0756C9))), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Security, null, tint = Color.White, modifier = Modifier.size(36.dp))
                            }
                        }
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(28.dp)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(116.dp).background(Brush.radialGradient(listOf(Color(0xFF174E83), Panel)), CircleShape), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(86.dp).background(Brush.linearGradient(listOf(Blue, Color(0xFF0750B5))), CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Wifi, null, tint = Color.White, modifier = Modifier.size(44.dp))
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(status, color = if (status == "تونل فعال") Green else Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                                Text(message, color = Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = {
                                        val p = profiles.getOrNull(selected)
                                        if (p == null) message = "ابتدا یک پروفایل معتبر اضافه کنید."
                                        else {
                                            val intent = VpnService.prepare(context)
                                            if (intent == null) start(p) else permission.launch(intent)
                                        }
                                    },
                                    enabled = status != "در حال اتصال" && status != "تونل فعال",
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    shape = RoundedCornerShape(17.dp)
                                ) { Text("اتصال", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                                OutlinedButton(
                                    onClick = {
                                        context.startService(Intent(context, MatinVpnService::class.java).setAction(MatinVpnService.ACTION_STOP))
                                        status = "قطع"; connectedSince = 0L
                                    },
                                    enabled = status == "تونل فعال" || status == "در حال اتصال",
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    shape = RoundedCornerShape(15.dp)
                                ) { Text("قطع اتصال") }
                                Text("مدت اتصال: ${formatDuration(elapsed)}", color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    item {
                        Text("آمار ترافیک تونل", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricCard("دریافت", formatBytes(rx), "سرعت: " + formatRate(rxRate), Modifier.weight(1f))
                            MetricCard("ارسال", formatBytes(tx), "سرعت: " + formatRate(txRate), Modifier.weight(1f))
                        }
                        Text("آمار از رابط TUN خوانده می‌شود؛ اگر سیستم‌عامل دسترسی ندهد مقدار صفر/ناموجود می‌ماند.", color = Muted, fontSize = 10.sp)
                    }
                    item { Text("سرورها و پروفایل‌ها", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    itemsIndexed(profiles) { index, profile ->
                        Card(colors = CardDefaults.cardColors(containerColor = if (selected == index) Panel2 else Panel), shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected == index, onClick = { selected = index })
                                Column(Modifier.weight(1f)) {
                                    Text(profile.substringAfter("#", "سرور ${index + 1}").take(32), color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(profile.substringBefore("://").uppercase(Locale.ROOT), color = Muted, fontSize = 11.sp)
                                }
                                IconButton(onClick = {
                                    if (status == "تونل فعال" && selected == index) message = "برای حذف سرور، ابتدا اتصال را قطع کنید."
                                    else {
                                        val updated = profiles.toMutableList().also { it.removeAt(index) }
                                        if (store.save(updated)) {
                                            profiles.removeAt(index)
                                            selected = if (profiles.isEmpty()) 0 else selected.coerceAtMost(profiles.lastIndex)
                                            message = "پروفایل حذف شد."
                                        } else message = "ذخیره تغییرات ناموفق بود."
                                    }
                                }) { Icon(Icons.Default.Delete, "حذف", tint = Color(0xFFFF8585)) }
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = input, onValueChange = { input = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text("لینک کانفیگ یا اشتراک") },
                            placeholder = { Text("vless:// ...") }, minLines = 2,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(16.dp)
                        )
                        OutlinedButton(onClick = {
                            val value = clipboard.getText()?.text.orEmpty().trim()
                            if (value.isBlank()) message = "کلیپ‌بورد خالی است." else input = value
                        }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("چسباندن از کلیپ‌بورد")
                        }
                        Button(onClick = {
                            val candidate = input.trim()
                            val ok = listOf("vless://", "vmess://", "ss://", "trojan://").any { candidate.startsWith(it, true) }
                            when {
                                candidate.isEmpty() -> message = "لینک کانفیگ را وارد کنید."
                                !ok -> message = "فرمت لینک پشتیبانی نمی‌شود."
                                profiles.contains(candidate) -> message = "این پروفایل قبلاً اضافه شده است."
                                else -> {
                                    val updated = profiles.toList() + candidate
                                    if (store.save(updated)) { profiles.add(candidate); selected = profiles.lastIndex; input = ""; message = "پروفایل امن ذخیره شد." }
                                    else message = "ذخیره امن ناموفق بود."
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(15.dp)) { Text("افزودن سرور") }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Speed, null, tint = Cyan)
                            Spacer(Modifier.width(8.dp))
                            Text("نسخه 0.5.0 • اتصال از طریق VpnService و sing-box", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, rate: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(5.dp))
            Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(rate, color = Cyan, fontSize = 11.sp)
        }
    }
}
private fun formatRate(value: Long): String = formatBytes(value) + "/s"
private fun formatBytes(value: Long): String = when {
    value < 1024 -> "${value} B"
    value < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", value / 1024.0)
    value < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f MB", value / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.2f GB", value / (1024.0 * 1024 * 1024))
}
private fun formatDuration(seconds: Long): String = String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
