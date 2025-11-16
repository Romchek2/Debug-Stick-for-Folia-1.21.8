package org.klev1er.debugStick.utils;

public class FoliaChecker {
//    public static DebugStick plugin;
    private static Boolean folia = null;

    public static boolean isFolia() {
        if (folia == null) {
            try {
                Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
                folia = true;
            } catch (ClassNotFoundException e) {
                folia = false;
            }
        }
        return folia;
    }
//
//    public static boolean isPaper() {
//        try {
//            Class.forName("com.destroystokyo.paper.PaperConfig");
//            return true;
//        } catch (ClassNotFoundException e) {
//            return false;
//        }
//    }
}
