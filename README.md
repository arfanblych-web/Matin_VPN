# دستیار تخصصی هوشمند Matin VPN

نسخه اولیه یک دستیار فارسی برای فهم مستندات پروژه Matin VPN، بررسی ساختار کانفیگ sing-box و پاسخ‌گویی مستند به پرسش‌های مربوط به پروفایل‌های VLESS، VMess و Shadowsocks.

## دامنه و محدودیت‌ها
- مستندات مخزن و فایل‌های محلی پوشه `data/` منابع حقیقت هستند.
- فرمت‌های Markdown، TXT، JSON، YAML، TOML، INI/CONF و PDF خوانده می‌شوند.
- لینک اشتراک راه دور خودکار دریافت نمی‌شود؛ محتوای خروجی را با رعایت امنیت در محیط محلی قرار دهید.
- لینک‌های کامل پروفایل و مقادیر حساس پیش از ایندکس‌سازی ماسک می‌شوند.
- بررسی ساختاری، اتصال واقعی یا سازگاری runtime را تضمین نمی‌کند.

## نصب
Python 3.11 یا جدیدتر:

```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\\Scripts\\activate
pip install -e ".[dev]"
cp .env.example .env
```

## مدل
پیش‌فرض Ollama با API سازگار با OpenAI است:

```dotenv
LLM_BASE_URL=http://localhost:11434/v1
LLM_API_KEY=ollama
LLM_MODEL=qwen2.5:7b
LLM_TIMEOUT=60
RAG_TOP_K=5
API_ACCESS_TOKEN=replace-with-a-long-random-secret
API_ALLOWED_ORIGINS=https://your-app.example
```

مدل را در Ollama دریافت و سرویس را اجرا کنید. برای سرویس دیگر، URL، کلید و نام مدل را تنظیم کنید. مقدار `API_ACCESS_TOKEN` برای استفاده از API الزامی است؛ یک مقدار تصادفی و طولانی بسازید و هرگز آن را در Git commit نکنید. اگر کلاینت مرورگری دارید، دامنه دقیق آن را در `API_ALLOWED_ORIGINS` قرار دهید؛ این مقدار برای اپلیکیشن اندروید native لازم نیست.

## افزودن منابع
مستندات و نمونه کانفیگ‌های بدون اطلاعات محرمانه را در `data/` قرار دهید. ایندکس محلی در هر اجرا ساخته می‌شود.

## اجرای دستیار
```python
from src.agent.agent import VPNExpertAgent
from src.agent.llm import OpenAICompatibleClient
from src.rag.ingest import load_data
from src.rag.retriever import Retriever

agent = VPNExpertAgent(OpenAICompatibleClient(), Retriever(load_data("data")))
result = agent.answer("آیا VLESS با WebSocket پشتیبانی می‌شود؟")
print(result.answer, result.sources)
```

## اجرای مستقیم از خط فرمان

پس از تنظیم مدل و قرار دادن منابع در `data/`:

```bash
python -m src.agent.cli "آیا VLESS با WebSocket پشتیبانی می‌شود؟"
```

برای بررسی ساختاری یک فایل JSON محلی:

```bash
python -m src.agent.cli "این کانفیگ را بررسی کن" --config ./config.json
```

این ابزار فقط ساختار فایل را بررسی می‌کند و اتصال واقعی را آزمایش نمی‌کند.

## اجرای API آنلاین

> نکته امنیتی: برای اتصال مستقیم اندروید، `FIREBASE_PROJECT_ID` را تنظیم کنید تا API توکن Firebase ID را از هدر `Authorization: Bearer <ID_TOKEN>` اعتبارسنجی کند. سرور باید Application Default Credentials یا دسترسی امن Firebase Admin داشته باشد؛ فایل service-account را هرگز داخل APK یا Git قرار ندهید. اگر Firebase تنظیم نشده باشد، API به کلید مشترک `X-API-Key` محدود می‌شود که فقط برای ارتباط سروربه‌سرور مناسب است.

اجرای محلی:

```bash
uvicorn src.api.app:app --host 0.0.0.0 --port 8000
```

- بررسی سلامت: `GET /health`
- پرسش از دستیار: `POST /v1/ask`
- احراز هویت اندروید: هدر `Authorization: Bearer <FIREBASE_ID_TOKEN>` با تنظیم `FIREBASE_PROJECT_ID`.
- احراز هویت سروربه‌سرور در حالت بدون Firebase: هدر `X-API-Key`.
- مستندات عمومی Swagger عمداً غیرفعال است.

نمونه درخواست:

