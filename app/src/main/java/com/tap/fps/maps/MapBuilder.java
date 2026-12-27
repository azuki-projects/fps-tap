package com.tap.fps.maps;

import com.tap.fps.maps.MapData.MaterialType;
import com.tap.fps.maps.MapData.ShapeType;

public final class MapBuilder {
    private MapBuilder() {}

    public static MapData build(MapId id, LightingVariant overrideLighting) {
        LightingVariant light = overrideLighting != null ? overrideLighting : id.defaultLighting;
        MapData m;
        switch (id) {
            case INDUSTRIAL:
                m = buildIndustrial(light);
                break;
            case TROPICAL_OUTPOST:
                m = buildTropicalOutpost(light);
                break;
            case URBAN_DISTRICT:
                m = buildUrbanDistrict(light);
                break;
            case MOUNTAIN_BASE:
                m = buildMountainBase(light);
                break;
            case COASTAL_TOWN:
            default:
                m = buildCoastalTown(light);
                break;
        }
        buildNavGraph(m);
        return m;
    }

    private static void addPerimeterWalls(MapData m, MaterialType mat, float h, float r, float g, float b) {
        float hx = m.halfExtentX;
        float hz = m.halfExtentZ;
        m.addTintedBox(0, 0, -hz - 0.8f, hx * 2 + 3f, h, 1.6f, mat, true, false, r, g, b, 0.25f);
        m.addTintedBox(0, 0, hz + 0.8f, hx * 2 + 3f, h, 1.6f, mat, true, false, r, g, b, 0.25f);
        m.addTintedBox(-hx - 0.8f, 0, 0, 1.6f, h, hz * 2 + 3f, mat, true, false, r, g, b, 0.25f);
        m.addTintedBox(hx + 0.8f, 0, 0, 1.6f, h, hz * 2 + 3f, mat, true, false, r, g, b, 0.25f);
    }

    private static void addDefaultSpawnsAndObjectives(MapData m, float zDist) {
        m.alphaSpawns.add(new float[]{-6f, 0f, -zDist, 0f});
        m.alphaSpawns.add(new float[]{0f, 0f, -zDist, 0f});
        m.alphaSpawns.add(new float[]{6f, 0f, -zDist, 0f});
        m.alphaSpawns.add(new float[]{-12f, 0f, -zDist + 4f, 15f});
        m.alphaSpawns.add(new float[]{12f, 0f, -zDist + 4f, -15f});

        m.bravoSpawns.add(new float[]{6f, 0f, zDist, 180f});
        m.bravoSpawns.add(new float[]{0f, 0f, zDist, 180f});
        m.bravoSpawns.add(new float[]{-6f, 0f, zDist, 180f});
        m.bravoSpawns.add(new float[]{12f, 0f, zDist - 4f, 165f});
        m.bravoSpawns.add(new float[]{-12f, 0f, zDist - 4f, -165f});

        m.objectiveCoords.add(new float[]{-18f, 0f, -8f});
        m.objectiveCoords.add(new float[]{0f, 0f, 0f});
        m.objectiveCoords.add(new float[]{18f, 0f, 8f});

        m.escortWaypoints.add(new float[]{0f, 0f, -26f});
        m.escortWaypoints.add(new float[]{10f, 0f, -14f});
        m.escortWaypoints.add(new float[]{10f, 0f, 0f});
        m.escortWaypoints.add(new float[]{-10f, 0f, 12f});
        m.escortWaypoints.add(new float[]{0f, 0f, 26f});
    }

