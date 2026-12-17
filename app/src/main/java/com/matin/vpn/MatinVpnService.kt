package com.matin.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.IpPrefix
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListenerRef
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListenerRef
import io.nekohasekai.libbox.NetworkInterface
import io.nekohasekai.libbox.Notification as LibboxNotification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import java.net.InetAddress

/**
 * sing-box backed Android VPN service.
 *
 * The native core is only reported as started after config validation,
 * CommandServer startup, and startOrReloadService all return successfully.
 */
class MatinVpnService : VpnService(), PlatformInterface, CommandServerHandler {

    private var tunDescriptor: ParcelFileDescriptor? = null
    private var commandServer: CommandServer? = null
    @Volatile private var activeConfig: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val profile = intent?.getStringExtra(EXTRA_PROFILE)
        if (profile.isNullOrBlank()) {
            Log.e(TAG, "No profile was supplied.")
            stopSelf(startId)
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification("در حال آماده‌سازی اتصال"))
        Thread({
            try {
                check(prepare(this) == null) { "مجوز VPN صادر نشده است." }
                val config = ProfileConfigBuilder.build(profile)
                startCore(config)
                activeConfig = config
                updateNotification("هسته VPN راه‌اندازی شد")
                Log.i(TAG, "sing-box service started")
            } catch (error: Exception) {
                Log.e(TAG, "VPN startup failed", error)
                updateNotification("اتصال ناموفق: ${error.message ?: "خطای نامشخص"}")
                stopTunnel()
                stopSelf(startId)
            }
        }, "MatinVpnStart").start()
        return START_NOT_STICKY
    }

    private fun startCore(config: String) {
        if (commandServer != null) {
            commandServer?.startOrReloadService(config, OverrideOptions())
            return
        }

        val workingDir = getExternalFilesDir(null) ?: filesDir
        filesDir.mkdirs()
        cacheDir.mkdirs()
        workingDir.mkdirs()

        val setupOptions = SetupOptions().apply {
            basePath = filesDir.absolutePath
            workingPath = workingDir.absolutePath
            tempPath = cacheDir.absolutePath
            commandServerListenPort = 0
            commandServerSecret = ""
            debug = BuildConfig.DEBUG
            appVersion = BuildConfig.VERSION_NAME
            appMarketingVersion = BuildConfig.VERSION_NAME
            logMaxLines = 2000
        }
        Libbox.setup(setupOptions)

        val server = Libbox.newCommandServer(this, this)
        server.start()
        commandServer = server
        try {
            Libbox.checkConfig(config)
            server.startOrReloadService(config, OverrideOptions())
        } catch (error: Exception) {
            runCatching { server.closeService() }
            runCatching { server.close() }
            commandServer = null
            throw error
        }
    }

    private fun stopTunnel() {
        val server = commandServer
        commandServer = null
        if (server != null) {
            runCatching { server.closeService() }
                .onFailure { Log.w(TAG, "Core service close failed", it) }
            runCatching { server.close() }
                .onFailure { Log.w(TAG, "Command server close failed", it) }
        }
        closeTun()
        activeConfig = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun closeTun() {
        val descriptor = tunDescriptor
        tunDescriptor = null
        runCatching { descriptor?.close() }
            .onFailure { Log.w(TAG, "TUN descriptor close failed", it) }
    }

    override fun onRevoke() {
        stopTunnel()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }

    override fun openTun(options: TunOptions): Int {
        check(prepare(this) == null) { "مجوز VPN در دسترس نیست." }
        closeTun()

        val builder = Builder()
            .setSession("Matin VPN")
            .setMtu(options.mtu)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        for (address in options.inet4Address) {
            builder.addAddress(address.address, address.prefix)
        }
        for (address in options.inet6Address) {
            builder.addAddress(address.address, address.prefix)
        }

        if (options.autoRoute) {
            if (options.dnsMode != Libbox.DNSModeDisabled) {
                for (dnsServer in options.dnsServerAddress) {
                    builder.addDnsServer(dnsServer)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val v4Routes = options.inet4RouteAddress
                if (v4Routes.isNotEmpty()) {
                    for (route in v4Routes) builder.addRoute(route.toIpPrefix())
                } else if (options.inet4Address.isNotEmpty()) {
                    builder.addRoute("0.0.0.0", 0)
                }

                val v6Routes = options.inet6RouteAddress
                if (v6Routes.isNotEmpty()) {
                    for (route in v6Routes) builder.addRoute(route.toIpPrefix())
                } else if (options.inet6Address.isNotEmpty()) {
                    builder.addRoute("::", 0)
                }

                for (route in options.inet4RouteExcludeAddress) builder.excludeRoute(route.toIpPrefix())
                for (route in options.inet6RouteExcludeAddress) builder.excludeRoute(route.toIpPrefix())
            } else {
                for (route in options.inet4RouteRange) builder.addRoute(route.address, route.prefix)
                for (route in options.inet6RouteRange) builder.addRoute(route.address, route.prefix)
            }

            for (packageName in options.includePackage) {
                try {
                    builder.addAllowedApplication(packageName)
                } catch (error: PackageManager.NameNotFoundException) {
                    Log.w(TAG, "Allowed package not found: $packageName", error)
                }
            }
            for (packageName in options.excludePackage) {
                try {
                    builder.addDisallowedApplication(packageName)
                } catch (error: PackageManager.NameNotFoundException) {
                    Log.w(TAG, "Excluded package not found: $packageName", error)
                }
            }
        }

        if (options.httpProxyEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setHttpProxy(
                ProxyInfo.buildDirectProxy(
                    options.httpProxyServer,
                    options.httpProxyServerPort,
                    options.httpProxyBypassDomain
                )
            )
        }

        val descriptor = builder.establish()
            ?: error("ساخت رابط TUN ناموفق بود؛ مجوز VPN یا وضعیت سیستم را بررسی کنید.")
        tunDescriptor = descriptor
        return descriptor.fd
    }

    private fun io.nekohasekai.libbox.RoutePrefix.toIpPrefix(): IpPrefix =
        IpPrefix(InetAddress.getByName(address), prefix)

    override fun autoDetectInterfaceControl(fd: Int) {
        check(protect(fd)) { "محافظت از سوکت VPN برای جلوگیری از حلقهٔ تونل ناموفق بود." }
    }

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true
    override fun includeAllNetworks(): Boolean = false
    override fun underAppStore(): Boolean = false
    override fun underNetworkExtension(): Boolean = false
    override fun usePlatformBridge(): Boolean = false
    override fun usePlatformShell(): Boolean = false
    override fun tailscaleHostname(): String = Build.MODEL ?: "Android"
    override fun registerMyInterface(name: String) = Unit
    override fun clearDNSCache() = Unit
    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListenerRef?) = Unit
    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) = Unit
    override fun startNeighborMonitor(listener: NeighborUpdateListenerRef?) = Unit
    override fun closeNeighborMonitor(listener: NeighborUpdateListener) = Unit
    override fun sendNotification(notification: LibboxNotification) = Unit
    override fun cancelNotification(identifier: String, typeID: Int) = Unit
    override fun readWIFIState(): WIFIState = Libbox.newWIFIState("", "")
    override fun localDNSTransport(): LocalDNSTransport? = null
    override fun getInterfaces(): List<NetworkInterface> = emptyList()

    override fun checkPlatformShell() {
        throw UnsupportedOperationException("قابلیت shell در Matin VPN غیرفعال است.")
    }

    override fun createBridge(options: BridgeOptions): BridgeSession {
        throw UnsupportedOperationException("قابلیت bridge در Matin VPN غیرفعال است.")
    }

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int
    ): ConnectionOwner {
        throw UnsupportedOperationException("جست‌وجوی مالک اتصال در این نسخه فعال نیست.")
    }

    override fun lookupSFTPServer(): String {
        throw UnsupportedOperationException("SFTP در این نسخه پشتیبانی نمی‌شود.")
    }

    override fun lookupUser(username: String): PlatformUser {
        throw UnsupportedOperationException("مدیریت کاربران سیستم در این نسخه پشتیبانی نمی‌شود.")
    }

    override fun openShellSession(
        user: PlatformUser,
        command: String,
        environ: List<String>,
        term: String,
        rows: Int,
        cols: Int
    ): ShellSession {
        throw UnsupportedOperationException("Shell در این نسخه پشتیبانی نمی‌شود.")
    }

    override fun readSystemSSHHostKey(): String {
        throw UnsupportedOperationException("SSH host key در این نسخه پشتیبانی نمی‌شود.")
    }

    override fun connectSSHAgent(): Int = -1
    override fun getSystemProxyStatus(): SystemProxyStatus = SystemProxyStatus(false, false)
    override fun serviceReload() {
        activeConfig?.let { commandServer?.startOrReloadService(it, OverrideOptions()) }
    }
    override fun serviceStop() = stopTunnel()
    override fun setSystemProxyEnabled(enabled: Boolean) {
        if (enabled) throw UnsupportedOperationException("System proxy در این نسخه پشتیبانی نمی‌شود.")
    }
    override fun triggerNativeCrash() {
        throw UnsupportedOperationException("Crash trigger غیرفعال است.")
    }
    override fun writeDebugMessage(message: String) {
        Log.d(TAG, message.take(1000))
    }

    private fun buildNotification(message: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "وضعیت Matin VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setContentTitle("فیلترشکن متین")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    companion object {
        const val EXTRA_PROFILE = "com.matin.vpn.PROFILE"
        const val ACTION_STOP = "com.matin.vpn.STOP"
        private const val TAG = "MatinVpnService"
        private const val CHANNEL_ID = "matin_vpn_status"
        private const val NOTIFICATION_ID = 4107
    }
}
