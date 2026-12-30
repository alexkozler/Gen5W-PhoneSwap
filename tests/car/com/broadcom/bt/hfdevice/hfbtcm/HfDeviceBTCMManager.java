package com.broadcom.bt.hfdevice.hfbtcm;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.gen5w.phoneswap.FakeCar;

/** Binds late, keeps its first bind listener only, and loses a listener registered before it is bound, as the car's does. */
public final class HfDeviceBTCMManager {
    public interface BTCMServiceListener {
        void onBTCMServiceConnected();
        void onBTCMServiceDisconnected();
    }

    private static HfDeviceBTCMManager instance;
    private static BTCMServiceListener binding;
    private static volatile boolean bound;
    private static HfDeviceStatusListener listener;

    public static HfDeviceBTCMManager setServiceInstance(Context context, BTCMServiceListener first) {
        if (instance == null) {
            instance = new HfDeviceBTCMManager();
            binding = first;
            int delay = FakeCar.number("bind");
            if (delay >= 0) FakeCar.MAIN.postDelayed(() -> bind(true), delay);
        }
        return instance;
    }

    public static void bind(boolean on) {
        bound = on;
        if (on) binding.onBTCMServiceConnected();
        else binding.onBTCMServiceDisconnected();
    }

    /** The burst the car sends for one change. */
    public static void fire() {
        for (int i = 0; i < 4; i++) {
            FakeCar.MAIN.post(() -> {
                if (listener == null) return;
                listener.onBTCMReadyStatusChanged(FakeCar.on("ready"));
                listener.onBTCMBusyStatusChanged(FakeCar.on("calling"));
            });
        }
    }

    public void registerHfDeviceStatusListener(HfDeviceStatusListener added) {
        if (!bound) throw new IllegalStateException("registered before the service was bound");
        if (listener != null) throw new IllegalStateException("registered twice");
        listener = added;
        Log.i("FakeCar", "listening");
        fire();
    }

    public void unregisterHfDeviceStatusListener(HfDeviceStatusListener removed) {
        if (listener == removed) {
            listener = null;
            Log.i("FakeCar", "not listening");
        }
    }

    public boolean IbtcmIsReady() { return bound && FakeCar.on("ready"); }

    public String IbtcmGetAutoConnectionPriorityOrder() {
        FakeCar.reads++;
        SystemClock.sleep(FakeCar.number("slow"));
        if (FakeCar.on("broken")) throw new IllegalStateException("a read that fails");
        StringBuilder order = new StringBuilder();
        for (int i = 1; i <= FakeCar.number("phones"); i++) order.append(FakeCar.address(i)).append(';');
        return order.toString();
    }

    public String IbtcmGetPairedDeviceList() { return null; }
    public BluetoothDevice IbtcmGetConnectedDevice1() { return connected(0); }
    public BluetoothDevice IbtcmGetConnectedDevice2() { return connected(1); }
    public boolean IbtcmIsSppConnectedDevice(String address) { return false; }

    private static BluetoothDevice connected(int index) {
        String[] phones = FakeCar.get("connected").split(",");
        return index < phones.length && !phones[index].isEmpty() ? FakeCar.device(Integer.parseInt(phones[index])) : null;
    }
}