    private static MapData buildCoastalTown(LightingVariant light) {
        MapData m = new MapData(MapId.COASTAL_TOWN, light, 42f, 44f, MaterialType.SAND, 0.90f, 0.85f, 0.76f);
        addPerimeterWalls(m, MaterialType.STONE, 3.2f, 0.78f, 0.74f, 0.68f);

        // Coastal harbor sea outside east wall
        m.addTintedBox(58f, -0.45f, 0f, 34f, 0.4f, 110f, MaterialType.WATER, false, false, 0.35f, 0.75f, 0.95f, 0.12f);

        // Central cobblestone plaza
        m.addTintedBox(0f, 0f, 0f, 26f, 0.08f, 28f, MaterialType.STONE, false, false, 0.86f, 0.84f, 0.80f, 0.45f);
        // Fountain monument
        m.addCylinder(0f, 0f, 0f, 5.2f, 0.75f, MaterialType.STONE, true, 0.84f, 0.82f, 0.78f);
        m.addCylinder(0f, 0.75f, 0f, 1.4f, 2.4f, MaterialType.STONE, true, 0.80f, 0.78f, 0.74f);
        m.addCylinder(0f, 0.15f, 0f, 4.4f, 0.50f, MaterialType.WATER, false, 0.30f, 0.72f, 0.92f);

        // West villa with open interior and upper terrace
        m.addBox(-20f, 0f, -10f, 1.0f, 4.5f, 14f, MaterialType.BRICK, true, false);
        m.addBox(-11f, 0f, -14.5f, 1.0f, 4.5f, 5f, MaterialType.BRICK, true, false);
        m.addBox(-11f, 0f, -4.5f, 1.0f, 4.5f, 4f, MaterialType.BRICK, true, false);
        m.addBox(-15.5f, 0f, -16.5f, 9f, 4.5f, 1.0f, MaterialType.BRICK, true, false);
        m.addBox(-15.5f, 3.6f, -10f, 10f, 0.45f, 14f, MaterialType.CONCRETE, true, false);
        m.addRamp(-15.5f, 0f, -0.5f, 3.6f, 3.6f, 6.0f, ShapeType.RAMP_NEG_Z, MaterialType.WOOD);

        // East villa & lighthouse landmark
        m.addBox(18f, 0f, 12f, 1.0f, 4.2f, 13f, MaterialType.STONE, true, false);
        m.addBox(13.5f, 0f, 18f, 9f, 4.2f, 1.0f, MaterialType.STONE, true, false);
        m.addBox(13.5f, 3.4f, 12f, 9.5f, 0.45f, 12f, MaterialType.CONCRETE, true, false);
        m.addRamp(13.5f, 0f, 3.5f, 3.4f, 3.4f, 5.5f, ShapeType.RAMP_POS_Z, MaterialType.WOOD);
        // Lighthouse tower on harbor edge
        m.addCylinder(34f, 0f, -24f, 5.5f, 14f, MaterialType.CONCRETE, true, 0.94f, 0.92f, 0.88f);
        m.addCylinder(34f, 14f, -24f, 6.2f, 1.8f, MaterialType.BRICK, false, 0.85f, 0.28f, 0.24f);
        m.addDome(34f, 15.8f, -24f, 5.2f, 2.8f, MaterialType.METAL, false, 0.35f, 0.38f, 0.42f);

        // Tactical low cover crates & sandbag walls
        m.addBox(-6f, 0f, -15f, 4.2f, 1.1f, 1.1f, MaterialType.STONE, true, true);
        m.addBox(7f, 0f, -13f, 2.2f, 1.2f, 2.2f, MaterialType.CRATE, true, true);
        m.addBox(8f, 0f, -10.8f, 1.6f, 1.0f, 1.6f, MaterialType.CRATE, true, true);
        m.addBox(-8f, 0f, 13f, 4.2f, 1.1f, 1.1f, MaterialType.STONE, true, true);
        m.addBox(5f, 0f, 15f, 2.4f, 1.2f, 1.8f, MaterialType.WOOD, true, true);
        m.addBox(-19f, 0f, 16f, 6f, 1.2f, 1.4f, MaterialType.STONE, true, true);
        m.addBox(24f, 0f, -10f, 2.4f, 1.3f, 4.8f, MaterialType.CRATE, true, true);
        m.addBox(-26f, 0f, 6f, 6f, 4.0f, 6f, MaterialType.STONE, true, false);
        m.addBox(28f, 0f, 24f, 8f, 4.5f, 7f, MaterialType.BRICK, true, false);

        // Coastal palms & streetlamps
        m.addTree(-28f, -24f, 1.15f, false);
        m.addTree(26f, -30f, 1.05f, false);
        m.addTree(-30f, 22f, 1.2f, false);
        m.addTree(14f, -24f, 0.95f, false);
        m.addLightPost(-9f, -6f, 1.0f, 0.85f, 0.55f);
        m.addLightPost(9f, 6f, 1.0f, 0.85f, 0.55f);
        m.addLightPost(-22f, 2f, 1.0f, 0.85f, 0.55f);
        m.addLightPost(22f, -2f, 1.0f, 0.85f, 0.55f);

        addDefaultSpawnsAndObjectives(m, 33f);
        return m;
    }

