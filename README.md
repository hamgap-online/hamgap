# هم‌گپ (Hamgap)

پیام‌رسان اندروید با Kotlin، Jetpack Compose و Firebase.

این نسخه از صفر نوشته شده و مدل داده‌اش طوری چیده شده که با قوانین امنیتی Firestore
تعارض نداشته باشد: لیست گفت‌وگوها از زیرمجموعه‌ی خود کاربر خوانده می‌شود، پس نه به
ایندکس ترکیبی نیاز است و نه به قاعده‌ای که کل مجموعه را باز کند.

## ساختار داده

```
users/{uid}                            نام، ایمیل، displayNameLower (برای جست‌وجو)
users/{uid}/chats/{chatId}             لیست گفت‌وگوهای همان کاربر + پیش‌نمایش آخرین پیام
chats/{chatId}                         { memberIds: [a, b], type: "direct" }
chats/{chatId}/messages/{messageId}    { senderId, text, createdAt }
```

شناسه‌ی هر گفت‌وگوی دونفره از مرتب‌کردن uid دو نفر ساخته می‌شود، پس هر دو طرف همیشه
به یک رشته می‌رسند.

## اجرای اپ

1. در کنسول Firebase پروژه‌ی `hamgap-bc35b` → Build → Authentication → Email/Password را Enable کن.
2. Build → Firestore Database → Rules: کل محتوای فایل `firestore.rules` را جای متن فعلی بگذار و Publish کن.
3. APK را نصب کن (فایل `app/google-services.json` داخل مخزن هست).

ساخت APK: هر push روی `main` یا اجرای دستی ورک‌فلوی «Build APK» در تب Actions.

## وضعیت امکانات

- ورود و ثبت‌نام با ایمیل و رمز
- جست‌وجوی کاربر با نام نمایشی
- گفت‌وگوی دونفره‌ی زمان‌واقعی (متن)
- لیست گفت‌وگوها با پیش‌نمایش آخرین پیام
- رابط فارسی راست‌به‌چپ، تم روشن و تاریک

ارسال عکس و اعلان پوش هنوز نیست: هر دو به Firebase Storage و Cloud Functions روی پلن
Blaze نیاز دارند. بعد از فعال‌کردن آن پلن، هر کدام در یک قدم اضافه می‌شوند.
