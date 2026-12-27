package com.tap.fps.maps;

public enum MapId {
    COASTAL_TOWN("Harbor Ruins", "Abandoned coastal town with lighthouse & stone villas", LightingVariant.DAYLIGHT),
    INDUSTRIAL("Foundry Sector", "Industrial warehouses, gantry catwalks & cooling silos", LightingVariant.SUNSET),
    TROPICAL_OUTPOST("Canopy Research", "Elevated tropical lab pods, palms & solar array", LightingVariant.FOG),
    URBAN_DISTRICT("Mercer Plaza", "Dense urban district with office towers & central plaza", LightingVariant.NIGHT),
    MOUNTAIN_BASE("Apex Relay", "Snowy mountain comms base with radar dishes & bunkers", LightingVariant.STORM);

    public final String displayName;
    public final String description;
    public final LightingVariant defaultLighting;

    MapId(String displayName, String description, LightingVariant defaultLighting) {
        this.displayName = displayName;
        this.description = description;
        this.defaultLighting = defaultLighting;
    }

    public static MapId fromOrdinalSafe(int idx) {
        MapId[] vals = values();
        if (idx < 0 || idx >= vals.length) return COASTAL_TOWN;
        return vals[idx];
    }
}