    private static MapData buildIndustrial(LightingVariant light) {
        MapData m = new MapData(MapId.INDUSTRIAL, light, 44f, 44f, MaterialType.ASPHALT, 0.80f, 0.80f, 0.82f);
        addPerimeterWalls(m, MaterialType.CONCRETE, 4.5f, 0.65f, 0.68f, 0.72f);

        // Central raised gantry platform with two ramps
        m.addBox(0f, 0f, 0f, 14f, 3.0f, 6f, MaterialType.METAL, true, false);
        m.addRamp(-10.5f, 0f, 0f, 7f, 3.0f, 4.2f, ShapeType.RAMP_POS_X, MaterialType.METAL);
        m.addRamp(10.5f, 0f, 0f, 7f, 3.0f, 4.2f, ShapeType.RAMP_NEG_X, MaterialType.METAL);

        // Shipping containers creating crisp flanking lanes
        m.addTintedBox(-18f, 0f, -14f, 3.2f, 2.8f, 7.2f, MaterialType.RUST, true, false, 0.86f, 0.42f, 0.30f, 0.45f);
        m.addTintedBox(-12f, 0f, -18f, 7.2f, 2.8f, 3.2f, MaterialType.METAL, true, false, 0.30f, 0.52f, 0.74f, 0.45f);
        m.addTintedBox(18f, 0f, 14f, 3.2f, 2.8f, 7.2f, MaterialType.METAL, true, false, 0.28f, 0.60f, 0.50f, 0.45f);
        m.addTintedBox(12f, 0f, 18f, 7.2f, 2.8f, 3.2f, MaterialType.RUST, true, false, 0.84f, 0.58f, 0.24f, 0.45f);
        m.addTintedBox(18f, 0f, -12f, 3.2f, 2.8f, 7.2f, MaterialType.METAL, true, false, 0.45f, 0.52f, 0.58f, 0.45f);
        m.addTintedBox(-18f, 0f, 12f, 3.2f, 2.8f, 7.2f, MaterialType.RUST, true, false, 0.78f, 0.36f, 0.28f, 0.45f);

        // Cooling silos
        m.addCylinder(-30f, 0f, -26f, 8.5f, 13f, MaterialType.CONCRETE, true, 0.78f, 0.78f, 0.80f);
        m.addCylinder(30f, 0f, 26f, 8.5f, 13f, MaterialType.CONCRETE, true, 0.78f, 0.78f, 0.80f);
        m.addCylinder(30f, 0f, -24f, 6.0f, 9.5f, MaterialType.METAL, true, 0.62f, 0.66f, 0.70f);
        m.addCylinder(-30f, 0f, 24f, 6.0f, 9.5f, MaterialType.METAL, true, 0.62f, 0.66f, 0.70f);

        // Warehouse hall pillars & catwalk roof
        m.addBox(-24f, 0f, 0f, 10f, 5.5f, 10f, MaterialType.CONCRETE, true, false);
        m.addBox(24f, 0f, 0f, 10f, 5.5f, 10f, MaterialType.CONCRETE, true, false);

        // Forklift/crate cover
        m.addBox(0f, 0f, -16f, 4.5f, 1.2f, 1.4f, MaterialType.CRATE, true, true);
        m.addBox(0f, 0f, 16f, 4.5f, 1.2f, 1.4f, MaterialType.CRATE, true, true);
        m.addBox(-8f, 0f, -8f, 2.0f, 1.15f, 2.0f, MaterialType.CRATE, true, true);
        m.addBox(8f, 0f, 8f, 2.0f, 1.15f, 2.0f, MaterialType.CRATE, true, true);
        m.addBox(-14f, 0f, 26f, 6f, 1.3f, 1.5f, MaterialType.CONCRETE, true, true);
        m.addBox(14f, 0f, -26f, 6f, 1.3f, 1.5f, MaterialType.CONCRETE, true, true);

        m.addLightPost(-12f, -10f, 1.0f, 0.78f, 0.42f);
        m.addLightPost(12f, 10f, 1.0f, 0.78f, 0.42f);
        m.addLightPost(0f, 22f, 0.9f, 0.9f, 1.0f);
        m.addLightPost(0f, -22f, 0.9f, 0.9f, 1.0f);

        addDefaultSpawnsAndObjectives(m, 34f);
        return m;
    }

