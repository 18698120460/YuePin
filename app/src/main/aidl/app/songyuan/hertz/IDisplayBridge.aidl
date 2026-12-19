package app.songyuan.hertz;
interface IDisplayBridge {
    void destroy() = 16777114;
    String[] snapshot() = 1;
    int[] panelRates() = 22;
    String sceneState() = 8;
    String[] appPolicies() = 11;
    String switchingState() = 12;
    boolean nativeActive() = 15;
    String exactState() = 18;
    String applyRate(int hz, in String[] baseline, boolean managed, int mode, boolean ownsVideo,
                     String pluginBase, int previousPlugin, String previous, String desired,
                     boolean fixed, String switchBase, boolean ownsSwitch,
                     String fallbackBase, boolean ownsFallback, String exactOld, String exactNext,
                     boolean transitions) = 21;
    String restore(in String[] baseline, String pluginBase, int previousPlugin, int pendingPlugin,
                   String previous, String pending, String switchBase, String fallbackBase,
                   String exactOld, String exactPending) = 20;
    int readPanel() = 4;
}
