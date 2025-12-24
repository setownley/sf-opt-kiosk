package com.smartfuel.service.logic.dmg;

import au.com.dmg.fusion.client.FusionClient;

/**
 * Factory to construct a FusionClient with settings.
 */
public class DmgFusionClientFactory {
    public static FusionClient create(DmgCredentials creds) {
        FusionClient client = new FusionClient(creds.useTestEnvironment);
        client.setSettings(creds.saleId, creds.poiId, creds.kek);
        return client;
    }
}

