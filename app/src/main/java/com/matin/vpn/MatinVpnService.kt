package com.matin.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import android.util.Log
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification as LibboxNotification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.RoutePrefix
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import java.net.InetAddress
import java.net.NetworkInterface as JavaNetworkInterface
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Android TUN adapter and sing-box runtime owner.
 * The app never reports a successful connection until libbox accepts the
 * configuration and starts its service.
 */
class MatinVpnService : VpnService(), PlatformInterface, CommandServerHandler {

    private var tunDescriptor: ParcelFileDescriptor? = null
    private var commandServer: CommandServer? = null
    @Volatile private var activeConfig: String? = null
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val networkCallbacks = ConcurrentHashMap<InterfaceUpdateListener, ConnectivityManager.NetworkCallback>()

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

        try {
            promoteToForeground("در حال آماده‌سازی اتصال")
        } catch (error: Exception) {
            Log.e(TAG, "Could not start VPN foreground service", error)
            publishStatus("خطا", "اندروید اجازه شروع سرویس VPN را نداد: ${error.message ?: error.javaClass.simpleName}")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        publishStatus("در حال اتصال", "در حال بررسی پروفایل و راه‌اندازی موتور VPN...")
        Thread({
            try {
                check(prepare(this) == null) { "مجوز VPN صادر نشده است." }
                val config = ProfileConfigBuilder.build(profile)
                startCore(config)
                activeConfig = config
                updateNotification("هسته VPN راه‌اندازی شد")
                publishStatus("هسته فعال", "موتور sing-box اجرا شد؛ دسترسی واقعی اینترنت هنوز باید با سرور معتبر بررسی شود.")
                Log.i(TAG, "sing-box service started")
            } catch (error: Exception) {
                Log.e(TAG, "VPN startup failed", error)
                publishStatus("خطا", error.message ?: "راه‌اندازی VPN ناموفق بود.")
                updateNotification("اتصال ناموفق: ${error.message ?: "خطای نامشخص"}")
                stopTunnel()
                stopSelf(startId)
            }
        }, "MatinVpnStart").start()
        return START_NOT_STICKY
    }

    private fun startCore(config: String) {
        commandServer?.let {
            it.startOrReloadService(config, OverrideOptions())
            return
        }

        val workingDir = getExternalFilesDir(null) ?: filesDir
        filesDir.mkdirs()
        cacheDir.mkdirs()
        workingDir.mkdirs()

        if (!setupCompleted) {
            val setupOptions = SetupOptions().apply {
                basePath = filesDir.absolutePath
                workingPath = workingDir.absolutePath
                tempPath = cacheDir.absolutePath
                commandServerListenPort = 0
                commandServerSecret = ""
                debug = false
                appVersion = "0.1.0"
                appMarketingVersion = "0.1.0"
                logMaxLines = 2000
            }
            Libbox.setup(setupOptions)
            setupCompleted = true
        }

        Libbox.checkConfig(config)
        val server = Libbox.newCommandServer(this, this)
        server.start()
        commandServer = server
        try {
            server.startOrReloadService(config, OverrideOptions())
        } catch (error: Exception) {
            runCatching { server.closeService() }
            runCatching { server.close() }
            commandServer = null
            throw error
        }
    }

