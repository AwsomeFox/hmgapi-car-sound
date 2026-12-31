package com.hkmc.media;

import java.util.HashMap;
import java.util.Map;

/** which volume groups go together: here, three sources (3, 4, 34), and navigation (6) apart */
public final class MicomAudioManagerConstant {
    public static final Map<Integer, Integer> VolumeGroupTable = new HashMap<Integer, Integer>();

    static {
        VolumeGroupTable.put(3, 0);
        VolumeGroupTable.put(4, 0);
        VolumeGroupTable.put(34, 0);
        VolumeGroupTable.put(6, 5);
    }
}
