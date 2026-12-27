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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF0A1424)
private val Panel = Color(0xFF14243A)
private val Blue = Color(0xFF238BFF)
private val Cyan = Color(0xFF55C7FF)
private val Muted = Color(0xFF9BAFC8)

private const val DEFAULT_VLESS_PROFILE =
    "vless://56552708-b1f8-47d1-a40b-d9064da2545d@xray2-direct-mci1-fs-ce.freesocks.work:443?security=reality&encryption=none&pbk=7j3hmlHrEDk3Kjx-dFG3E3jf0c6PZF45trIPFsuKWmI&headerType=none&fp=chrome&type=tcp&flow=xtls-rprx-vision&sni=dl.google.com#Matin-Test"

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
    val clipboardManager = LocalClipboardManager.current
    val profileStore = remember(context) { ProfileStore(context) }
    var profileInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("برای شروع، یک پروفایل معتبر اضافه یا انتخاب کنید.") }
    var vpnStatus by remember { mutableStateOf("قطع") }
    var selectedProfile by remember { mutableIntStateOf(0) }
    val profiles = remember(profileStore, initialProfile) {
        val loaded = profileStore.load().toMutableList()
        val imported = initialProfile?.trim()?.takeIf {
            it.startsWith("vless://", true) || it.startsWith("vmess://", true) || it.startsWith("ss://", true)
        }
        if (imported != null && imported !in loaded) loaded.add(imported)
        if (loaded.isEmpty()) loaded.add(DEFAULT_VLESS_PROFILE)
        if (loaded != profileStore.load()) profileStore.save(loaded)
        mutableStateListOf<String>().apply { addAll(loaded) }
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
        try {
            val serviceIntent = Intent(context, MatinVpnService::class.java)
                .putExtra(MatinVpnService.EXTRA_PROFILE, profile)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(serviceIntent)
            else context.startService(serviceIntent)
            vpnStatus = "در حال اتصال"
            message = "درخواست اتصال ارسال شد؛ در حال بررسی سرور..."
        } catch (error: SecurityException) {
            vpnStatus = "خطا"
            message = "مجوز شروع سرویس VPN رد شد: ${error.message ?: "دسترسی لازم صادر نشده است."}"
        } catch (error: IllegalStateException) {
            vpnStatus = "خطا"
            message = "اندروید اجازه اجرای سرویس در وضعیت فعلی برنامه را نداد. برنامه را باز نگه دارید و دوباره تلاش کنید."
        } catch (error: Exception) {
            vpnStatus = "خطا"
            message = "شروع اتصال ناموفق بود: ${error.message ?: error.javaClass.simpleName}"
        }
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
                                        val updated = profiles.toMutableList().apply { removeAt(index) }
                                        if (profileStore.save(updated)) {
                                            profiles.removeAt(index)
                                            selectedProfile = when {
                                                profiles.isEmpty() -> 0
                                                selectedProfile > index -> selectedProfile - 1
                                                selectedProfile == index -> minOf(index, profiles.lastIndex)
                                                else -> selectedProfile
                                            }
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
                    OutlinedButton(
                        onClick = {
                            val copied = clipboardManager.getText()?.text.orEmpty().trim()
                            if (copied.isBlank()) {
                                message = "متنی در کلیپ‌بورد وجود ندارد."
                            } else {
                                profileInput = copied
                                message = "متن کلیپ‌بورد در کادر پروفایل قرار گرفت؛ قبل از افزودن، لینک را بررسی کنید."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("چسباندن لینک از کلیپ‌بورد") }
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
                    Text("MATIN VPN  •  0.4.0", color = Color(0xFF60758E), fontSize = 11.sp)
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
