package com.sloptractor.aifeed.logic

/**
 * Names database versions after stars and constellations. The name follows from the version number,
 * so names must keep their place: only ever add new ones at the end.
 */
object DatabaseNames {

    private val NAMES = listOf(
        "Sirius", "Orion", "Vega", "Lyra", "Polaris", "Cassiopeia", "Rigel", "Andromeda",
        "Altair", "Aquila", "Antares", "Scorpius", "Deneb", "Cygnus", "Arcturus", "Boötes",
        "Capella", "Auriga", "Spica", "Virgo", "Aldebaran", "Taurus", "Regulus", "Leo",
        "Betelgeuse", "Perseus", "Canopus", "Carina", "Procyon", "Pegasus", "Fomalhaut", "Phoenix",
        "Castor", "Gemini", "Pollux", "Draco", "Bellatrix", "Hydra", "Mizar", "Centaurus",
        "Achernar", "Eridanus", "Alcor", "Hercules", "Mira", "Cetus", "Algol", "Corvus",
        "Shaula", "Sagittarius", "Alphard", "Aquarius", "Hadar", "Delphinus", "Electra", "Lynx",
        "Maia", "Vela", "Atria", "Pavo",
    )

    /** "Sirius" for version 1. After the last name the list starts again with "Sirius 2". */
    fun nameOf(version: Int): String {
        require(version > 0)
        val name = NAMES[(version - 1) % NAMES.size]
        val round = (version - 1) / NAMES.size + 1
        return if (round == 1) name else "$name $round"
    }
}
