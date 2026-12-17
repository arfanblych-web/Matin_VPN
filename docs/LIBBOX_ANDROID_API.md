# قرارداد API اندروید برای اتصال libbox

این سند بر پایهٔ کد قابل مشاهدهٔ کلاینت رسمی SagerNet نوشته شده است. هدف، ثبت نقاط اتصال واقعی API است؛ نه کپی‌کردن کلاینت کامل یا فرض‌کردن اینکه کد فعلی Matin VPN آمادهٔ تونل است.

## منابع مرجع

- انتشار libbox: https://github.com/singbox-android/libbox/releases/tag/1.14.9
- مخزن libbox و توضیح توزیع AAR: https://github.com/singbox-android/libbox
- پیاده‌سازی سرویس هسته در کلاینت رسمی: https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/BoxService.kt
- پیاده‌سازی VPN اندروید و openTun: https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/VPNService.kt
- پیاده‌سازی PlatformInterface: https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/PlatformInterfaceWrapper.kt
- مقداردهی اولیهٔ libbox: https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/Application.kt

## اطلاعات artifact نسخهٔ 1.14.9

اطلاعات Release API در زمان بررسی:
- نام فایل: `libbox.aar`
- حجم: `119,869,771` بایت
- SHA-256 اعلام‌شده توسط GitHub: `762fc56f5be9664cdd7783ce9296d2452c74d4cb3619f93abf3801f4b091dbac`
- نشانی دریافت: https://github.com/singbox-android/libbox/releases/download/1.14.9/libbox.aar

این checksum از metadata انتشار خوانده شده است؛ هنوز فایل باینری در محیط پروژه دریافت و به‌صورت محلی hash نشده است. فایل ۱۲۰ مگابایتی را از طریق GitHub Contents API به‌عنوان فایل متنی commit نکنید.

## APIهای تأییدشده در نمونهٔ رسمی

کد رسمی فعلی این نمادها را از بستهٔ `io.nekohasekai.libbox` استفاده می‌کند:

- `SetupOptions` و `setup(...)` برای مقداردهی اولیهٔ مسیرهای base، working و temp و تنظیمات runtime.
- `newCommandServer(handler, platformInterface)` برای ساخت CommandServer.
- `CommandServer.start()` برای راه‌اندازی سرور فرمان.
- `CommandServer.startOrReloadService(configContent, overrideOptions)` برای بارگذاری یا راه‌اندازی پیکربندی.
- `CommandServer.closeService()` و `goClose()` برای توقف و آزادسازی.
- `PlatformInterface` و `TunOptions` برای پل ارتباطی هسته با سیستم‌عامل.
- callback مربوط به `PlatformInterface.openTun(options)` باید descriptor رابط TUN را برگرداند.
- در Android، `VpnService.Builder.establish()` یک `ParcelFileDescriptor` می‌سازد؛ نمونهٔ رسمی descriptor را نگه می‌دارد و مقدار `fd` را به libbox برمی‌گرداند.

نام‌ها و الگوی بالا از سورس رسمی خوانده شده‌اند؛ قبل از نوشتن کد پروژه باید امضای دقیق کلاس‌ها و وابستگی‌های نسخهٔ AAR انتخاب‌شده با همان نسخه تطبیق داده شود.



## جزئیات تأییدشدهٔ TUN و سرویس

در پیاده‌سازی رسمی `VPNService.openTun(TunOptions)`:
- مجوز با `VpnService.prepare(this)` در لحظهٔ ساخت TUN دوباره کنترل می‌شود.
- نشست با `Builder.setSession(...)` و MTU با `setMtu(options.mtu)` تنظیم می‌شود.
- آدرس‌های IPv4 و IPv6 از `inet4Address` و `inet6Address` به Builder افزوده می‌شوند.
- در صورت `autoRoute`، DNSهای تعریف‌شده (مگر DNS غیرفعال باشد) افزوده می‌شوند.
- مسیرهای IPv4/IPv6، مسیرهای exclude، و بسته‌های مجاز/ممنوع بر اساس `TunOptions` اعمال می‌شوند.
- در Android 10 به بعد، در صورت پشتیبانی تنظیمات proxy سیستم هم قابل اعمال است.
- نتیجهٔ `Builder.establish()` باید null-check شود؛ سپس `ParcelFileDescriptor` تا پایان عمر سرویس نگه داشته شود و `fd` آن به libbox برگردد.
- callback `autoDetectInterfaceControl(fd)` در سرویس VPN رسمی، `VpnService.protect(fd)` را صدا می‌زند تا سوکت خروجی هسته داخل تونل خودش دوباره route نشود.

