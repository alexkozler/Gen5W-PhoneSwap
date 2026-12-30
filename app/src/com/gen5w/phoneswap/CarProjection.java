package com.gen5w.phoneswap;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.dipo.DiPOManager;
import android.phoneprojection.PPManager;
import android.phoneprojection.WLDeviceInfo;

import com.broadcom.bt.hfdevice.hfbtcm.HfDeviceBTCMManager;
import com.broadcom.bt.hfdevice.hfbtcm.HfDeviceStatusListener;
import com.hkmc.Feature;
import com.hkmc.gpm.GpmListener;
import com.hkmc.gpm.GpmManager;
import com.hkmc.userprofile.UserProfileManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The car's phone projection, as its Device Connections screen uses it: the phones in the car's order, which one runs,
 * the events that change either, and the two calls behind the projection icon. The car's own classes do the work;
 * app/car only has their signatures, to compile against.
 */
final class CarProjection {
    /** Bluetooth is off, starting or not bound yet. An event follows once it is ready. */
    static final class NotReady extends Exception {
        NotReady() { super("Bluetooth is not ready"); }
    }

    private static final String CARPLAY_START = "com.daudio.app.dipo.start";
    private static final String CARPLAY_CLOSE = "com.daudio.app.dipo.close";
    private static final int CARPLAY_RUNS = 1;
    private static final Binding BINDING = new Binding();

    private final Context context;
    private final Runnable changed;
    private final PPManager projection;
    private final HfDeviceBTCMManager bluetooth;
    private final UserProfileManager profiles;
    private final GpmManager androidAuto;
    private final DiPOManager carPlay;
    private final boolean wirelessAndroidAuto;
    private final boolean wirelessCarPlay;
    /** From CarPlay's last event, null before one: its status only follows a moment after the event. */
    private volatile Boolean carPlayRuns;

