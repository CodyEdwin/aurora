package com.codyedwin.aurora.world;

/** Named regions of Vesper Frontier (surface of the planet Vesper). */
public enum Regions {
    DAWN_EXPANSE("Dawn Expanse", 120f, -150f, 130f,
            "Rolling alien grassland of teal and olive moss under the ringed giant Helios."),
    COBALT_FLATS("Cobalt Flats", -172f, -48f, 135f,
            "Terraced mineral basins and a glowing cobalt lake dotted with crystal outcrops."),
    HELIOS_OUTPOST("Helios Outpost", 0f, 22f, 95f,
            "Abandoned Vanguard colony: hab domes, comms tower, landing pad and the Aurora-7."),
    MERIDIAN_WRECK("Meridian Wreck", 118f, 178f, 120f,
            "A canyon grave for the freighter Meridian, its hull torn open across the rocks."),
    MONOLITH_BASIN("Monolith Basin", -120f, 182f, 120f,
            "An ancient ring of black monoliths humming with cyan light beneath the mesas.");

    public final String displayName;
    public final float centerX;
    public final float centerZ;
    public final float radius;
    public final String description;

    Regions(String displayName, float centerX, float centerZ, float radius, String description) {
        this.displayName = displayName;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.radius = radius;
        this.description = description;
    }

    /** Region whose centre is nearest to the given world position. */
    public static Regions nearest(float x, float z) {
        Regions best = HELIOS_OUTPOST;
        float bestD = Float.MAX_VALUE;
        for (Regions r : values()) {
            float d = (x - r.centerX) * (x - r.centerX) + (z - r.centerZ) * (z - r.centerZ);
            if (d < bestD) {
                bestD = d;
                best = r;
            }
        }
        return best;
    }
}
