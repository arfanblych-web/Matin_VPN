package com.matin.vpn

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MatinVpnScreen() }
    }
}

@Composable
private fun MatinVpnScreen() {
    val context = LocalContext.current
    val profileStore = remember(context) { ProfileStore(context) }
    var profileInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("پروفایل‌ها به‌صورت رمزگذاری‌شده روی دستگاه نگهداری می‌شوند.") }
    val profiles = remember(profileStore) {
        mutableStateListOf<String>().apply { addAll(profileStore.load()) }
    }

    fun startVpn(profile: String) {
        val serviceIntent = Intent(context, MatinVpnService::class.java)
            .putExtra(MatinVpnService.EXTRA_PROFILE, profile)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
        message = "درخواست اتصال ارسال شد؛ در حال راه‌اندازی موتور VPN..."
    }
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val selectedProfile = profiles.lastOrNull()
            if (selectedProfile != null) {
                startVpn(selectedProfile)
            } else {
                message = "ابتدا یک پروفایل معتبر اضافه کنید."
            }
        } else {
            message = "درخواست مجوز VPN لغو شد."
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF43D19E),
            background = Color(0xFF101820),
            surface = Color(0xFF1A2732)
        )
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Spacer(Modifier.height(12.dp))
                    Text("MATIN VPN", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("فیلترشکن متین", fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    Text("مدیریت امن پروفایل‌های اتصال",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("●", fontSize = 36.sp, color = MaterialTheme.colorScheme.primary)
                            Text("اتصال با موتور sing-box", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text("یک پروفایل معتبر VLESS، VMess یا Shadowsocks انتخاب و به موتور VPN ارسال می‌شود.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val selectedProfile = profiles.lastOrNull()
                                    if (selectedProfile == null) {
                                        message = "ابتدا لینک پروفایل سرور را اضافه کنید."
                                    } else {
                                        val permissionIntent = VpnService.prepare(context)
                                        if (permissionIntent == null) {
                                            startVpn(selectedProfile)
                                        } else {
                                            vpnPermissionLauncher.launch(permissionIntent)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("اتصال به آخرین پروفایل")
                            }
                            OutlinedButton(
                                onClick = {
                                    context.stopService(Intent(context, MatinVpnService::class.java))
                                    message = "درخواست قطع VPN ارسال شد."
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("قطع اتصال")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = profileInput,
                        onValueChange = { profileInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("لینک پروفایل") },
                        placeholder = { Text("vless:// ، vmess:// یا ss://") },
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(16.dp)
                    )

                    Button(
                        onClick = {
                            val candidate = profileInput.trim()
                            val supported = candidate.startsWith("vless://", true) ||
                                candidate.startsWith("vmess://", true) ||
                                candidate.startsWith("ss://", true)

                            when {
                                candidate.isEmpty() ->
                                    message = "ابتدا لینک پروفایل را وارد کنید."
                                !supported ->
                                    message = "فرمت پشتیبانی نمی‌شود. از vless://، vmess:// یا ss:// استفاده کنید."
                                profiles.contains(candidate) ->
                                    message = "این پروفایل قبلاً اضافه شده است."
                                else -> {
                                    val updated = profiles.toList() + candidate
                                    if (profileStore.save(updated)) {
                                        profiles.add(candidate)
                                        profileInput = ""
                                        message = "پروفایل با رمزگذاری ذخیره شد."
                                    } else {
                                        message = "ذخیره امن انجام نشد؛ دوباره تلاش کنید."
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("افزودن و ذخیره امن")
                    }

                    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)

                    if (profiles.isNotEmpty()) {
                        Text("پروفایل‌های ذخیره‌شده (" + profiles.size + ")",
                            modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Bold)
                        profiles.toList().forEachIndexed { index, savedProfile ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("پروفایل " + (index + 1), fontWeight = FontWeight.SemiBold)
                                        Text(savedProfile.substringBefore("://").uppercase(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = {
                                        val updated = profiles.toList().filterNot { it == savedProfile }
                                        if (profileStore.save(updated)) {
                                            profiles.remove(savedProfile)
                                            message = "پروفایل حذف شد."
                                        } else {
                                            message = "حذف ذخیره نشد؛ دوباره تلاش کنید."
                                        }
                                    }) {
                                        Text("حذف")
                                    }
                                }
                            }
                        }
                    }

                    Text("Matin VPN • نسخه 0.3.0", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
