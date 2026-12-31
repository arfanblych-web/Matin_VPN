# فیلترشکن متین | Matin VPN

کلاینت VPN اندروید با رابط فارسی و موتور شبکهٔ sing-box/libbox.

## وضعیت پروژه

- [x] رابط فارسی راست‌چین با Jetpack Compose
- [x] ذخیرهٔ رمزگذاری‌شدهٔ پروفایل‌ها با AES-GCM و Android Keystore
- [x] دریافت و بررسی checksum هستهٔ رسمی libbox نسخهٔ 1.14.9 در CI
- [x] سرویس foreground مبتنی بر Android VpnService
- [x] ایجاد TUN از روی تنظیمات واقعی دریافت‌شده از libbox
- [x] محافظت سوکت‌های خروجی با VpnService.protect برای جلوگیری از حلقهٔ تونل
- [x] راه‌اندازی CommandServer و ارسال پیکربندی به هسته
- [x] تبدیل اولیهٔ لینک‌های VLESS، VMess و Shadowsocks به پیکربندی sing-box
- [ ] پشتیبانی از تمام گزینه‌ها و transportهای اختصاصی هر نوع لینک
- [ ] نمایش آمار ترافیک و وضعیت زندهٔ اتصال در رابط کاربری
- [ ] تست روی دستگاه واقعی با سرورهای معتبر، شامل DNS، IPv4، IPv6 و تغییر Wi-Fi/دادهٔ همراه

## پروفایل‌های قابل‌ورود

نسخهٔ فعلی تبدیل اولیهٔ لینک‌های زیر را دارد:
- VLESS با TCP، WebSocket، gRPC و HTTP Upgrade؛ TLS و Reality در صورت وجود پارامترهای لازم
- VMess با TCP، WebSocket، gRPC و HTTP Upgrade
- Shadowsocks بدون پلاگین

پروفایل‌های دارای transport یا افزونه‌های پشتیبانی‌نشده رد می‌شوند؛ برنامه نباید اتصال موفقِ ساختگی نشان دهد.

## ساخت

ساخت خودکار GitHub Actions، AAR رسمی libbox را دانلود و SHA-256 آن را بررسی می‌کند و سپس APK آزمایشی را می‌سازد.

برای ساخت محلی، ابتدا فایل رسمی را دریافت کنید:

```bash
mkdir -p app/libs
curl --fail --location \
  "https://github.com/singbox-android/libbox/releases/download/1.14.9/libbox.aar" \
  --output app/libs/libbox.aar
echo "762fc56f5be9664cdd7783ce9296d2452c74d4cb3619f93abf3801f4b091dbac  app/libs/libbox.aar" | sha256sum --check -
```

سپس پروژه را با JDK 17 و Android SDK 35 در Android Studio باز کنید.

## الزامات اتصال

برای عبور واقعی اینترنت، باید یک پروفایل معتبر و فعال از سرور VLESS، VMess یا Shadowsocks وارد شود. برنامه خودش سرور اینترنت یا اشتراک رایگان ایجاد نمی‌کند. صحت اتصال باید با یک سرور واقعی روی دستگاه Android آزمایش شود؛ صرف موفقیت build به معنی تأیید عبور ترافیک نیست.

هیچ سرور، کلید خصوصی یا کانفیگ عمومی ساختگی در مخزن قرار نمی‌گیرد. اطلاعات محرمانه را در GitHub commit نکنید.

## مجوزها

libbox نسخهٔ 1.14.9 تحت GNU GPL v3.0 منتشر شده است. متن مجوز در `LICENSES/GPL-3.0-libbox.txt` و جزئیات وابستگی در `THIRD_PARTY_NOTICES.md` آمده است. پیش از توزیع APK باید الزامات GPL-3.0 و انتشار سورس متناظر رعایت شود.

## شناسهٔ برنامه

`com.matin.vpn`
