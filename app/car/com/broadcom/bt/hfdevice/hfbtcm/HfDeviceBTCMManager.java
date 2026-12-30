package com.broadcom.bt.hfdevice.hfbtcm;

import android.bluetooth.BluetoothDevice;
import android.content.Context;

/** Signatures only: the car's Bluetooth connection manager, one per process. */
public final class HfDeviceBTCMManager {
    public interface BTCMServiceListener {
        void onBTCMServiceConnected();
        void onBTCMServiceDisconnected();
    }

    public static HfDeviceBTCMManager setServiceInstance(Context context, BTCMServiceListener listener) { throw new UnsupportedOperationException(); }
    public void registerHfDeviceStatusListener(HfDeviceStatusListener listener) { throw new UnsupportedOperationException(); }
    public void unregisterHfDeviceStatusListener(HfDeviceStatusListener listener) { throw new UnsupportedOperationException(); }
    public boolean IbtcmIsReady() { throw new UnsupportedOperationException(); }
    public String IbtcmGetAutoConnectionPriorityOrder() { throw new UnsupportedOperationException(); }
    public String IbtcmGetPairedDeviceList() { throw new UnsupportedOperationException(); }
    public BluetoothDevice IbtcmGetConnectedDevice1() { throw new UnsupportedOperationException(); }
    public BluetoothDevice IbtcmGetConnectedDevice2() { throw new UnsupportedOperationException(); }
    public boolean IbtcmIsSppConnectedDevice(String address) { throw new UnsupportedOperationException(); }
}
