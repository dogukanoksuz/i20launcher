package com.i20.launcher

import android.content.Context

/** Yüklü uygulamaları kabaca ayırır. Kendisi hiçbir şeyi kapatmaz ya da silmez. */
object Bloat {
    enum class Kind(val title: String, val note: String) {
        OFF("Kapatılabilir", "Araçta gerekmeyen, bilinen uygulamalar. Dokun, sonra Devre dışı bırak'ı seç; geri açılabilir."),
        USER("Sonradan yüklenenler", "Kullanmadığını kaldırabilirsin"),
        ASK("Emin değilim", "Ne olduğunu bilmiyorsan dokunma"),
        KEEP("Dokunma", "Android, teyp, Bluetooth, kamera ve CarPlay parçaları"),
    }
    class Item(val name: String, val pkg: String, val mb: Long, val off: Boolean)

    private val off = Regex("com\\.google\\.android\\.(apps\\.(tachyon|docs|photos|keep|magazines|subscriptions.*|wellbeing|podcasts|youtube\\.music|nbu.*)|videos|gm|calendar|feedback|music|play\\.games)|com\\.android\\.(egg|dreams\\..*|printspooler|bips|traceur|wallpaper\\.livepicker|bookmarkprovider)|com\\.(facebook|netflix|tencent|baidu)\\..*")
    private val keep = Regex("android|com\\.(android|tw|zjinnova|unisoc|sprd|spreadtrum|qualcomm|mediatek|google\\.android\\.(gms|gsf|webview|permissioncontroller|packageinstaller|inputmethod|ext|providers|networkstack|modulemetadata|overlay))(\\..*)?|com\\.google\\.android\\.(networkstack|providers|ext).*|vendor\\..*")

    fun scan(c: Context): Map<Kind, List<Item>> {
        val pm = c.packageManager
        return pm.getInstalledApplications(0).groupBy({ a ->
            val name = pm.getApplicationLabel(a).toString()
            when {
                a.packageName == c.packageName || a.packageName == Prefs.zlink || "launcher" in name.lowercase() || "launcher" in a.packageName.lowercase() -> Kind.KEEP
                off.matches(a.packageName) -> Kind.OFF
                a.flags and 1 == 0 -> Kind.USER
                keep.matches(a.packageName) -> Kind.KEEP
                else -> Kind.ASK
            }
        }) { a -> Item(pm.getApplicationLabel(a).toString(), a.packageName, java.io.File(a.sourceDir).length() / 1048576, !a.enabled) }
            .mapValues { it.value.sortedByDescending { i -> i.mb } }
    }
}