```bash
curl -X POST http://localhost:8000/v1/ask \
  -H "Content-Type: application/json" \
  -H "X-API-Key: YOUR_API_ACCESS_TOKEN" \
  -d '{"question":"چطور پروفایل را در برنامه بررسی کنم؟"}'
```

ساخت و اجرای کانتینر:

```bash
docker build -t matin-vpn-specialist-ai .
docker run --rm -p 8000:8000 \
  -e API_ACCESS_TOKEN="YOUR_LONG_RANDOM_SECRET" \
  -e LLM_BASE_URL="http://YOUR_REACHABLE_MODEL_HOST:11434/v1" \
  -e LLM_API_KEY="ollama" \
  -e LLM_MODEL="qwen2.5:7b" \
  -v "$(pwd)/data:/app/data:ro" \
  matin-vpn-specialist-ai
```

آدرس مدل باید از داخل کانتینر قابل دسترسی باشد. برای Firebase Admin در محیط ابری از Application Default Credentials یا هویت سرویس میزبان استفاده کنید؛ کلید سرویس را در مخزن قرار ندهید. برای استقرار عمومی، فقط پشت HTTPS اجرا کنید.

### استقرار با Render
فایل `render.yaml` برای ساخت سرویس وب از طریق Blueprint آماده شده است:
1. مخزن را در Render از بخش Blueprint به حساب متصل کنید.
2. متغیرهای محرمانه `LLM_BASE_URL` و `LLM_API_KEY` را در داشبورد سرویس وارد کنید. آدرس مدل باید از شبکه Render قابل دسترسی باشد؛ `localhost` گوشی یا رایانه شما در سرور ابری کار نمی‌کند.
3. پس از پایان استقرار، آدرس HTTPS سرویس را در فیلد «آدرس سرور API» داخل برنامه وارد کنید.
4. مقدار `API_ACCESS_TOKEN` به‌صورت خودکار در Render تولید می‌شود؛ آن را از داشبورد محرمانه بردارید و فقط برای آزمایش شخصی در فیلد «کلید API» برنامه وارد کنید.

سرویس رایگان ممکن است پس از بی‌کاری متوقف شود و درخواست اول با تأخیر پاسخ دهد. ایجاد سرویس و تکمیل متغیرهای محرمانه نیازمند ورود و اقدام مالک حساب Render است؛ این مخزن به‌تنهایی سرویس را منتشر نمی‌کند.

### اتصال در اپ اندروید
در نسخه 0.5.0، بخش «دستیار هوشمند متین» به صفحه اصلی اضافه شده است. آدرس HTTPS سرویس، کلید API و سؤال را وارد کنید؛ پاسخ، نام منابع و یادداشت بازبینی نمایش داده می‌شوند. آدرس سرور در تنظیمات محلی برنامه ذخیره می‌شود، اما کلید API فقط در حافظه موقت صفحه نگه داشته می‌شود.

**محدودیت امنیتی نسخه آزمایشی:** احراز هویت برنامه اندروید در این نسخه با کلید API مشترک انجام می‌شود؛ برای انتشار عمومی، کلید مشترک را در APK قرار ندهید. سرور از اعتبارسنجی Firebase ID Token پشتیبانی می‌کند، اما برای فعال‌سازی آن باید اپ Firebase جداگانه‌ای با شناسه بسته `com.matin.vpn` ثبت و تنظیمات کلاینت و اعتبارنامه امن سرور تهیه شود. فایل Firebase موجود در منابع قبلی برای شناسه بسته دیگری ثبت شده و قابل استفاده مستقیم در این اپ نیست.

## ارزیابی ۲۰ سؤالی
```bash
python -m src.eval.run_eval
```
این اسکریپت پاسخ خام مدل را با ایجنت RAG مقایسه و Token-F1 را گزارش می‌کند. این معیار فقط هم‌پوشانی واژگانی را تقریب می‌زند و جایگزین ارزیابی تخصصی نیست.

## تست و کیفیت کد
```bash
pytest -q
ruff check .
```
GitHub Actions این دو بررسی را در Pull Request و push به main اجرا می‌کند.

## ساختار
```text
src/api    سرویس HTTP با FastAPI و احراز هویت
src/agent  تحلیل سؤال، مدل، تولید و بازبینی
src/rag    ingestion، chunking و جست‌وجوی TF-IDF
src/tools  بررسی فقط‌خواندنی کانفیگ
src/eval   ۲۰ سؤال معیار و مقایسه raw/RAG
tests      تست‌های خودکار
data       منابع محلی
.github/workflows/ci.yml
```