در `BoxService` رسمی:
- سرویس با `startForegroundService` شروع می‌شود و notification وضعیت شروع/فعال را نمایش می‌دهد.
- `setupLibbox()` قبل از `newCommandServer(...)` اجرا می‌شود.
- بعد از `CommandServer.start()`، متن پیکربندی با `startOrReloadService(content, overrideOptions)` به هسته داده می‌شود.
- در توقف، ابتدا descriptor بسته می‌شود، سپس `closeService()` و `goClose()` اجرا می‌شوند؛ monitor شبکه و notification نیز جمع می‌شوند.
- وضعیت Started فقط پس از برگشت موفق راه‌اندازی هسته اعلام می‌شود.

این رفتارها مرجع طراحی هستند، نه پیاده‌سازی منتقل‌شده به Matin VPN. به‌ویژه `TunOptions` باید از config معتبر هسته به‌دست بیاید؛ نباید آدرس، DNS یا routeهای دلخواه و ثابت را به‌جای آن وارد کرد.


## دامنهٔ PlatformInterface

نمونهٔ رسمی نشان می‌دهد `PlatformInterface` فقط `openTun` نیست. adapter رسمی همچنین callbackهایی برای کنترل interface، یافتن مالک اتصال، مانیتور شبکه، فهرست interfaceها، وضعیت Wi‑Fi، DNS محلی و قابلیت‌های پیشرفته‌تر مانند neighbor monitor، shell، bridge و auto-redirect دارد.

برای نسخهٔ اول Matin VPN:
- قابلیت‌های root، Shizuku، shell، bridge و auto-redirect را وارد دامنهٔ اولیه نکن.
- callbackهای اجباری را از سورس/امضای دقیق AAR همان نسخه استخراج کن؛ متدهای غیرضروری فقط وقتی می‌توانند no-op یا مقدار پیش‌فرض داشته باشند که قرارداد API صریحاً اجازه دهد.
- `findConnectionOwner` و `getInterfaces` را بدون نیاز واقعی و بررسی مجوزها از نمونهٔ رسمی کپی نکن.
- ابتدا یک adapter محدود برای حالت VPN عادی بساز و سپس با آزمون DNS، IPv4/IPv6 و تغییر شبکه آن را گسترش بده.


## چرخهٔ عمر موردنیاز

1. پس از شروع foreground service، مجوز VPN را با `VpnService.prepare()` دوباره بررسی کن؛ داشتن مجوز در Activity به‌تنهایی تضمین دائمی نیست.
2. libbox را یک‌بار با مسیرهای خصوصی برنامه برای base/temp و مسیر کاری پایدار مقداردهی کن.
3. یک پیاده‌سازی `PlatformInterface` بساز. حداقل مسیر حیاتی برای حالت VPN، `openTun` و محافظت از سوکت‌های خروجی با `VpnService.protect(fd)` است؛ سایر callbackهای الزامی باید مطابق API همان نسخه پیاده شوند.
4. `CommandServer` را بساز و start کن؛ سپس محتوای پیکربندی sing-box معتبر را به `startOrReloadService` بده.
5. فقط بعد از موفقیت واقعی هسته، وضعیت UI را Connected اعلام کن.
6. هنگام توقف، revoke یا خطا: ابتدا سرویس هسته را ببند، descriptor را آزاد کن، مانیتورهای شبکه و notification را جمع کن و سپس سرویس Android را متوقف کن.

## مواردی که هنوز پیاده‌سازی نشده‌اند

- AAR هنوز در پروژه Matin VPN دریافت یا به Gradle متصل نشده است.
- امضای کامل تمام callbackهای `PlatformInterface` هنوز برای نسخهٔ 1.14.9 استخراج و تطبیق داده نشده است.
- تبدیل لینک‌های VLESS/VMess/Shadowsocks به JSON معتبر sing-box انجام نشده است.
- foreground notification، مدیریت شبکه، DNS، IPv6 و پاک‌سازی خطا هنوز پیاده نشده‌اند.
- هیچ اتصال واقعی یا تست دستگاهی انجام نشده است.

## گام بعدی

دریافت AAR با تأیید SHA-256 و بررسی کلاس‌ها/ABIهای داخل آن؛ سپس پیاده‌سازی حداقلی adapter و تست build قبل از فعال‌کردن دکمهٔ اتصال.

## مجوز

مخزن libbox مجوز GPL-3.0 را اعلام می‌کند. پیش از توزیع APK باید الزامات GPL و انتشار سورس متناظر، اعلان‌ها و متن مجوز بررسی و رعایت شوند.


## کنترل خودکار artifact

فایل `.github/workflows/verify-libbox.yml` یک گردش‌کار GitHub Actions اضافه می‌کند که با اجرای دستی یا تغییر این سند:
1. AAR نسخهٔ ثابت 1.14.9 را از Release رسمی می‌گیرد.
2. SHA-256 مورد انتظار را با `sha256sum --check` کنترل می‌کند.
3. سلامت ZIP/AAR و فهرست فایل‌ها را بررسی می‌کند.
4. ABIهای native و وجود فایل‌های JAR را گزارش می‌کند.

