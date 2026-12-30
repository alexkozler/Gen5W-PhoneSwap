package com.hkmc;

import com.gen5w.phoneswap.FakeCar;

public class Feature {
    public static boolean hasFeature(String name) { return FakeCar.on("features"); }
}
