package info.cafferata.alltrexx

/** De typen die Alltrexx Live kent (zelfde set als de webkaart en de iOS-app). */
enum class TrackerType(val code: String, val label: Int, val emoji: String, val webPreset: String) {
    PERSON("PERSON", R.string.type_persoon, "🧍", "wandel"),
    BOAT("BOAT", R.string.type_boot, "⛵", "boot"),
    BIKE("BIKE", R.string.type_fiets, "🚴", "fiets"),
    CAR("CAR", R.string.type_auto, "🚗", "auto"),
    TRAIN("TRAIN", R.string.type_trein, "🚆", "trein"),
    PLANE("PLANE", R.string.type_vliegtuig, "✈️", "vlieg");

    companion object {
        fun van(code: String?): TrackerType? = entries.firstOrNull { it.code == code }
    }
}
