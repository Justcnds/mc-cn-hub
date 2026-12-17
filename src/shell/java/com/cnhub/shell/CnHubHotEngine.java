package com.cnhub.shell;

import net.minecraft.class_437;

public interface CnHubHotEngine {
    void onHotLoaded();
    class_437 createDashboardScreen(class_437 parent);
    void onClientReloadTextures();
    void shutdown();
}