    @Synchronized
    private fun stopTunnel() {
        val wasActive = activeConfig != null
        val server = commandServer
        commandServer = null
        if (server != null) {
            runCatching { server.closeService() }
                .onFailure { Log.w(TAG, "Core service close failed", it) }
            runCatching { server.close() }
                .onFailure { Log.w(TAG, "Command server close failed", it) }
        }
        networkCallbacks.keys.toList().forEach { listener -> closeDefaultInterfaceMonitor(listener) }
        runCatching { setUnderlyingNetworks(null) }
        closeTun()
        activeConfig = null
        if (wasActive) publishStatus("قطع", "اتصال VPN متوقف شد.")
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        setUnderlyingNetworks(underlyingNetwork()?.let { arrayOf(it) })

        val inet4Addresses = options.inet4Address.toList()
        val inet6Addresses = options.inet6Address.toList()
        inet4Addresses.forEach { builder.addAddress(it.address(), it.prefix()) }
        inet6Addresses.forEach { builder.addAddress(it.address(), it.prefix()) }

        if (options.autoRoute) {
            if (options.dnsMode.value != Libbox.DNSModeDisabled) {
                options.dnsServerAddress.toList().forEach { builder.addDnsServer(it) }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val v4Routes = options.inet4RouteAddress.toList()
                if (v4Routes.isNotEmpty()) {
                    v4Routes.forEach { builder.addRoute(it.toIpPrefix()) }
                } else if (inet4Addresses.isNotEmpty()) {
                    builder.addRoute("0.0.0.0", 0)
                }

                val v6Routes = options.inet6RouteAddress.toList()
                if (v6Routes.isNotEmpty()) {
                    v6Routes.forEach { builder.addRoute(it.toIpPrefix()) }
                } else if (inet6Addresses.isNotEmpty()) {
                    builder.addRoute("::", 0)
                }

                options.inet4RouteExcludeAddress.toList().forEach { builder.excludeRoute(it.toIpPrefix()) }
                options.inet6RouteExcludeAddress.toList().forEach { builder.excludeRoute(it.toIpPrefix()) }
            } else {
                options.inet4RouteRange.toList().forEach { builder.addRoute(it.address(), it.prefix()) }
                options.inet6RouteRange.toList().forEach { builder.addRoute(it.address(), it.prefix()) }
            }

            options.includePackage.toList().forEach { packageName ->
                try {
                    builder.addAllowedApplication(packageName)
                } catch (error: PackageManager.NameNotFoundException) {
                    Log.w(TAG, "Allowed package not found: $packageName", error)
                }
            }
            options.excludePackage.toList().forEach { packageName ->
                try {
                    builder.addDisallowedApplication(packageName)
                } catch (error: PackageManager.NameNotFoundException) {
                    Log.w(TAG, "Excluded package not found: $packageName", error)
                }
            }
        }

        if (options.isHTTPProxyEnabled() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setHttpProxy(
                ProxyInfo.buildDirectProxy(
                    options.httpProxyServer,
                    options.httpProxyServerPort,
                    options.httpProxyBypassDomain.toList()
                )
            )
        }

        val descriptor = builder.establish()
            ?: error("ساخت رابط TUN ناموفق بود؛ مجوز VPN یا وضعیت سیستم را بررسی کنید.")
        tunDescriptor = descriptor
        return descriptor.fd
    }

    private fun RoutePrefix.toIpPrefix(): IpPrefix =
        IpPrefix(InetAddress.getByName(address()), prefix())

    private fun RoutePrefixIterator.toList(): List<RoutePrefix> {
        val values = mutableListOf<RoutePrefix>()
        while (hasNext()) values += next()
        return values
    }

    private fun StringIterator.toList(): List<String> {
        val values = mutableListOf<String>()
        while (hasNext()) values += next()
        return values
    }