این workflow هنوز اجرا نشده است؛ بنابراین checksum و محتوای AAR در CI هنوز تأیید عملی نشده‌اند. اجرای موفق آن شرط لازم پیش از افزودن dependency است، اما به‌تنهایی به معنی سازگاری کامل API یا build موفق اپ نیست.


پس از موفقیت اجرای اول CI در 2026-12-18:
- دانلود AAR نسخهٔ 1.14.9 موفق بود.
- SHA-256 فایل با مقدار pin شده مطابقت داشت.
- آرشیو AAR بدون خطای ZIP بازبینی شد.
- کتابخانه‌های native برای `arm64-v8a`، `armeabi-v7a`، `x86` و `x86_64` در فایل وجود دارند.

گردش‌کار سپس گسترش یافت تا امضاهای API عمومی را مستقیماً از `classes.jar` با `javap` استخراج کند. اجرای دوم برای این مرحله هنوز در انتظار است؛ بنابراین تا دریافت خروجی آن، امضای دقیق API را مبنای کدنویسی قرار نمی‌دهیم.


## نتیجهٔ استخراج امضای API از AAR واقعی 1.14.9

در اجرای موفق GitHub Actions، فایل `classes.jar` از همان AAR دانلودشده استخراج شد و با `javap -public` بررسی شد. بنابراین موارد زیر از باینری واقعی تأیید شده‌اند، نه صرفاً از نمونهٔ upstream:

- `CommandServer(CommandServerHandler, PlatformInterface)`
- `CommandServer.start()`
- `CommandServer.startOrReloadService(String, OverrideOptions)`
- `CommandServer.closeService()`
- `CommandServer.close()`
- `PlatformInterface.openTun(TunOptions): int`
- `SetupOptions` دارای سازندهٔ بدون آرگومان و setterهای مسیرهای base/working/temp، پورت/secret سرور فرمان، debug و app version است.
- `TunOptions` یک interface با getterهای MTU، آدرس‌ها، routeها، DNS، autoRoute، strictRoute و تنظیمات HTTP proxy است.

### هشدار مهم دربارهٔ adapter

این نسخهٔ `PlatformInterface` تعداد زیادی متد abstract اجباری دارد؛ از جمله کنترل interface، notification، monitor شبکه، خواندن Wi‑Fi، DNS محلی، owner lookup، bridge و shell. بنابراین یک کلاس Kotlin کوچک که فقط `openTun` را پیاده کند compile نمی‌شود.

برای نسخهٔ پایه باید تمام امضاهای abstract را پیاده‌سازی کنیم؛ قابلیت‌هایی که واقعاً استفاده نمی‌شوند فقط با رفتار امن و سازگار با قرارداد نسخهٔ 1.14.9 پاسخ داده شوند. متدهای مرتبط با Root، shell، bridge و auto-redirect نباید به‌طور تصادفی فعال شوند.

### نتیجهٔ آزمون CI

اجرای workflow:
https://github.com/arfanblych-web/Matin_VPN/actions/runs/50171913833

- دانلود artifact: موفق
- تطبیق SHA-256: موفق
- سلامت آرشیو AAR: موفق
- ABIهای موجود: `arm64-v8a`، `armeabi-v7a`، `x86`، `x86_64`
- استخراج امضاهای public API: موفق

این CI فقط artifact و API باینری را بررسی می‌کند؛ هنوز Gradle dependency اضافه نشده و build اپ یا اتصال واقعی آزمایش نشده است.


## اصلاح وضعیت پس از CI و استخراج API

بخش‌های قدیمی‌تر این سند که می‌گویند AAR هنوز دریافت نشده یا امضاهای API استخراج نشده‌اند، با نتایج CI مورخ 2026-12-18 superseded شده‌اند:
- AAR 1.14.9 در GitHub Actions دانلود شده و checksum آن تأیید شده است.
- چهار ABI در AAR شناسایی شده‌اند: arm64-v8a، armeabi-v7a، x86 و x86_64.
- امضاهای public API کلاس‌های اصلی با javap استخراج شده‌اند.
- گزارش قابل مشاهده: https://github.com/arfanblych-web/Matin_VPN/actions/runs/50172076275

با این حال، این موارد هنوز انجام نشده‌اند: افزودن AAR به dependency اپ، نوشتن PlatformInterface adapter، تبدیل پروفایل‌ها، Gradle build و تست اتصال واقعی. برای قرارداد adapter به docs/PLATFORM_ADAPTER_PLAN.md مراجعه شود.
