# DualWallpaper

## الرفع والبناء
1. أنشئ Repository جديد على GitHub.
2. ارفع كل محتويات هذا المجلد (بما فيها مجلد `.github` وملف `app/keystore/dualwallpaper.jks`) على الفرع `main`.
3. افتح تبويب **Actions** ← **Build APK** ← **Run workflow** (أو سيعمل تلقائياً مع كل push).
4. بعد انتهاء البناء: حمّل الـ APK من **Releases** أو من **Artifacts** داخل الـ run.

لو فشل البناء: افتح الـ run وانسخ سطور الأخطاء من **Summary** أو حمّل `build-log`.

## استقبال الصور من المعرض
من أي تطبيق معرض اختر **مشاركة** (أو **تعيين كـ**) ثم **DualWallpaper** وحدد: خلفية النهار / الليل / الاثنين.

## التحديث
1. عدّل `version.properties` (ارفع `VERSION_CODE` بمقدار 1 وغيّر `VERSION_NAME`).
2. اكتب التغييرات في `CHANGELOG.md` تحت عنوان `## <رقم الإصدار>`.
3. ارفع التعديلات، وسيُنشئ GitHub Release جديد باسم `v<رقم الإصدار>` تلقائياً.

---

1. Create a GitHub repository and push this whole folder to `main`.
2. Open **Actions → Build APK → Run workflow**.
3. Download the APK from **Releases** (or the run's Artifacts).

To update: edit `version.properties`, add notes to `CHANGELOG.md`, push.
