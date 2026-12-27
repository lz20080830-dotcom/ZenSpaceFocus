package com.zenspace.focus.shizuku;

interface IZenShellService {
    void destroy() = 16777114;
    boolean setStatusBarDisabled(boolean disabled) = 1;
    boolean collapseStatusBar() = 2;
    boolean forceStopPackage(String packageName) = 3;
    boolean restartAccessibilityService(String packageName, String serviceClassName) = 4;
}
