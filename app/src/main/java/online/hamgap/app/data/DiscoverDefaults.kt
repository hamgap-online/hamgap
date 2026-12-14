package online.hamgap.app.data

/**
 * محتوای پیش‌فرض تب کشف.
 *
 * این فهرست فقط وقتی نشان داده می‌شود که مدیر هنوز چیزی در Firestore ننوشته باشد
 * (یا خواندن مجموعه اجازه نداشته باشد). به‌محض اینکه اولین بنر یا آیتم در پنل
 * مدیریت ساخته شود، همان محتوای واقعی جای این‌ها را می‌گیرد.
 */
object DiscoverDefaults {

    const val CATEGORY_CONNECTION = "ارتباط"
    const val CATEGORY_ACCOUNT = "حساب من"

    /** بنر پیش‌فرض نداریم؛ صفحه در نبود بنر کارت خوش‌آمد خودش را می‌کشد. */
    val banners: List<DiscoverBanner> = emptyList()

    val items: List<DiscoverItem> = listOf(
        DiscoverItem(
            id = "default_chats",
            section = DiscoverItem.SECTION_MINI_APP,
            name = "گفت‌وگوها",
            description = "همه‌ی گفت‌وگوهای تو",
            category = CATEGORY_CONNECTION,
            iconKey = "chat",
            colorHex = "#0F766E",
            target = "chats",
            order = 10
        ),
        DiscoverItem(
            id = "default_contacts",
            section = DiscoverItem.SECTION_MINI_APP,
            name = "مخاطبین",
            description = "پیدا کردن دوستان",
            category = CATEGORY_CONNECTION,
            iconKey = "people",
            colorHex = "#2563EB",
            target = "contacts",
            order = 20
        ),
        DiscoverItem(
            id = "default_invite",
            section = DiscoverItem.SECTION_MINI_APP,
            name = "دعوت از دوستان",
            description = "هم‌گپ را به دیگران معرفی کن",
            category = CATEGORY_CONNECTION,
            iconKey = "invite",
            colorHex = "#7C3AED",
            target = "invite",
            order = 30
        ),
        DiscoverItem(
            id = "default_profile",
            section = DiscoverItem.SECTION_MINI_APP,
            name = "پروفایل",
            description = "نام، نام کاربری و عکس",
            category = CATEGORY_ACCOUNT,
            iconKey = "person",
            colorHex = "#DB2777",
            target = "profile",
            order = 40
        ),
        DiscoverItem(
            id = "default_settings",
            section = DiscoverItem.SECTION_MINI_APP,
            name = "تنظیمات",
            description = "ظاهر و حریم خصوصی",
            category = CATEGORY_ACCOUNT,
            iconKey = "settings",
            colorHex = "#0891B2",
            target = "settings",
            order = 50
        ),
        DiscoverItem(
            id = "default_qr",
            section = DiscoverItem.SECTION_MINI_APP,
            name = "کد پروفایل",
            description = "کد QR خودت را نشان بده",
            category = CATEGORY_ACCOUNT,
            iconKey = "qr",
            colorHex = "#EA580C",
            target = "profile",
            order = 60
        ),
        DiscoverItem(
            id = "popular_invite",
            section = DiscoverItem.SECTION_POPULAR,
            name = "دعوت از دوستان",
            description = "لینک هم‌گپ را برای دوستت بفرست",
            iconKey = "invite",
            colorHex = "#7C3AED",
            target = "invite",
            order = 10
        ),
        DiscoverItem(
            id = "popular_find",
            section = DiscoverItem.SECTION_POPULAR,
            name = "پیدا کردن دوستان",
            description = "با نام کاربری یا شماره‌ی موبایل جست‌وجو کن",
            iconKey = "search",
            colorHex = "#2563EB",
            target = "contacts",
            order = 20
        ),
        DiscoverItem(
            id = "popular_theme",
            section = DiscoverItem.SECTION_POPULAR,
            name = "ظاهر اپ",
            description = "روشن، تیره یا هماهنگ با سیستم",
            iconKey = "palette",
            colorHex = "#0F766E",
            target = "settings",
            order = 30
        ),
        DiscoverItem(
            id = "popular_privacy",
            section = DiscoverItem.SECTION_POPULAR,
            name = "حریم خصوصی",
            description = "نمایش آخرین بازدید را خودت انتخاب کن",
            iconKey = "shield",
            colorHex = "#16A34A",
            target = "settings",
            order = 40
        ),
        DiscoverItem(
            id = "popular_about",
            section = DiscoverItem.SECTION_POPULAR,
            name = "درباره هم‌گپ",
            description = "نسخه و اطلاعات اپ",
            iconKey = "info",
            colorHex = "#64748B",
            target = "settings",
            order = 50
        )
    )
}
