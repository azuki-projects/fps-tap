package com.tap.fps.weapons;

public class AttachmentDef {
    public final String id;
    public final String name;
    public final String description;
    public final float recoilMult;
    public final float spreadMult;
    public final float adsZoomBonus;
    public final int magBonus;
    public final boolean hasOptic;
    public final boolean hasSuppressor;
    public final boolean hasGrip;

    public AttachmentDef(String id, String name, String description,
                         float recoilMult, float spreadMult, float adsZoomBonus, int magBonus,
                         boolean hasOptic, boolean hasSuppressor, boolean hasGrip) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.recoilMult = recoilMult;
        this.spreadMult = spreadMult;
        this.adsZoomBonus = adsZoomBonus;
        this.magBonus = magBonus;
        this.hasOptic = hasOptic;
        this.hasSuppressor = hasSuppressor;
        this.hasGrip = hasGrip;
    }
}
