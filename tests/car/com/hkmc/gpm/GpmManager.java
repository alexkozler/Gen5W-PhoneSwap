package com.hkmc.gpm;

import android.content.Context;

import com.gen5w.phoneswap.FakeCar;

/** Reports from a thread of its own, as a binder call would. */
public class GpmManager {
    private static volatile GpmListener listener;

    public GpmManager(Context context) {}

    public static void fire() {
        GpmListener to = listener;
        if (to != null) new Thread(() -> to.onConnectStatus(FakeCar.on("aa") ? 6 : 1)).start();
    }

    public void addGpmListerner(GpmListener added) { listener = added; }
    public void removeGpmListener(GpmListener removed) { if (listener == removed) listener = null; }
    public boolean isGpmConnected() { return FakeCar.on("aa"); }
    public boolean isGpmActivated() {
        int starting = FakeCar.number("connecting");
        return FakeCar.on("aa") || starting != 0 && FakeCar.type(starting) == 2;
    }
}
