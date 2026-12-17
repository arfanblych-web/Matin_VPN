# طرح پیاده‌سازی Platform Adapter برای Matin VPN

این سند بر پایهٔ API استخراج‌شده از AAR واقعی libbox 1.14.9 و نمونهٔ رسمی Android نوشته شده است. هدف نسخهٔ اول، VPN عادی بدون Root، Shizuku، Bridge، Shell و Auto-redirect است.

## 1. قرارداد ساخت CommandServer

API باینری تأییدشده:
- `Libbox.setup(SetupOptions)`
- `Libbox.newCommandServer(CommandServerHandler, PlatformInterface)`
- `CommandServer.start()`
- `CommandServer.startOrReloadService(String, OverrideOptions)`
- `CommandServer.closeService()`
- `CommandServer.close()`

ترتیب راه‌اندازی:
1. ساخت مسیرهای اختصاصی داخل `filesDir`، `cacheDir` و `getExternalFilesDir(null)`.
2. مقداردهی `SetupOptions` و فراخوانی `Libbox.setup` فقط یک‌بار در هر process.
3. ساخت CommandServer با handler و platform adapter.
4. شروع CommandServer.
5. تبدیل پروفایل معتبر به JSON sing-box و اجرای `startOrReloadService`.
6. نمایش Connected فقط پس از برگشت موفق هسته و برقرار بودن TUN.

## 2. قرارداد PlatformInterface نسخهٔ 1.14.9

امضاهای abstract استخراج‌شده از AAR:

| متد | سیاست نسخهٔ اول |
|---|---|
| `autoDetectInterfaceControl(fd)` | فراخوانی `VpnService.protect(fd)`؛ شکست باید به هسته گزارش شود |
| `cancelNotification(id, type)` | لغو notification مربوط |
| `checkPlatformShell()` | قابلیت shell غیرفعال؛ خطای صریح در صورت فراخوانی |
| `clearDNSCache()` | در نسخهٔ اول no-op مستند، تا وقتی API پاک‌سازی DNS سیستم مشخص نیست |
| `closeDefaultInterfaceMonitor(listener)` | آزادسازی listener و unregister کردن callback |
| `closeNeighborMonitor(listener)` | آزادسازی listener؛ monitor همسایه در v1 غیرفعال |
| `createBridge(options)` | پشتیبانی‌نشده؛ هرگز Root/Bridge را فعال نکن |
| `findConnectionOwner(...)` | فقط با API رسمی Android و مجوز لازم؛ در غیر این صورت خطای قابل‌فهم، نه UID ساختگی |
| `getInterfaces()` | فهرست interfaceهای فعال از Android NetworkInterface/ConnectivityManager |
| `includeAllNetworks()` | false |
| `localDNSTransport()` | null تا زمان پیاده‌سازی و آزمون resolver محلی |
| `lookupSFTPServer()` | پشتیبانی‌نشده |
| `lookupUser(username)` | پشتیبانی‌نشده برای حالت بدون Root |
| `openShellSession(...)` | پشتیبانی‌نشده |
| `openTun(options)` | ساخت TUN از روی TunOptions واقعی هسته |
| `readSystemSSHHostKey()` | پشتیبانی‌نشده |
| `readWIFIState()` | مقدار خالی/نامشخص در صورت نبود مجوز؛ هیچ دادهٔ ساختگی تولید نشود |
| `registerMyInterface(name)` | ثبت فقط در صورت نیاز هسته؛ پیش‌فرض no-op |
| `sendNotification(notification)` | ساخت notification با channel مناسب |
| `startDefaultInterfaceMonitor(listener)` | ثبت ConnectivityManager.NetworkCallback و ارسال تغییرات |
| `startNeighborMonitor(listener)` | در v1 غیرفعال؛ listener نباید leak شود |
| `tailscaleHostname()` | نام دستگاه Android، بدون ادعای hostname شبکه |
| `underAppStore()` | false |
| `underNetworkExtension()` | false |
| `usePlatformAutoDetectInterfaceControl()` | true؛ چون protect(fd) در دسترس است |
| `usePlatformBridge()` | false |
| `usePlatformShell()` | false |

**مهم:** متدهای غیرقابل‌پشتیبانی فقط زمانی مجاز به خطای صریح هستند که قابلیت مربوطه در config فعال نشده باشد. نباید به‌جای اطلاعات شبکه، DNS، UID یا route جعلی برگردانده شود.

## 3. ساخت TUN

پیاده‌سازی `openTun(options)` باید:
- `VpnService.prepare(this)` را دوباره بررسی کند.
- MTU و تمام IPv4/IPv6 addressهای اعلام‌شده توسط هسته را اعمال کند.
- فقط در صورت `autoRoute`، DNS و routeها را طبق `TunOptions` اضافه کند.
- route exclude را در APIهای پشتیبانی‌کننده اعمال کند؛ در نسخه‌های قدیمی Android از route range استفاده کند.
- include/exclude package را فقط با package name معتبر اعمال کند.
- `Builder.establish()` را null-check کند.
- `ParcelFileDescriptor` را تا پایان عمر سرویس نگه دارد و fd را به libbox برگرداند.
- هنگام توقف، revoke یا خطا descriptor را دقیقاً یک‌بار ببندد.
- سوکت‌های خروجی هسته را با `protect(fd)` از loop شدن داخل VPN خارج کند.

## 4. CommandServerHandler

امضاهای abstract:
- `connectSSHAgent()`: مقدار -1 فقط برای اعلام نبود SSH agent، مطابق قرارداد نمونهٔ رسمی.
- `getSystemProxyStatus()`: وضعیت واقعی سیستم؛ در نسخهٔ اول اگر proxy مدیریت نمی‌شود، available=false و enabled=false.
- `serviceReload()`: reload باید از مسیر کنترل‌شدهٔ سرویس اجرا شود.
- `serviceStop()`: توقف idempotent و cleanup کامل.
- `setSystemProxyEnabled(enabled)`: فقط اگر قابلیت proxy سیستم پیاده و آزموده شده باشد؛ در غیر این صورت disabled باقی بماند.
- `triggerNativeCrash()`: نباید در build عادی برای کاربر در دسترس باشد.
- `writeDebugMessage(message)`: ثبت با tag مشخص؛ از ثبت secret و محتوای کامل پروفایل خودداری شود.

## 5. مواردی که پیش از فعال‌سازی اتصال باید تکمیل شوند

- [ ] افزودن AAR محلی یا dependency بازتولیدپذیر با checksum ثابت.
- [ ] ثبت نسخه و ABIها در build و بررسی اندازهٔ APK.
- [ ] پیاده‌سازی Application و setup یک‌باره.
- [ ] پیاده‌سازی CommandServerHandler.
- [ ] پیاده‌سازی تمام متدهای PlatformInterface با قرارداد بالا.
- [ ] تبدیل لینک VLESS/VMess/Shadowsocks به JSON معتبر sing-box و اعتبارسنجی با `Libbox.checkConfig`.
- [ ] foreground service و notification کانال‌دار.
- [ ] مدیریت lifecycle، revoke، crash و پاک‌سازی descriptor.
- [ ] build موفق debug APK.
- [ ] تست روی دستگاه Android واقعی با یک پروفایل/سرور معتبر.
- [ ] بررسی GPL-3.0 و تعهدات توزیع سورس پیش از انتشار.

این سند به معنی پیاده‌سازی موارد بالا نیست؛ وضعیت واقعی هر مورد باید پس از commit کد و build یا تست مربوطه تغییر کند.
