package org.sharkk2.sengine.core;

import java.util.HashMap;
import java.util.Map;

public class Profiler {
    private static final Map<String, Float> profilesTimings = new HashMap<>();
    private static final Map<String, Long> onGoingTimings = new HashMap<>();

    public static void beginProfiling(String signature) {
        if (onGoingTimings.containsKey(signature)) return;
        onGoingTimings.put(signature, System.nanoTime());
    }

    /**Returns elapsed CPU time since the beginning of the last profiling in milliseconds*/
    public static float endProfiling(String signature, boolean storeResult) {
        if (!onGoingTimings.containsKey(signature)) return -1;
        float timing = (System.nanoTime() - onGoingTimings.get(signature)) / 1_000_000f;
        if (storeResult) profilesTimings.put(signature, timing);
        onGoingTimings.remove(signature);
        return timing;
    }

    /**Returns elapsed CPU time since the beginning of the last profiling in milliseconds*/
    public static float endProfiling(String signature) {return endProfiling(signature, true);}
    /**Returns elapsed CPU time since the beginning of the last profiling in milliseconds*/
    public static float getProfileTiming(String signature) {return profilesTimings.get(signature);}
    public static Map<String, Float> getProfiles() {return new HashMap<>(profilesTimings);}
    public static int getProfileCount() {return profilesTimings.size();}

    public static void stopAll() {onGoingTimings.clear();}
    public static void clearResults() {profilesTimings.clear();}
}
