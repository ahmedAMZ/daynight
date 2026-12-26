package com.dualwallpaper.app

/** One released version. Add a new entry at the top of [Changelog.releases] with every update. */
class Release(val version: String, val en: List<String>, val ar: List<String>)

object Changelog {
    val releases: List<Release> = listOf(
        Release(
            "1.31.0",
            en = listOf("Custom color window: a flexible grid of 96 round swatches (24 hues in 4 saturation bands) that adapts to the window width, instead of the square tiles."),
            ar = listOf("نافذة اللون المخصص: شبكة مرنة من 96 لوناً دائرياً (24 درجة لون في 4 مستويات تشبع) تتكيّف مع عرض النافذة بدل المربعات.")
        ),
        Release(
            "1.30.0",
            en = listOf(
                "Generator: new Adjust button next to Colors, with photo-editor style icon tools: Hue, Saturation and the new Brightness, Contrast, Warmth, Tint, Fade and Vignette. Hue and Saturation moved here from the Colors window.",
                "Generator: Use as wallpaper and Save to device now keep your shape size too."
            ),
            ar = listOf(
                "المولّد: زر جديد اسمه تعديل بجوار الألوان، بأدوات على شكل أيقونات مثل محرر الصور: درجة اللون والتشبع وجديد السطوع والتباين والدفء والصبغة والبهتان والتظليل. نُقل شريطا درجة اللون والتشبع من نافذة الألوان إليه.",
                "المولّد: تعيين كخلفية والحفظ على الجهاز أصبحا يحافظان على حجم الأشكال أيضاً."
            )
        ),
        Release(
            "1.29.0",
            en = listOf("Generator: Shuffle, Set as wallpaper, Save to device and the heart are now one bar of icons, right above the Colors / Style / Shapes bar."),
            ar = listOf("المولّد: أزرار العشوائي والتعيين كخلفية والحفظ على الجهاز والقلب أصبحت في شريط واحد من الأيقونات فوق شريط الألوان والنمط والأشكال مباشرة.")
        ),
        Release(
            "1.28.0",
            en = listOf(
                "Generator: the shapes in the Shapes style are bigger again.",
                "Generator: the previews now grow to fill all the free space above the buttons."
            ),
            ar = listOf(
                "المولّد: الأشكال في ستايل Shapes أصبحت أكبر مرة أخرى.",
                "المولّد: المعاينة أصبحت تكبر لتملأ كل المساحة الفارغة فوق الأزرار."
            )
        ),
        Release(
            "1.27.0",
            en = listOf(
                "Generator: the shapes in the Shapes style are a little bigger.",
                "Generator: swipe the previews left or right to browse the generated wallpapers (instead of the arrows). A tip explains it the first time, and a counter shows where you are."
            ),
            ar = listOf(
                "المولّد: الأشكال في ستايل Shapes أصبحت أكبر قليلاً.",
                "المولّد: اسحب المعاينة يميناً أو يساراً للتنقل بين الخلفيات المولّدة بدل الأسهم. نصيحة توضح ذلك أول مرة، وعدّاد يبيّن موضعك."
            )
        ),
        Release(
            "1.26.0",
            en = listOf("Generator: floating toolbar like a photo editor. The Colors, Style and Shapes windows now grow out of the button you tap."),
            ar = listOf("المولّد: شريط عائم يشبه محرر الصور. نوافذ الألوان والنمط والأشكال تنبثق الآن من نفس الزر الذي تضغط عليه.")
        ),
        Release(
            "1.25.0",
            en = listOf("Color picker: a grid of colors for quick choosing."),
            ar = listOf("نافذة الألوان: شبكة ألوان للاختيار السريع.")
        ),
        Release(
            "1.24.0",
            en = listOf("Generator: custom colors are saved next to the preset colors."),
            ar = listOf("المولّد: الألوان المخصصة تُحفظ بجانب الألوان الجاهزة.")
        ),
        Release(
            "1.23.0",
            en = listOf("Generator: colors, styles and shapes moved to a bottom bar with pop-up menus."),
            ar = listOf("المولّد: الألوان والأنماط والأشكال في شريط سفلي بقوائم منبثقة.")
        ),
        Release(
            "1.22.0",
            en = listOf("Generator: new shape size slider for Shapes and other styles."),
            ar = listOf("المولّد: شريط جديد للتحكم في حجم الأشكال في Shapes وأنماط أخرى.")
        ),
        Release(
            "1.21.0",
            en = listOf("Generator: removed Benzene rings, Islamic ornament and Liquid glass."),
            ar = listOf("المولّد: حذف أنماط حلقات البنزين والزخارف الإسلامية والزجاج السائل.")
        ),
        Release(
            "1.20.0",
            en = listOf("Library: long-press to select several wallpapers, then delete them (with Undo) or share them as images."),
            ar = listOf("المكتبة: اضغط مطولاً لتحديد أكثر من خلفية، ثم احذفها (مع التراجع) أو شاركها كصور.")
        ),
        Release(
            "1.19.0",
            en = listOf("Library: long-press a saved wallpaper to delete it (with Undo), plus a tip that explains it."),
            ar = listOf("المكتبة: اضغط مطولاً على خلفية محفوظة لحذفها (مع التراجع)، ونصيحة توضّح ذلك.")
        ),
        Release(
            "1.18.0",
            en = listOf("Favorites: smooth bright red heart, and saved wallpapers can be edited later."),
            ar = listOf("المفضلة: قلب أحمر فاقع بحركة سلسة، ويمكن تعديل الخلفيات المحفوظة لاحقاً.")
        ),
        Release(
            "1.17.0",
            en = listOf("Generator: 3 new chemistry styles: Molecule, Benzene rings, and Atom and orbits."),
            ar = listOf("المولّد: 3 أنماط كيمياء جديدة: جزيء كبير، حلقات بنزين، وذرة ومدارات.")
        ),
        Release(
            "1.16.0",
            en = listOf("Generator: better balanced compositions in the older styles, with closer colors and a calmer top area."),
            ar = listOf("المولّد: توزيع أكثر توازناً في الأنماط القديمة، مع ألوان متقاربة ومساحة أهدأ أعلى الشاشة.")
        ),
        Release(
            "1.15.0",
            en = listOf("Generator: calmer designs, with fewer shapes and less fine detail in the styles."),
            ar = listOf("المولّد: تصميمات أهدأ، بعدد أشكال أقل وتفاصيل دقيقة أقل في الأنماط.")
        ),
        Release(
            "1.14.0",
            en = listOf("Generator: removed the Star and cross style."),
            ar = listOf("المولّد: حذف نمط نجمة وصليب.")
        ),
        Release(
            "1.13.0",
            en = listOf("Generator: 5 new Islamic styles: Mosque at sunset, Night and crescent, Mihrab, Star and cross, and Ramadan lanterns."),
            ar = listOf("المولّد: 5 أنماط إسلامية جديدة: مسجد وقت الغروب، ليلة وهلال، محراب، نجمة وصليب، وفوانيس رمضان.")
        ),
        Release(
            "1.12.0",
            en = listOf("Generator: 3 new calm styles: Sand dunes, Leaves and Constellations."),
            ar = listOf("المولّد: 3 أنماط هادئة جديدة: كثبان رملية، أوراق نباتية، وكوكبات النجوم.")
        ),
        Release(
            "1.11.0",
            en = listOf("Generator: new Liquid glass style, with random glass shapes in any color."),
            ar = listOf("المولّد: ستايل جديد زجاج سائل بأشكال زجاجية عشوائية وبأي لون.")
        ),
        Release(
            "1.10.0",
            en = listOf("Check for updates from the About screen, then download and install the new version."),
            ar = listOf("البحث عن التحديثات من شاشة عن التطبيق ثم تنزيل الإصدار الجديد وتثبيته.")
        ),
        Release(
            "1.9.0",
            en = listOf(
                "The app is now called DayNight, with the new package name com.daynight.app (it installs as a separate app: use Backup in the old one and Restore here).",
                "Saved pictures go to Pictures/DayNight and backup files are named DayNight_backup. Older backups can still be restored."
            ),
            ar = listOf(
                "اسم التطبيق أصبح DayNight واسم الباكدج الجديد com.daynight.app (يُثبَّت كتطبيق منفصل: استخدم النسخ الاحتياطي في القديم ثم الاستعادة هنا).",
                "الصور المحفوظة تذهب إلى Pictures/DayNight وملفات النسخ الاحتياطي تحمل اسم DayNight_backup، ويمكن استعادة النسخ القديمة."
            )
        ),
        Release(
            "1.8.0",
            en = listOf(
                "Generator: removed the Layers and Arc styles.",
                "Generator: Flow lines are now a little thicker and colored with a harmonious ramp (the hue drifts gently from line to line, with a soft warm touch at one end)."
            ),
            ar = listOf(
                "المولّد: حذف ستايلي طبقات وقوس مضيء.",
                "المولّد: خطوط Flow أصبحت أسمك قليلاً وملوّنة بتدرج متناسق (يتغير اللون برفق من خط لآخر مع لمسة دافئة خفيفة في أحد الطرفين)."
            )
        ),
        Release(
            "1.7.0",
            en = listOf(
                "Live wallpaper: the sun and moon now have a small, soft, natural glow (a smooth gradient) instead of rings.",
                "Generator: removed Benzene rings, Lab glassware, Organic compounds, Inorganic crystals and Pills.",
                "Generator: new Islamic ornament style, inspired by the geometric patterns of Islamic architecture (eight-pointed stars in octagons).",
                "Generator: new Ripples style (flowing waves with a light band, a deep band and fine ripples).",
                "Generator: new Layers style (interlocking rounded layers with softly glowing edges; pale in light mode, deep in dark mode).",
                "Generator: new Arc style (a big glowing disc with a glossy rim and sparkling dust).",
                "Generator: Contour uses a single shape for all its waves, one group at the top and one at the bottom, and the two groups never touch."
            ),
            ar = listOf(
                "الخلفية الحية: أصبح حول الشمس والقمر توهج صغير ناعم وطبيعي (تدرج سلس) بدل الحلقات.",
                "المولّد: حذف حلقات البنزين وأدوات المعمل والمركبات العضوية والبلورات غير العضوية والكبسولات.",
                "المولّد: ستايل جديد زخارف إسلامية مستوحى من النقوش الهندسية في العمارة الإسلامية (نجوم ثمانية داخل مثمنات).",
                "المولّد: ستايل جديد تموجات (موجات منسابة مع شريط فاتح وشريط داكن وتموجات دقيقة).",
                "المولّد: ستايل جديد طبقات (طبقات مستديرة متداخلة بحواف مضيئة ناعمة؛ فاتحة في الوضع النهاري وعميقة في الليلي).",
                "المولّد: ستايل جديد قوس مضيء (قرص كبير متوهج بإطار لامع وغبار متلألئ).",
                "المولّد: ستايل Contour أصبح يستخدم شكلاً واحداً لكل التموجات، مجموعة في الأعلى ومجموعة في الأسفل، ولا تلتصق المجموعتان ببعضهما."
            )
        ),
        Release(
            "1.6.0",
            en = listOf(
                "The app is now called AZ walls.",
                "Live wallpaper: the sun and moon no longer animate. Thin, small, softly glowing rings now surround them, in the color of the sun or the moon.",
                "Live wallpaper: the moon shows the real phase of the month (new moon, crescent, quarter, gibbous, full).",
                "Live wallpaper: the location is requested once and then updated automatically. The location card and the sunrise / sunset times were removed.",
                "The On / Off pill is smaller.",
                "Generator: you can pick any color you like with the new custom color button (color wheel, hue, saturation or a hex code).",
                "Generator: Contour now uses the same calm tone ramp and shapes as the old Arches style.",
                "Generator: removed Ribbons, Arches, Discs, Rings, Bands, Grain and Dots.",
                "Generator: 4 new chemistry inspired styles: Benzene rings, Lab glassware, Inorganic crystals and Organic compounds.",
                "About moved to the bottom of the main screen and now includes this change log."
            ),
            ar = listOf(
                "اسم التطبيق أصبح AZ walls.",
                "الخلفية الحية: تم إيقاف حركة الشمس والقمر، وأُضيفت حولهما حلقات رفيعة صغيرة خفيفة مضيئة بلون الشمس أو القمر.",
                "الخلفية الحية: القمر يعرض الشكل الحقيقي لحالته خلال الشهر (محاق، هلال، تربيع، أحدب، بدر).",
                "الخلفية الحية: يُطلب الموقع مرة واحدة ثم يتحدّث تلقائياً. تم حذف شريط الموقع ومواقيت الشروق والغروب.",
                "زر التشغيل / الإيقاف أصبح أصغر.",
                "المولّد: زر جديد لاختيار أي لون تريده (عجلة ألوان أو درجة اللون والتشبّع أو كود Hex).",
                "المولّد: ستايل Contour أصبح يستخدم نفس تدرجات وأشكال ستايل Arches القديم.",
                "المولّد: حذف Ribbons وArches وDiscs وRings وBands وGrain وDots.",
                "المولّد: 4 ستايلات جديدة مستوحاة من الكيمياء: حلقات البنزين، أدوات المعمل الزجاجية، البلورات غير العضوية، والمركبات العضوية.",
                "تم نقل زر عن التطبيق إلى أسفل الشاشة الرئيسية وأصبح يتضمن سجل التغييرات هذا."
            )
        ),
        Release(
            "1.5.1",
            en = listOf("The On / Off switch is now a compact pill with a power icon in the top bar."),
            ar = listOf("زر التشغيل / الإيقاف أصبح كبسولة صغيرة بأيقونة طاقة في الشريط العلوي.")
        ),
        Release(
            "1.5.0",
            en = listOf(
                "New Live wallpaper tab: a sky that follows the sun at your location, with a night sky, stars and a moon. 4 styles (Horizon, Hills, Ocean, Abstract) and a time-of-day preview.",
                "The live wallpaper only draws while the screen is on, with no wake locks and no alarms.",
                "Very wide images now make a scrollable wallpaper.",
                "Generator: the Light variant no longer uses a white background.",
                "Backup includes the live wallpaper style and location."
            ),
            ar = listOf(
                "تبويب جديد للخلفية الحية: سماء تتبع الشمس حسب موقعك، مع ليل ونجوم وقمر. 4 ستايلات (أفق، تلال، محيط، تجريدي) ومعاينة حسب وقت اليوم.",
                "الخلفية الحية ترسم فقط أثناء تشغيل الشاشة، بدون Wake Lock أو منبهات.",
                "الصور العريضة جداً تصبح خلفية قابلة للتمرير.",
                "المولّد: النسخة النهارية لم تعد بخلفية بيضاء.",
                "النسخة الاحتياطية تشمل ستايل الخلفية الحية والموقع."
            )
        ),
        Release(
            "1.4.0",
            en = listOf(
                "Share an image from any gallery app (Share, or Set as) to choose Light wallpaper, Dark wallpaper or both.",
                "Generator remembers the number and types of shapes separately for each style.",
                "Generator: Contour improved, with a tinted backdrop instead of white.",
                "Generator: new calm styles Arches, Dots, Flow and Pills."
            ),
            ar = listOf(
                "مشاركة صورة من أي تطبيق معرض (مشاركة أو تعيين كـ) لاختيار الخلفية النهارية أو الليلية أو الاثنتين.",
                "المولّد يتذكر عدد وأنواع الأشكال لكل ستايل على حدة.",
                "المولّد: تحسين Contour مع خلفية ملوّنة بدل الأبيض.",
                "المولّد: ستايلات هادئة جديدة Arches وDots وFlow وPills."
            )
        ),
        Release(
            "1.3.0",
            en = listOf(
                "Generator: new Types of shapes picker under Number of shapes.",
                "Generator: new styles Discs, Glass, Ribbons and Sun; removed Cards, Waves, Petals, Nested and Confetti."
            ),
            ar = listOf(
                "المولّد: اختيار جديد لأنواع الأشكال أسفل عدد الأشكال.",
                "المولّد: ستايلات جديدة Discs وGlass وRibbons وSun وحذف Cards وWaves وPetals وNested وConfetti."
            )
        ),
        Release(
            "1.2.0",
            en = listOf(
                "Generator: 9 new styles inspired by reference wallpapers and 5 new shapes.",
                "Generator: smaller previews, Colors and Shapes menus, previous / next arrows and Number of shapes."
            ),
            ar = listOf(
                "المولّد: 9 ستايلات جديدة مستوحاة من خلفيات مرجعية و5 أشكال جديدة.",
                "المولّد: معاينات أصغر، قائمتا الألوان والأشكال، أسهم السابق / التالي وعدد الأشكال."
            )
        ),
        Release(
            "1.1.0",
            en = listOf(
                "Generator: 23 Material 3 Expressive inspired shapes and 3 new styles.",
                "Save to device, a Library for favorites, and backup / restore of everything.",
                "Generator settings are remembered."
            ),
            ar = listOf(
                "المولّد: 23 شكلاً مستوحى من Material 3 Expressive و3 ستايلات جديدة.",
                "حفظ على الجهاز، ومكتبة للمفضلة، ونسخ احتياطي واستعادة لكل شيء.",
                "إعدادات المولّد تُحفظ."
            )
        ),
        Release(
            "1.0.0",
            en = listOf(
                "First release.",
                "Light / Dark wallpaper for Lock screen and Home screen that switches with the device theme.",
                "Random Material You style wallpaper generator."
            ),
            ar = listOf(
                "الإصدار الأول.",
                "خلفية نهارية / ليلية لشاشة القفل والشاشة الرئيسية تتبدّل مع ثيم الجهاز.",
                "مولّد خلفيات عشوائي بأسلوب Material You."
            )
        )
    )
}
