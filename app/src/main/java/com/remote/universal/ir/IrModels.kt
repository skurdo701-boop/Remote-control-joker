package com.remote.universal.ir

enum class DeviceCategory {
    AC, TV, RECEIVER, FAN
}

enum class AcProtocol(val displayName: String) {
    MIDEA("Midea / Fitco (RG10B)"),
    AUX("AUX / Fitco (YKR-H)"),
    HISENSE("Hisense / Kelon / Fitco (DG11J1)"),
    TCL("TCL / OEM (TCL112)"),
    GREE("Gree / General / Starway"),
    HAIER("Haier / Denka / Fresh"),
    LG("LG"),
    SAMSUNG("Samsung"),
    DAIKIN("Daikin")
}

enum class AcMode(val code: Int) {
    AUTO(0), COOL(1), DRY(2), FAN(3), HEAT(4)
}

data class BrandProfile(
    val id: String,
    val name: String,
    val category: DeviceCategory,
    val acProtocol: AcProtocol? = null,
    val necAddress: Int = 0x00FF
)

data class SavedDevice(
    val id: String,
    val customName: String,
    val category: DeviceCategory,
    val acProtocol: AcProtocol?,
    val necAddress: Int
)

data class OnlineIrEntry(
    val path: String,
    val displayName: String,
    val categoryHint: String
)

data class OnlineIrButton(
    val name: String,
    val frequency: Int,
    val pattern: IntArray
)

object RemoteCatalog {
    val acBrands = listOf(
        BrandProfile("ac_fitco_midea", "Fitco (Midea RG10B)", DeviceCategory.AC, AcProtocol.MIDEA),
        BrandProfile("ac_fitco_aux", "Fitco (AUX YKR-H)", DeviceCategory.AC, AcProtocol.AUX),
        BrandProfile("ac_fitco_hisense", "Fitco (Hisense DG11J1)", DeviceCategory.AC, AcProtocol.HISENSE),
        BrandProfile("ac_tcl", "TCL", DeviceCategory.AC, AcProtocol.TCL),
        BrandProfile("ac_gree", "Gree (گري)", DeviceCategory.AC, AcProtocol.GREE),
        BrandProfile("ac_midea", "Midea (ميديا)", DeviceCategory.AC, AcProtocol.MIDEA),
        BrandProfile("ac_aux", "AUX / Chigo (أوكس)", DeviceCategory.AC, AcProtocol.AUX),
        BrandProfile("ac_haier", "Haier / General OEM (هاير)", DeviceCategory.AC, AcProtocol.HAIER),
        BrandProfile("ac_lg", "LG", DeviceCategory.AC, AcProtocol.LG),
        BrandProfile("ac_samsung", "Samsung", DeviceCategory.AC, AcProtocol.SAMSUNG),
        BrandProfile("ac_daikin", "Daikin", DeviceCategory.AC, AcProtocol.DAIKIN)
    )

    val tvBrands = listOf(
        BrandProfile("tv_samsung", "Samsung", DeviceCategory.TV, necAddress = 0xE0E0),
        BrandProfile("tv_lg", "LG", DeviceCategory.TV, necAddress = 0x20DF),
        BrandProfile("tv_sony", "Sony / Hisense", DeviceCategory.TV, necAddress = 0x00BF),
        BrandProfile("tv_tcl", "TCL / Generic Smart TV", DeviceCategory.TV, necAddress = 0x00FF)
    )

    val receiverBrands = listOf(
        BrandProfile("rec_starsat", "StarSat / Tiger / Generic", DeviceCategory.RECEIVER, necAddress = 0x00FF),
        BrandProfile("rec_bein", "beIN / Humax", DeviceCategory.RECEIVER, necAddress = 0x00FE),
        BrandProfile("rec_hdbox", "HD Box / MediaStar", DeviceCategory.RECEIVER, necAddress = 0x807F)
    )

    val fanBrands = listOf(
        BrandProfile("fan_generic", "Universal Stand Fan (NEC)", DeviceCategory.FAN, necAddress = 0x00FF),
        BrandProfile("fan_midea", "Midea / KDK Fan", DeviceCategory.FAN, necAddress = 0x01FE)
    )
}
