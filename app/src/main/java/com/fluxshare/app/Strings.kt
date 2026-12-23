package com.fluxshare.app

class S(val ar: Boolean) {
    private fun t(a: String, e: String) = if (ar) a else e
    val send = t("إرسال", "Send")
    val receive = t("استقبال", "Receive")
    val tagline = t("مشاركة خاصة بدون إنترنت وبدون إعلانات", "Private sharing. No internet, no ads.")
    val settings = t("الإعدادات", "Settings")
    val back = t("رجوع", "Back")
    val next = t("التالي", "Next")
    val start = t("ابدأ", "Start")
    val intro = listOf(
        t("أهلاً بك في FluxShare", "Welcome to FluxShare") to
            t("شارك ملفاتك وتطبيقاتك مع أي هاتف قريب.", "Share files and apps with a nearby phone."),
        t("نفس الشبكة", "Same network") to
            t("اتصل بنفس الواي فاي، أو شغّل نقطة الاتصال من أحد الهاتفين.", "Join the same Wi-Fi, or turn on one phone's hotspot."),
        t("تأكد من الرمز", "Check the code") to
            t("قبل أي نقل، لازم يتطابق الرمز على الهاتفين.", "Before any transfer, the code must match on both phones."),
    )
    val pickFiles = t("اختيار ملفات", "Pick files")
    val pickApps = t("اختيار تطبيقات", "Pick apps")
    val selected = t("المحدد", "Selected")
    val clear = t("مسح", "Clear")
    val nearby = t("الأجهزة القريبة", "Nearby devices")
    val searching = t("جاري البحث… افتح «استقبال» على الهاتف الثاني", "Searching… open Receive on the other phone")
    val manual = t("أو اكتب العنوان الظاهر عند المستقبل", "Or type the address shown on the receiver")
    val connect = t("اتصال", "Connect")
    val splitApp = t("تطبيق مجزّأ، غير مدعوم حالياً", "Split app, not supported yet")
    val done = t("تم", "Done")
    val loading = t("جاري التحميل…", "Loading…")
    val waiting = t("بانتظار المرسل…", "Waiting for the sender…")
    val yourAddress = t("عنوانك", "Your address")
    val noNetwork = t("اتصل بالواي فاي أو شغّل نقطة الاتصال", "Join Wi-Fi or turn on the hotspot")
    val connecting = t("جاري الاتصال…", "Connecting…")
    val codeHint = t("هل الرمز نفسه على الهاتفين؟", "Is this code the same on both phones?")
    val matches = t("نعم، متطابق", "Yes, it matches")
    val accept = t("قبول", "Accept")
    val reject = t("رفض", "Reject")
    val waitSender = t("بانتظار تأكيد المرسل…", "Waiting for the sender to confirm…")
    val waitOther = t("بانتظار الطرف الآخر…", "Waiting for the other phone…")
    val transferring = t("جاري النقل…", "Transferring…")
    val success = t("اكتمل النقل", "Transfer complete")
    val savedTo = t("الملفات في: التنزيلات / FluxShare", "Files are in Downloads / FluxShare")
    val failed = t("فشل النقل أو تم إلغاؤه", "Transfer failed or was cancelled")
    val cancel = t("إلغاء", "Cancel")
    val theme = t("الوضع", "Theme")
    val themes = listOf(t("حسب الجهاز", "System"), t("فاتح", "Light"), t("داكن", "Dark"))
    val language = t("اللغة", "Language")
    val appIcon = t("أيقونة التطبيق", "App icon")
    val iconNote = t("قد يتأخر تحديث الأيقونة بضع ثوانٍ.", "The launcher may take a few seconds to update.")
}
