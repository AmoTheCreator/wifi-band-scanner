package com.amothecreator.wifibandscanner.wifi

/**
 * Lightweight built-in IEEE OUI (first 3 octets of BSSID) vendor lookup for common
 * routers, mesh systems, and access points, plus randomized/virtual MAC detection.
 */
object OuiLookup {

    fun vendorOf(bssid: String): String? {
        val hex = bssid.uppercase().replace(":", "").replace("-", "")
        if (hex.length < 6) return null
        val prefix = hex.substring(0, 6)
        OUI_MAP[prefix]?.let { return it }

        // Bit 1 of the first octet indicates a locally administered (virtual/randomized) MAC.
        val firstByte = hex.substring(0, 2).toIntOrNull(16) ?: return null
        if ((firstByte and 0x02) != 0) return "Virtual / Randomized MAC"
        return null
    }

    private val OUI_MAP = mapOf(
        // Google / Nest WiFi
        "F4F5D8" to "Google", "546009" to "Google", "94EB2C" to "Google",
        "1C1B0D" to "Google", "3C5AB4" to "Google", "D86C63" to "Google",
        "48D6D5" to "Google", "E4F042" to "Google", "30FD38" to "Google",
        // Apple / AirPort
        "0017F2" to "Apple", "001CB3" to "Apple", "28CFE9" to "Apple",
        "3C0754" to "Apple", "705681" to "Apple", "A45E60" to "Apple",
        "F01898" to "Apple", "DC2B2A" to "Apple", "8866A5" to "Apple",
        // Ubiquiti (UniFi / AmpliFi)
        "0418D6" to "Ubiquiti", "18E829" to "Ubiquiti", "245A4C" to "Ubiquiti",
        "44D9E7" to "Ubiquiti", "68D79A" to "Ubiquiti", "7483C2" to "Ubiquiti",
        "788A20" to "Ubiquiti", "802AA8" to "Ubiquiti", "B4FBE4" to "Ubiquiti",
        "D021F9" to "Ubiquiti", "E063DA" to "Ubiquiti", "F09FC2" to "Ubiquiti",
        "FC4DD4" to "Ubiquiti", "AC8BA9" to "Ubiquiti", "70A741" to "Ubiquiti",
        // TP-Link / Deco / Omada
        "002719" to "TP-Link", "14CC20" to "TP-Link", "1C3BF3" to "TP-Link",
        "30B5C2" to "TP-Link", "50C7BF" to "TP-Link", "54AF97" to "TP-Link",
        "60E327" to "TP-Link", "74DA88" to "TP-Link", "98DA44" to "TP-Link",
        "A842A1" to "TP-Link", "B0BE76" to "TP-Link", "C006C3" to "TP-Link",
        "D807B6" to "TP-Link", "E894F6" to "TP-Link", "F4F26D" to "TP-Link",
        "10FEED" to "TP-Link", "2887BA" to "TP-Link", "3C52A1" to "TP-Link",
        // ASUS
        "00112F" to "ASUS", "049226" to "ASUS", "08606E" to "ASUS",
        "107B44" to "ASUS", "1C872C" to "ASUS", "2C56DC" to "ASUS",
        "305A3A" to "ASUS", "38D547" to "ASUS", "40B076" to "ASUS",
        "50465D" to "ASUS", "6045CB" to "ASUS", "74D02B" to "ASUS",
        "88D7F6" to "ASUS", "A85E45" to "ASUS", "B06EBF" to "ASUS",
        "D45D64" to "ASUS", "F02F74" to "ASUS", "FC3497" to "ASUS",
        // Netgear / Orbi
        "00146C" to "Netgear", "001E2A" to "Netgear", "0836C9" to "Netgear",
        "204E7F" to "Netgear", "28C68E" to "Netgear", "3498B5" to "Netgear",
        "4494FC" to "Netgear", "6CB0CE" to "Netgear", "841B5E" to "Netgear",
        "9C3DCF" to "Netgear", "A040A0" to "Netgear", "B07FB9" to "Netgear",
        "C03F0E" to "Netgear", "CC40D0" to "Netgear", "E0469A" to "Netgear",
        // Linksys / Belkin
        "0014BF" to "Linksys", "001A70" to "Linksys", "149182" to "Linksys",
        "20AA4B" to "Linksys", "302303" to "Linksys", "48F8B3" to "Linksys",
        "58EF68" to "Linksys", "687F74" to "Linksys", "C05627" to "Linksys",
        "C8D719" to "Linksys", "E89F80" to "Linksys",
        // Cisco / Meraki
        "00180A" to "Cisco Meraki", "0C8DDB" to "Cisco Meraki", "881544" to "Cisco Meraki",
        "AC17C8" to "Cisco Meraki", "E0553D" to "Cisco Meraki", "000C29" to "VMware",
        "001B54" to "Cisco", "0024C4" to "Cisco", "188B9D" to "Cisco",
        "34BDC8" to "Cisco", "58AC78" to "Cisco", "70CA9B" to "Cisco",
        "A46C2A" to "Cisco", "D46D50" to "Cisco", "F4CF E2".replace(" ", "") to "Cisco",
        // Aruba / HPE
        "000B86" to "Aruba", "186472" to "Aruba", "204C03" to "Aruba",
        "24DE C6".replace(" ", "") to "Aruba", "40E3D6" to "Aruba", "6CF37F" to "Aruba",
        "94B40F" to "Aruba", "AC A31E".replace(" ", "") to "Aruba", "D8C7C8" to "Aruba",
        // Amazon / eero
        "3052CB" to "eero", "40A2DB" to "eero", "649A63" to "eero",
        "78D294" to "eero", "9483C4" to "eero", "B4FB8B" to "eero",
        "F0272D" to "Amazon", "44650D" to "Amazon", "74C246" to "Amazon",
        // MikroTik
        "000C42" to "MikroTik", "18FD74" to "MikroTik", "2CC81B" to "MikroTik",
        "488F5A" to "MikroTik", "4C5E0C" to "MikroTik", "64D154" to "MikroTik",
        "744D28" to "MikroTik", "B869F4" to "MikroTik", "C4AD34" to "MikroTik",
        "CC2DE0" to "MikroTik", "D4CA6D" to "MikroTik", "DC2C6E" to "MikroTik",
        // Huawei / ZTE / Xiaomi / D-Link / Arris / Technicolor / Synology
        "001882" to "Huawei", "00259E" to "Huawei", "286ED4" to "Huawei",
        "4846FB" to "Huawei", "54A51B" to "Huawei", "70723C" to "Huawei",
        "88CF98" to "Huawei", "C8D15E" to "Huawei", "E0247F" to "Huawei",
        "001E73" to "ZTE", "2C957F" to "ZTE", "681AB2" to "ZTE", "F4B8A7" to "ZTE",
        "04CF8C" to "Xiaomi", "286C07" to "Xiaomi", "34CE00" to "Xiaomi",
        "640980" to "Xiaomi", "7811DC" to "Xiaomi", "9C99A0" to "Xiaomi",
        "001CF0" to "D-Link", "1C7EE5" to "D-Link", "28107B" to "D-Link",
        "340804" to "D-Link", "9094E4" to "D-Link", "B8A386" to "D-Link",
        "00159A" to "ARRIS", "203D66" to "ARRIS", "503955" to "ARRIS",
        "9050CA" to "ARRIS", "D404CD" to "ARRIS", "E8ED05" to "ARRIS",
        "001132" to "Synology", "9009D0" to "Synology",
        // Espressif / Raspberry Pi / Samsung / Intel
        "240AC4" to "Espressif", "30AEA4" to "Espressif", "A4CF12" to "Espressif",
        "B827EB" to "Raspberry Pi", "DC A632".replace(" ", "") to "Raspberry Pi",
        "E45F01" to "Raspberry Pi", "28CDC1" to "Raspberry Pi",
        "001632" to "Samsung", "38AA3C" to "Samsung", "8C7712" to "Samsung",
    )
}