    private final HfDeviceStatusListener bluetoothEvents = new HfDeviceStatusListener() {
        @Override public void onBTCMReadyStatusChanged(boolean ready) { changed.run(); }
        @Override public void onBTCMBusyStatusChanged(boolean busy) { changed.run(); }
        @Override public void onBTCMDeviceConnectionEventChanged(BluetoothDevice device, int event, boolean[] profiles) {
            changed.run();
        }
        @Override public void onBTCMSppStatusChanged(BluetoothDevice device, int status) { changed.run(); }
    };
    private final GpmListener androidAutoEvents = new GpmListener() {
        @Override public void onConnectStatus(int status) { changed.run(); }
    };
    private final BroadcastReceiver broadcasts = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (CARPLAY_START.equals(intent.getAction())) carPlayRuns = true;
            else if (CARPLAY_CLOSE.equals(intent.getAction())) carPlayRuns = false;
            changed.run();
        }
    };

    /**
     * Connects to the car and listens until {@link #close}. Main thread. {@code changed} runs, on any thread, when a
     * new {@link #read} may give something else. Throws if this head unit has no wireless projection.
     */
    CarProjection(Context context, Runnable changed) {
        this.context = context;
        this.changed = changed;
        projection = (PPManager) context.getSystemService("phoneprojection");
        wirelessAndroidAuto = has("androidauto_wireless");
        wirelessCarPlay = has("carplay_wireless");
        if (projection == null || !wirelessAndroidAuto && !wirelessCarPlay) {
            throw new IllegalStateException("No wireless phone projection");
        }
        // Binding takes a moment, so it goes first.
        bluetooth = HfDeviceBTCMManager.setServiceInstance(context, BINDING);
        profiles = new UserProfileManager(context);
        androidAuto = wirelessAndroidAuto || has("androidauto") ? new GpmManager(context) : null;
        carPlay = wirelessCarPlay || has("carplay") ? (DiPOManager) context.getSystemService("dipo") : null;

        if (androidAuto != null) androidAuto.addGpmListerner(androidAutoEvents);
        IntentFilter actions = new IntentFilter(CARPLAY_START);
        actions.addAction(CARPLAY_CLOSE);
        actions.addAction("com.daudio.app.dipo.wireless.close");
        actions.addAction("com.mobis.intent.USER_TYPE_NOTIFICATION");
        actions.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        actions.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        context.registerReceiver(broadcasts, actions);
        BINDING.open(this);
    }

    void close() {
        BINDING.close(this);
        context.unregisterReceiver(broadcasts);
        if (androidAuto != null) androidAuto.removeGpmListener(androidAutoEvents);
    }

    private static boolean has(String feature) {
        return Feature.hasFeature("com.hkmc.software.connectivity." + feature);
    }

    PhoneList read() throws NotReady {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (!bluetooth.IbtcmIsReady() || adapter == null || !adapter.isEnabled()) throw new NotReady();
        String order = bluetooth.IbtcmGetAutoConnectionPriorityOrder();
        if (order == null) order = bluetooth.IbtcmGetPairedDeviceList();
        if (order == null) throw new NotReady();

        boolean runsAA = androidAuto != null && androidAuto.isGpmConnected();
        Boolean event = carPlayRuns;
        boolean runsCP = event != null ? event : carPlay != null && carPlay.getCurrentDiPOStat() == CARPLAY_RUNS;
        String phoneAA = runsAA ? address(projection.getAAConnectedBTAddress()) : null;
        String phoneCP = runsCP ? address(projection.getCPConnectedBTAddress()) : null;
        // Not while Bluetooth calls some phone: the car can do that for minutes, and takes a switch all the same.
        boolean busy = androidAuto != null && !runsAA && androidAuto.isGpmActivated()
                || runsAA && phoneAA == null || runsCP && phoneCP == null;

        Set<String> paired = new LinkedHashSet<>();
        for (String item : order.split(";")) add(paired, address(item));
        // A phone can run on the cable without being paired: it goes on top.
        Set<String> addresses = new LinkedHashSet<>();
        if (!paired.contains(phoneCP)) add(addresses, phoneCP);
        if (!paired.contains(phoneAA)) add(addresses, phoneAA);
        addresses.addAll(paired);
        Set<String> connected = new LinkedHashSet<>();
        add(connected, address(bluetooth.IbtcmGetConnectedDevice1()));
        add(connected, address(bluetooth.IbtcmGetConnectedDevice2()));

        int profile = profiles.getUserType();
        List<PhoneList.Phone> phones = new ArrayList<>();
        for (String address : addresses) {
            WLDeviceInfo record = projection.getWLDeviceInfo(address, null, profile);
            boolean current = address.equals(phoneAA) || address.equals(phoneCP);
            int type = address.equals(phoneAA) ? PhoneList.Phone.ANDROID_AUTO
                    : address.equals(phoneCP) ? PhoneList.Phone.CARPLAY : record == null ? 0 : record.getWLDType();
            boolean wireless = type == PhoneList.Phone.CARPLAY && wirelessCarPlay
                    || type == PhoneList.Phone.ANDROID_AUTO && wirelessAndroidAuto;
            boolean supported = wireless && record != null && record.getWLDOnOff();
            boolean available = current || connected.contains(address)
                    || supported && (projection.isWLDeviceReadyState(address, null)
                    || bluetooth.IbtcmIsSppConnectedDevice(address));
            String name = name(adapter.getRemoteDevice(address), record, paired.contains(address));
            phones.add(new PhoneList.Phone(address, name, type, current, supported, available));
        }
        return new PhoneList(profile, busy, phones);
    }

    /**
     * Asks the car to move projection to this phone, if what the popup showed still holds. The car's PhoneProjection
     * service ends the running session itself, and lets a newer request replace one that still waits.
     */
    void requestSwap(PhoneList.Phone shown, int profile) throws NotReady {
        PhoneList now = read();
        PhoneList.Phone phone = now.find(shown.address);
        if (now.busy || now.profile != profile || phone == null || phone.type != shown.type || !phone.selectable()) {
            throw new IllegalStateException("The phone's state has changed");
        }
        // The projection icon in Device Connections makes these two calls, in this order.
        projection.sendLastConnectionType(phone.address, null, true);
        projection.sendConnectPPFromBT(phone.address, null);
    }

    /** The name in Device Connections: the user's own for the phone if there is one. */
    private static String name(BluetoothDevice device, WLDeviceInfo record, boolean paired) {
        String name = device.getAlias();
        if (blank(name)) name = device.getName();
        if (record != null && (!paired || blank(name))) name = record.getWLDevName();
        return blank(name) ? device.getAddress() : name;
    }

    private static boolean blank(String text) { return text == null || text.trim().isEmpty(); }

    private static String address(BluetoothDevice device) { return device == null ? null : address(device.getAddress()); }

    private static String address(String text) {
        String address = text == null ? null : text.trim().toUpperCase(Locale.US);
        return BluetoothAdapter.checkBluetoothAddress(address) ? address : null;
    }

    private static void add(Set<String> addresses, String address) {
        if (address != null) addresses.add(address);
    }

    /**
     * The car keeps the first bind listener it gets for as long as the process lives, so this one outlives each popup
     * and passes on to the open one. Main thread only.
     */
    private static final class Binding implements HfDeviceBTCMManager.BTCMServiceListener {
        private CarProjection open;
        private boolean bound;

        void open(CarProjection car) {
            open = car;
            if (bound) listen();
        }

        void close(CarProjection car) {
            car.bluetooth.unregisterHfDeviceStatusListener(car.bluetoothEvents);
            if (open == car) open = null;
        }

        /** Only while bound: the car's manager drops a listener that comes earlier, and never asks for it again. */
        private void listen() { open.bluetooth.registerHfDeviceStatusListener(open.bluetoothEvents); }

        @Override public void onBTCMServiceConnected() {
            bound = true;
            if (open == null) return;
            listen();
            open.changed.run();
        }

        @Override public void onBTCMServiceDisconnected() {
            bound = false;
            if (open == null) return;
            open.bluetooth.unregisterHfDeviceStatusListener(open.bluetoothEvents);
            open.changed.run();
        }
    }
}