    private static MapData buildTropicalOutpost(LightingVariant light) {
        MapData m = new MapData(MapId.TROPICAL_OUTPOST, light, 42f, 42f, MaterialType.GRASS, 0.68f, 0.85f, 0.60f);
        addPerimeterWalls(m, MaterialType.CONCRETE, 3.0f, 0.62f, 0.68f, 0.62f);

        // Helipad central deck
        m.addCylinder(0f, 0f, 0f, 14f, 0.25f, MaterialType.CONCRETE, false, 0.72f, 0.75f, 0.72f);
        m.addCylinder(0f, 0.05f, 0f, 9f, 0.24f, MaterialType.ASPHALT, false, 0.42f, 0.46f, 0.48f);

        // Elevated lab pods with ramps
        m.addBox(-17f, 0f, -12f, 10f, 3.0f, 8f, MaterialType.CONCRETE, true, false);
        m.addBox(-17f, 3.0f, -12f, 8f, 3.2f, 6f, MaterialType.GLASS, true, false);
        m.addRamp(-10.5f, 0f, -12f, 5f, 3.0f, 3.5f, ShapeType.RAMP_NEG_X, MaterialType.METAL);

        m.addBox(17f, 0f, 12f, 10f, 3.0f, 8f, MaterialType.CONCRETE, true, false);
        m.addBox(17f, 3.0f, 12f, 8f, 3.2f, 6f, MaterialType.GLASS, true, false);
        m.addRamp(10.5f, 0f, 12f, 5f, 3.0f, 3.5f, ShapeType.RAMP_POS_X, MaterialType.METAL);

        // Concrete bunkers & solar arrays
        m.addBox(16f, 0f, -16f, 8f, 2.8f, 1.5f, MaterialType.CONCRETE, true, false);
        m.addBox(-16f, 0f, 16f, 8f, 2.8f, 1.5f, MaterialType.CONCRETE, true, false);
        m.addBox(-6f, 0f, 10f, 3.8f, 1.2f, 1.2f, MaterialType.CRATE, true, true);
        m.addBox(6f, 0f, -10f, 3.8f, 1.2f, 1.2f, MaterialType.CRATE, true, true);
        m.addBox(-24f, 0f, 0f, 4f, 1.3f, 7f, MaterialType.WOOD, true, true);
        m.addBox(24f, 0f, 0f, 4f, 1.3f, 7f, MaterialType.WOOD, true, true);

        // Lush canopy trees framing sightlines
        float[][] trees = {
                {-28f, -26f}, {-12f, -28f}, {12f, -28f}, {28f, -26f},
                {-28f, 26f}, {-12f, 28f}, {12f, 28f}, {28f, 26f},
                {-32f, -4f}, {32f, 4f}, {-4f, -18f}, {4f, 18f}
        };
        for (int i = 0; i < trees.length; i++) {
            m.addTree(trees[i][0], trees[i][1], 1.1f + (i % 3) * 0.18f, i % 2 == 0);
        }

        m.addLightPost(-9f, -6f, 0.72f, 1.0f, 0.85f);
        m.addLightPost(9f, 6f, 0.72f, 1.0f, 0.85f);

        addDefaultSpawnsAndObjectives(m, 33f);
        return m;
    }

