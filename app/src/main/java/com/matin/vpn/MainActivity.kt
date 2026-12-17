package com.matin.vpn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
    var profile by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("هنوز پروفایلی اضافه نشده است") }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF43D19E),
            background = androidx.compose.ui.graphics.Color(0xFF101820),
            surface = androidx.compose.ui.graphics.Color(0xFF1A2732)
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Spacer(Modifier.height(24.dp))
                Text("MATIN VPN", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold)
                Text("فیلترشکن متین", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("مدیریت امن پروفایل‌های اتصال", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("●", fontSize = 42.sp, color = MaterialTheme.colorScheme.primary)
                        Text("هنوز متصل نیستید", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text("نسخهٔ اولیه؛ اتصال واقعی هنوز فعال نشده است.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { message = "اتصال در نسخهٔ بعدی و پس از افزودن هستهٔ VPN فعال می‌شود." },
                            enabled = false, modifier = Modifier.fillMaxWidth()) {
                            Text("اتصال")
                        }
                    }
                }
                OutlinedTextField(
                    value = profile,
                    onValueChange = { profile = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک پروفایل (VLESS / VMess / Shadowsocks)") },
                    minLines = 2
                )
                Button(
                    onClick = {
                        message = if (profile.isBlank()) "ابتدا لینک پروفایل را وارد کنید."
                        else "ورود پروفایل در حال توسعه است؛ اطلاعات هنوز ذخیره نشده است."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("افزودن پروفایل") }
                Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("Matin VPN • نسخه 0.1.0", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
