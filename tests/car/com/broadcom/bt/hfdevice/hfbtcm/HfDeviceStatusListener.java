package com.broadcom.bt.hfdevice.hfbtcm;

import android.bluetooth.BluetoothDevice;

public class HfDeviceStatusListener {
    public void onBTCMReadyStatusChanged(boolean ready) {}
    public void onBTCMBusyStatusChanged(boolean busy) {}
    public void onBTCMDeviceConnectionEventChanged(BluetoothDevice device, int event, boolean[] profiles) {}
    public void onBTCMSppStatusChanged(BluetoothDevice device, int status) {}
}
