# تصمیم فنی موتور VPN

## انتخاب اولیه

موتور منتخب برای نمونهٔ اولیهٔ اندروید، **sing-box از طریق کتابخانهٔ Android libbox** است.

- مخزن کتابخانه: https://github.com/singbox-android/libbox
- آخرین انتشار مشاهده‌شده هنگام بررسی: `1.14.9` (تاریخ انتشار 14 دسامبر 2026). README مخزن هنوز نمونهٔ Gradle قدیمی `com.github.singbox-android:libbox:1.14.0` را نشان می‌دهد؛ بنابراین نسخهٔ dependency را بدون آزمون resolve/build ارتقا نمی‌دهیم.
- کتابخانهٔ Android به‌صورت AAR از GitHub Releases ارائه می‌شود. README مخزن مسیر JitPack را معرفی می‌کند، اما کلاینت رسمی SagerNet در build فعلی خود AAR محلی (`app/libs/libbox.aar`) را مصرف می‌کند. این دو مسیر را نباید بدون آزمون معادل فرض کرد.
- مخزن کلاینت رسمی اندروید برای مطالعهٔ الگوی پیاده‌سازی: https://github.com/SagerNet/sing-box-for-android
- مستندات Android: https://sing-box.sagernet.org/en/docs/clients/android/

## دلیل انتخاب

libbox به‌طور مشخص برای استفاده از sing-box در برنامه‌های Android ارائه شده است. این مسیر از اجرای یک فایل اجرایی مستقل با ProcessBuilder مناسب‌تر است؛ چرخهٔ عمر VPN اندروید باید با VpnService و رابط بومی کتابخانه هماهنگ شود.

## ملاحظات مجوز

مخزن libbox مجوز GPL-3.0 را اعلام می‌کند. پیش از انتشار یا توزیع APK باید اثر استفاده و پیوند با این کتابخانه بر مجوز کل برنامه بررسی شود و متن مجوز، اعلان‌های حق‌نشر و کد منبع/تعهدات متن‌باز لازم فراهم شود. تا پایان این بررسی، این انتخاب برای توسعه و آزمایش است و مجوز انتشار نهایی تلقی نمی‌شود.

## کارهای لازم پیش از اتصال واقعی

1. تثبیت نسخهٔ libbox؛ انتشار `1.14.9` دیده شده، اما باید سازگاری artifact و API آن با پروژهٔ ما بررسی شود.
2. انتخاب مسیر دریافت: JitPack مطابق README کتابخانه یا AAR محلی مطابق کلاینت رسمی؛ سپس اجرای build واقعی برای تأیید دریافت artifact و ABIها. تا آن زمان dependency به پروژه اضافه نشود.
3. API سطح بالا در نمونهٔ رسمی بررسی شد: `SetupOptions`/`setup`، `newCommandServer`، `CommandServer.start()`، `startOrReloadService()`، `closeService()` و `PlatformInterface.openTun(TunOptions)`؛ قرارداد و منابع در `docs/LIBBOX_ANDROID_API.md` ثبت شده‌اند. امضاهای کامل callbackها و تطبیق دقیق با AAR نسخهٔ 1.14.9 هنوز باقی است.
4. طراحی adapter بین پروفایل‌های VLESS/VMess/Shadowsocks و قالب پیکربندی sing-box؛ اعتبارسنجی و خطاهای parse باید روشن باشند.
5. اتصال descriptor تونل Android به libbox، اجرای سرویس foreground و مدیریت notification، permission، stop/revoke و تغییر شبکه.
6. آزمایش روی دستگاه واقعی: ترافیک، DNS، IPv6، قطع شبکه، توقف اجباری، مصرف باتری و بازگشت از خطا.

## بررسی سازگاری پروژه

- پروژهٔ Matin VPN از `settings.gradle.kts` با فقط `google()` و `mavenCentral()` استفاده می‌کند؛ JitPack فعلاً در مخازن dependency ثبت نشده است.
- نسخهٔ فعلی Android Gradle Plugin برابر 8.7.3 و Kotlin برابر 2.0.21 است؛ قبل از افزودن JitPack باید تنظیمات repository در `settings.gradle.kts` تغییر کند.
- پروژهٔ رسمی Android از فایل AAR محلی استفاده می‌کند. انتشار 1.14.9 یک `libbox.aar` با اندازهٔ 119,869,771 بایت و SHA-256 اعلام‌شدهٔ `762fc56f5be9664cdd7783ce9296d2452c74d4cb3619f93abf3801f4b091dbac` دارد. این checksum هنوز روی فایل دریافت‌شده در محیط پروژه محاسبه نشده است؛ جزئیات در `docs/LIBBOX_ANDROID_API.md` ثبت شده‌اند.

## وضعیت فعلی

API سطح بالا و الگوی چرخهٔ عمر از سورس رسمی مطالعه و در `docs/LIBBOX_ANDROID_API.md` مستند شده است؛ اما امضاهای کامل callbackها و تطبیق با باینری نسخهٔ انتخابی هنوز تأیید نشده‌اند.

هیچ dependency از libbox هنوز به برنامه اضافه نشده و هیچ تونل واقعی ساخته نمی‌شود. مجوز VPN اندروید در رابط کاربری درخواست می‌شود، اما دریافت مجوز به معنی اتصال نیست. برای عبور ترافیک، علاوه بر کلاینت، یک سرور/پروفایل معتبر و فعال لازم است.
