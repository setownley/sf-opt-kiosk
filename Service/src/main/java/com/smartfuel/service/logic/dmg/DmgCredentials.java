package com.smartfuel.service.logic.dmg;

/**
 * Value object holding DMG Fusion credentials and environment.
 */
public class DmgCredentials {
    public final String saleId;
    public final String poiId;
    public final String kek;
    public final boolean useTestEnvironment;

    public DmgCredentials(String saleId, String poiId, String kek, boolean useTestEnvironment) {
        this.saleId = saleId;
        this.poiId = poiId;
        this.kek = kek;
        this.useTestEnvironment = useTestEnvironment;
    }
}