    private fun strings(values: List<String>): StringIterator {
        val iterator = values.iterator()
        return object : StringIterator {
            override fun hasNext(): Boolean = iterator.hasNext()
            override fun len(): Int = values.size
            override fun next(): String = iterator.next()
        }
    }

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
    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        closeDefaultInterfaceMonitor(listener)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshDefaultInterface(listener)
            override fun onLost(network: Network) = refreshDefaultInterface(listener)
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                refreshDefaultInterface(listener)
            override fun onLinkPropertiesChanged(network: Network, properties: android.net.LinkProperties) =
                refreshDefaultInterface(listener)
        }
        try {
            networkCallbacks[listener] = callback
            connectivity.registerDefaultNetworkCallback(callback)
            refreshDefaultInterface(listener)
        } catch (error: Exception) {
            networkCallbacks.remove(listener)
            Log.e(TAG, "Could not register default network monitor", error)
            throw error
        }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        networkCallbacks.remove(listener)?.let { callback ->
            runCatching { connectivity.unregisterNetworkCallback(callback) }
                .onFailure { Log.w(TAG, "Could not unregister default network monitor", it) }
        }
    }

    private fun refreshDefaultInterface(listener: InterfaceUpdateListener) {
        val network = underlyingNetwork()
        if (network == null) {
            runCatching { setUnderlyingNetworks(null) }
            listener.updateDefaultInterface("", 0, false, false)
            return
        }
        val properties = connectivity.getLinkProperties(network) ?: return
        val name = properties.interfaceName ?: return
        val index = runCatching { JavaNetworkInterface.getByName(name)?.index ?: 0 }.getOrDefault(0)
        val capabilities = connectivity.getNetworkCapabilities(network)
        val expensive = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
        runCatching { setUnderlyingNetworks(arrayOf(network)) }
            .onFailure { Log.w(TAG, "Could not update VPN underlying network", it) }
        runCatching { listener.updateDefaultInterface(name, index, expensive, false) }
            .onFailure { Log.w(TAG, "Could not notify libbox about default network", it) }
    }

    private fun underlyingNetwork(): Network? {
        val candidates = runCatching { connectivity.allNetworks.toList() }.getOrDefault(emptyList())
        return candidates.firstOrNull { network ->
            val capabilities = connectivity.getNetworkCapabilities(network)
            capabilities != null &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
    override fun startNeighborMonitor(listener: NeighborUpdateListener) = Unit
    override fun closeNeighborMonitor(listener: NeighborUpdateListener) = Unit
    override fun sendNotification(notification: LibboxNotification) = Unit
    override fun cancelNotification(identifier: String, typeID: Int) = Unit
    override fun readWIFIState(): WIFIState = WIFIState("", "")
    override fun localDNSTransport(): LocalDNSTransport? = null

    override fun getInterfaces(): NetworkInterfaceIterator {
        val javaInterfaces = runCatching {
            Collections.list(JavaNetworkInterface.getNetworkInterfaces())
        }.getOrDefault(emptyList())
        val interfaces = runCatching { connectivity.allNetworks.toList() }
            .getOrDefault(emptyList())
            .mapNotNull { network ->
                val capabilities = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
                val properties = connectivity.getLinkProperties(network) ?: return@mapNotNull null
                val name = properties.interfaceName ?: return@mapNotNull null
                val javaInterface = javaInterfaces.firstOrNull { it.name == name } ?: return@mapNotNull null
                LibboxNetworkInterface().apply {
                    setIndex(javaInterface.index)
                    setMTU(runCatching { javaInterface.mtu }.getOrDefault(1500))
                    setName(name)
                    setAddresses(strings(properties.linkAddresses.map {
                        "\${it.address.hostAddress}/\${it.prefixLength}"
                    }))
                    setFlags(if (runCatching { javaInterface.isUp }.getOrDefault(false)) {
                        OsConstants.IFF_UP or OsConstants.IFF_RUNNING
                    } else 0)
                    setType(when {
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                        else -> Libbox.InterfaceTypeOther
                    })
                    setDNSServer(strings(properties.dnsServers.mapNotNull { it.hostAddress }))
                    setGateway(strings(properties.routes.filter { it.destination.prefixLength == 0 }
                        .mapNotNull { it.gateway?.hostAddress }))
                    setMetered(!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
                }
            }
        val iterator = interfaces.iterator()
        return object : NetworkInterfaceIterator {
            override fun hasNext(): Boolean = iterator.hasNext()
            override fun next(): LibboxNetworkInterface = iterator.next()
        }
    }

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
        environ: StringIterator,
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
    override fun getSystemProxyStatus(): SystemProxyStatus =
        SystemProxyStatus().apply { available = false; enabled = false }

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

    private fun publishStatus(status: String, message: String) {
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).apply {
            putExtra(EXTRA_STATUS, status)
            putExtra(EXTRA_MESSAGE, message)
        })
    }

    private fun promoteToForeground(message: String) {
        val notification = buildNotification(message)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(message: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "وضعیت Matin VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder.setContentTitle("فیلترشکن متین")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(message))
    }

    companion object {
        const val EXTRA_PROFILE = "com.matin.vpn.PROFILE"
        const val ACTION_STOP = "com.matin.vpn.STOP"
        const val ACTION_STATUS = "com.matin.vpn.STATUS"
        const val EXTRA_STATUS = "com.matin.vpn.STATUS_VALUE"
        const val EXTRA_MESSAGE = "com.matin.vpn.STATUS_MESSAGE"
        private const val TAG = "MatinVpnService"
        private const val CHANNEL_ID = "matin_vpn_status"
        private const val NOTIFICATION_ID = 4107
        @Volatile private var setupCompleted = false
    }
}
