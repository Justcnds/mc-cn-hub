package com.cnhub.hot;

import com.cnhub.shell.CnHubHotEngine;
import net.minecraft.class_437;

public class HotEngineImpl implements CnHubHotEngine {
    @Override
    public void onHotLoaded() {
        HubUiHelper.reloadTexturesFromDisk();
    }

    @Override
    public class_437 createDashboardScreen(class_437 parent) {
        return new CnHubDashboardScreen(parent);
    }

    @Override
    public void onClientReloadTextures() {
        HubUiHelper.reloadTexturesFromDisk();
    }

    @Override
    public void shutdown() {
    }
}
