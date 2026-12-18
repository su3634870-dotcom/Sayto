package com.sayto.gtastudio.engine.world

enum class WorldPaletteCategory(val enLabel: String, val arLabel: String) {
    ALL("All", "الكل"),
    STREET_LIGHTS("Street Lights", "أعمدة الإنارة"),
    BUILDINGS("Buildings", "المباني"),
    WALLS_FENCES("Walls & Fences", "الجدران والأسوار"),
    TREES_NATURE("Trees & Nature", "الأشجار والطبيعة"),
    SIGNS_BILLBOARDS("Signs & Billboards", "اللافتات والإعلانات"),
    ROAD_BARRIERS("Road Props & Cones", "حواجز الطرق"),
    POLICE_PROPS("Police Guard Props", "حواجز ونقاط الشرطة"),
    PARKED_CARS("Parked Vehicles (IPL cars)", "المركبات المتوقفة"),
    PED_DEFINITIONS("Ped & Officer IDs (IDE peds)", "تعريفات الشخصيات والشرطة")
}

data class WorldPaletteItem(
    val id: Int,
    val modelName: String,
    val displayLabel: String,
    val category: WorldPaletteCategory,
    val sourceTag: String = "Stock SA IDE"
)

data class SavedWorldLocation(
    val id: Long = System.currentTimeMillis(),
    val label: String,
    val regionName: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class SanAndreasLandmark(
    val label: String,
    val region: String,
    val x: Float,
    val y: Float,
    val z: Float
)

object WorldObjectCatalog {

    val landmarks: List<SanAndreasLandmark> = listOf(
        SanAndreasLandmark("Grove Street Cul-de-Sac", "Los Santos", 2495.2f, -1686.8f, 13.5f),
        SanAndreasLandmark("Pershing Square (LSPD)", "Los Santos", 1544.0f, -1675.5f, 13.6f),
        SanAndreasLandmark("Santa Maria Beach Pier", "Los Santos", 369.5f, -2062.0f, 7.8f),
        SanAndreasLandmark("Queens / SFPD Plaza", "San Fierro", -1605.5f, 712.0f, 13.9f),
        SanAndreasLandmark("The Strip / Roca Escalante", "Las Venturas", 2168.0f, 1682.0f, 10.8f),
        SanAndreasLandmark("Mount Chiliad Summit", "Whetstone", -2320.0f, -1635.0f, 483.7f),
        SanAndreasLandmark("Area 69 Restricted Zone", "Bone County", 212.0f, 1865.0f, 13.1f)
    )

    val builtInPalette: List<WorldPaletteItem> = listOf(
        // Street lights & lamps
        WorldPaletteItem(1226, "lamppost3", "Street Lamp Post 3", WorldPaletteCategory.STREET_LIGHTS),
        WorldPaletteItem(1232, "Streetlamp1", "Tall Highway Streetlamp", WorldPaletteCategory.STREET_LIGHTS),
        WorldPaletteItem(1290, "lamppost2", "Double Street Lamp Post", WorldPaletteCategory.STREET_LIGHTS),
        WorldPaletteItem(1297, "lamppost1", "Classic City Lamp Post", WorldPaletteCategory.STREET_LIGHTS),
        // Road props & police guard barriers
        WorldPaletteItem(1238, "trafficcone", "Orange Traffic Cone", WorldPaletteCategory.ROAD_BARRIERS),
        WorldPaletteItem(1459, "barrier1", "Roadwork Wood Barrier", WorldPaletteCategory.ROAD_BARRIERS),
        WorldPaletteItem(1424, "DYN_BARRIER", "Concrete Highway Barrier", WorldPaletteCategory.ROAD_BARRIERS),
        WorldPaletteItem(978, "roadbarrier3", "Heavy Roadblock Barrier", WorldPaletteCategory.POLICE_PROPS),
        WorldPaletteItem(968, "barrierturn", "Security Gate Arm", WorldPaletteCategory.POLICE_PROPS),
        WorldPaletteItem(966, "bar_gatebox01", "Police Guard Booth", WorldPaletteCategory.POLICE_PROPS),
        // Walls & fences
        WorldPaletteItem(1411, "DYN_MESH_1", "Chainlink Security Fence", WorldPaletteCategory.WALLS_FENCES),
        WorldPaletteItem(1419, "DYN_WOOD_1", "Suburban Wood Fence", WorldPaletteCategory.WALLS_FENCES),
        WorldPaletteItem(987, "elecfence_BAR", "Industrial Perimeter Fence", WorldPaletteCategory.WALLS_FENCES),
        // Trees & nature
        WorldPaletteItem(620, "veg_palm04", "Los Santos Palm Tree", WorldPaletteCategory.TREES_NATURE),
        WorldPaletteItem(616, "veg_tree3", "Urban Oak Tree", WorldPaletteCategory.TREES_NATURE),
        WorldPaletteItem(657, "sjmpalm", "LV Boulevard Palm", WorldPaletteCategory.TREES_NATURE),
        // Signs & billboards
        WorldPaletteItem(1231, "Streetlamp2", "Avenue Light Signpost", WorldPaletteCategory.SIGNS_BILLBOARDS),
        WorldPaletteItem(4729, "billbrd01_LAN", "Downtown Billboard Frame", WorldPaletteCategory.SIGNS_BILLBOARDS),
        WorldPaletteItem(1344, "CJ_BINBAG", "Street Corner Prop Bin", WorldPaletteCategory.SIGNS_BILLBOARDS),
        // Buildings / containers
        WorldPaletteItem(2935, "kmb_container_yel", "Dockyard Freight Container", WorldPaletteCategory.BUILDINGS),
        WorldPaletteItem(3279, "a51_radar_tower", "Compound Watchtower", WorldPaletteCategory.BUILDINGS),
        WorldPaletteItem(3620, "lasground_sfs", "Small Hangar Pad", WorldPaletteCategory.BUILDINGS),
        // Parked cars (for IPL cars section)
        WorldPaletteItem(596, "copcarla", "LSPD Patrol Cruiser (#596)", WorldPaletteCategory.PARKED_CARS),
        WorldPaletteItem(597, "copcarsf", "SFPD Patrol Cruiser (#597)", WorldPaletteCategory.PARKED_CARS),
        WorldPaletteItem(598, "copcarvg", "LVPD Patrol Cruiser (#598)", WorldPaletteCategory.PARKED_CARS),
        WorldPaletteItem(523, "copbike", "Police HPV1000 Bike (#523)", WorldPaletteCategory.PARKED_CARS),
        WorldPaletteItem(411, "infernus", "Infernus Sports Car (#411)", WorldPaletteCategory.PARKED_CARS),
        WorldPaletteItem(427, "enforcer", "SWAT Enforcer Van (#427)", WorldPaletteCategory.PARKED_CARS),
        // Ped & Police definitions (for inspection / SCM reference note)
        WorldPaletteItem(280, "lapd1", "LSPD Officer (#280)", WorldPaletteCategory.PED_DEFINITIONS),
        WorldPaletteItem(281, "sfpd1", "SFPD Officer (#281)", WorldPaletteCategory.PED_DEFINITIONS),
        WorldPaletteItem(282, "lvpd1", "LVPD Officer (#282)", WorldPaletteCategory.PED_DEFINITIONS),
        WorldPaletteItem(285, "swat", "SWAT Tactical Unit (#285)", WorldPaletteCategory.PED_DEFINITIONS),
        WorldPaletteItem(286, "fbi", "FBI Special Agent (#286)", WorldPaletteCategory.PED_DEFINITIONS),
        WorldPaletteItem(287, "army", "National Guard Soldier (#287)", WorldPaletteCategory.PED_DEFINITIONS)
    )

    fun detectRegionName(x: Float, y: Float): String = when {
        x > 120f && y < -450f -> "Los Santos"
        x < -900f && y > -450f && y < 1600f -> "San Fierro"
        x > 850f && y > 600f -> "Las Venturas"
        x < -900f && y <= -450f -> "Whetstone / Flint"
        x in -900f..850f && y > 600f -> if (x < -150f) "Tierra Robada" else "Bone County"
        else -> "Red County"
    }
}