    private static MapData buildUrbanDistrict(LightingVariant light) {
        MapData m = new MapData(MapId.URBAN_DISTRICT, light, 44f, 46f, MaterialType.ASPHALT, 0.65f, 0.68f, 0.74f);
        addPerimeterWalls(m, MaterialType.BRICK, 5.2f, 0.56f, 0.58f, 0.64f);

        // Sidewalk plaza center
        m.addTintedBox(0f, 0f, 0f, 22f, 0.12f, 22f, MaterialType.CONCRETE, false, false, 0.76f, 0.78f, 0.82f, 0.45f);
        // Glass office towers flanking the plaza
        m.addBox(-24f, 0f, -18f, 14f, 14f, 12f, MaterialType.GLASS, true, false);
        m.addBox(24f, 0f, -18f, 14f, 12f, 12f, MaterialType.CONCRETE, true, false);
        m.addBox(-24f, 0f, 18f, 14f, 11f, 12f, MaterialType.CONCRETE, true, false);
        m.addBox(24f, 0f, 18f, 14f, 15f, 12f, MaterialType.GLASS, true, false);

        // Elevated skybridge / planter platform
        m.addBox(0f, 0f, -2f, 10f, 2.2f, 10f, MaterialType.CONCRETE, true, false);
        m.addRamp(-7.5f, 0f, -2f, 5f, 2.2f, 4.0f, ShapeType.RAMP_POS_X, MaterialType.CONCRETE);
        m.addRamp(7.5f, 0f, -2f, 5f, 2.2f, 4.0f, ShapeType.RAMP_NEG_X, MaterialType.CONCRETE);
        m.addBox(0f, 2.2f, -2f, 3.2f, 1.1f, 3.2f, MaterialType.STONE, true, true);

        // Road jersey barriers & abandoned vehicles (blocky sleek cover silhouettes)
        m.addTintedBox(-10f, 0f, -22f, 5.2f, 1.15f, 1.0f, MaterialType.CONCRETE, true, true, 0.85f, 0.85f, 0.82f, 0.6f);
        m.addTintedBox(10f, 0f, 22f, 5.2f, 1.15f, 1.0f, MaterialType.CONCRETE, true, true, 0.85f, 0.85f, 0.82f, 0.6f);
        m.addTintedBox(10f, 0f, -14f, 4.6f, 1.55f, 2.1f, MaterialType.METAL, true, true, 0.25f, 0.45f, 0.68f, 0.5f);
        m.addTintedBox(-10f, 0f, 14f, 4.6f, 1.55f, 2.1f, MaterialType.METAL, true, true, 0.72f, 0.26f, 0.28f, 0.5f);
        m.addBox(-24f, 0f, 0f, 3.5f, 1.3f, 8f, MaterialType.CONCRETE, true, true);
        m.addBox(24f, 0f, 0f, 3.5f, 1.3f, 8f, MaterialType.CONCRETE, true, true);

        // Bright night-city streetlamps
        m.addLightPost(-12f, -8f, 0.45f, 0.86f, 1.0f);
        m.addLightPost(12f, -8f, 1.0f, 0.72f, 0.35f);
        m.addLightPost(-12f, 8f, 1.0f, 0.72f, 0.35f);
        m.addLightPost(12f, 8f, 0.45f, 0.86f, 1.0f);
        m.addLightPost(0f, -26f, 0.45f, 0.86f, 1.0f);
        m.addLightPost(0f, 26f, 0.45f, 0.86f, 1.0f);

        addDefaultSpawnsAndObjectives(m, 35f);
        return m;
    }

    private static MapData buildMountainBase(LightingVariant light) {
        MapData m = new MapData(MapId.MOUNTAIN_BASE, light, 44f, 44f, MaterialType.SNOW, 0.94f, 0.96f, 1.0f);
        addPerimeterWalls(m, MaterialType.STONE, 4.8f, 0.65f, 0.70f, 0.76f);

        // Central relay bunker with roof deck
        m.addBox(0f, 0f, 0f, 14f, 3.4f, 12f, MaterialType.CONCRETE, true, false);
        m.addRamp(0f, 0f, -9.0f, 4.6f, 3.4f, 6.0f, ShapeType.RAMP_POS_Z, MaterialType.METAL);
        m.addRamp(0f, 0f, 9.0f, 4.6f, 3.4f, 6.0f, ShapeType.RAMP_NEG_Z, MaterialType.METAL);
        // Radar dish landmark
        m.addCylinder(0f, 3.4f, 0f, 2.2f, 4.2f, MaterialType.METAL, true, 0.70f, 0.74f, 0.78f);
        m.addDome(0f, 7.2f, 0f, 6.4f, 3.0f, MaterialType.SNOW, false, 0.96f, 0.96f, 0.98f);

        // Comms outpost domes on flanks
        m.addDome(-24f, 0f, -18f, 10f, 6.5f, MaterialType.SNOW, true, 0.90f, 0.92f, 0.95f);
        m.addDome(24f, 0f, 18f, 10f, 6.5f, MaterialType.SNOW, true, 0.90f, 0.92f, 0.95f);

        // Alpine rock ridges & cover walls
        m.addBox(-16f, 0f, 10f, 6f, 2.6f, 2.6f, MaterialType.STONE, true, false);
        m.addBox(16f, 0f, -10f, 6f, 2.6f, 2.6f, MaterialType.STONE, true, false);
        m.addBox(-18f, 0f, -4f, 4.2f, 1.25f, 1.4f, MaterialType.CRATE, true, true);
        m.addBox(18f, 0f, 4f, 4.2f, 1.25f, 1.4f, MaterialType.CRATE, true, true);
        m.addBox(-9f, 0f, -18f, 4.8f, 1.2f, 1.2f, MaterialType.CONCRETE, true, true);
        m.addBox(9f, 0f, 18f, 4.8f, 1.2f, 1.2f, MaterialType.CONCRETE, true, true);

        // Snow pines
        m.addTree(-30f, 0f, 1.25f, true);
        m.addTree(-28f, 18f, 1.15f, true);
        m.addTree(30f, 0f, 1.2f, true);
        m.addTree(28f, -18f, 1.1f, true);
        m.addTree(-14f, -30f, 1.3f, true);
        m.addTree(14f, 30f, 1.25f, true);

        m.addLightPost(-10f, -10f, 0.65f, 0.88f, 1.0f);
        m.addLightPost(10f, 10f, 0.65f, 0.88f, 1.0f);
        m.addLightPost(-10f, 10f, 1.0f, 0.72f, 0.35f);
        m.addLightPost(10f, -10f, 1.0f, 0.72f, 0.35f);

        addDefaultSpawnsAndObjectives(m, 34f);
        return m;
    }

    private static void buildNavGraph(MapData m) {
        // 7x7 grid of valid navigable waypoints connected with line-of-sight pruning
        int cols = 7;
        int rows = 7;
        float spanX = m.halfExtentX - 6f;
        float spanZ = m.halfExtentZ - 6f;
        int[][] ids = new int[cols][rows];
        for (int ix = 0; ix < cols; ix++) {
            for (int iz = 0; iz < rows; iz++) {
                ids[ix][iz] = -1;
                float wx = -spanX + (2f * spanX * ix) / (cols - 1);
                float wz = -spanZ + (2f * spanZ * iz) / (rows - 1);
                float gy = m.sampleGroundHeight(wx, wz, 0.5f);
                if (gy > 4.2f) continue;
                int id = m.navNodes.size();
                m.navNodes.add(new MapData.NavNode(id, wx, gy, wz));
                ids[ix][iz] = id;
            }
        }
        int[][] dirs = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
        for (int ix = 0; ix < cols; ix++) {
            for (int iz = 0; iz < rows; iz++) {
                int a = ids[ix][iz];
                if (a < 0) continue;
                MapData.NavNode na = m.navNodes.get(a);
                for (int[] d : dirs) {
                    int nx = ix + d[0];
                    int nz = iz + d[1];
                    if (nx < 0 || nx >= cols || nz < 0 || nz >= rows) continue;
                    int b = ids[nx][nz];
                    if (b < 0) continue;
                    MapData.NavNode nb = m.navNodes.get(b);
                    if (m.hasLineOfSight(na.x, na.y + 1.0f, na.z, nb.x, nb.y + 1.0f, nb.z)) {
                        na.neighbors.add(b);
                    }
                }
            }
        }
    }
}
