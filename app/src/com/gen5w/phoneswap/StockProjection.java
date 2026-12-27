package com.gen5w.phoneswap;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;

/** The factory Device Connections data and projection request, through the installed car framework. */
final class StockProjection implements Projection {
    private static final Class<?>[] NO_ARGS = new Class<?>[0];
    private static final Class<?>[] ADDRESS_ARG = {String.class};
    private static final Class<?>[] PHONE_ARGS = {String.class, String.class};
    private static final Class<?>[] RECORD_ARGS = {String.class, String.class, int.class};
    private static final Class<?>[] LAST_ARGS = {String.class, String.class, boolean.class};

    // Protect against a second request if the shortcut is reopened before the native session changes state.
    private static String requestedPhone;
    private static long requestedUntil;

    private final Context context;
    private Object projection;
    private Object bluetooth;
    private Object userProfile;
    private Object gpm;
    private Object dipo;
    private boolean wirelessAA;
    private boolean wirelessCP;

    StockProjection(Context context) {
        this.context = context.getApplicationContext();
    }

    private void initialize() throws Exception {
        if (projection != null) return;
        Object manager = context.getSystemService("phoneprojection");
        if (manager == null) throw new IllegalStateException("Phone projection service unavailable");

        // Start the asynchronous Bluetooth bind while the other factory managers are being resolved.
        Class<?> btcm = Class.forName("com.broadcom.bt.hfdevice.hfbtcm.HfDeviceBTCMManager");
        bluetooth = btcm.getMethod("setInstance", Context.class).invoke(null, context);
        if (bluetooth == null) throw new IllegalStateException("Bluetooth service unavailable");

        Class<?> feature = Class.forName("com.hkmc.Feature");
        Method hasFeature = feature.getMethod("hasFeature", String.class);
        boolean supportsAA = feature(hasFeature, "androidauto");
        boolean supportsCP = feature(hasFeature, "carplay");
        wirelessAA = feature(hasFeature, "androidauto_wireless");
        wirelessCP = feature(hasFeature, "carplay_wireless");
        if (!wirelessAA && !wirelessCP) {
            throw new IllegalStateException("Wireless phone projection is unavailable");
        }

        Class<?> profileClass = Class.forName("com.hkmc.userprofile.UserProfileManager");
        userProfile = profileClass.getConstructor(Context.class).newInstance(context);
        if (supportsAA || wirelessAA) {
            gpm = Class.forName("com.hkmc.gpm.GpmManager").getConstructor(Context.class)
                    .newInstance(context);
        }
        if (supportsCP || wirelessCP) {
            dipo = context.getSystemService("dipo");
            if (dipo == null) throw new IllegalStateException("CarPlay service unavailable");
        }

        projection = manager;
    }

    private static boolean feature(Method method, String name) throws Exception {
        return Boolean.TRUE.equals(method.invoke(null, "com.hkmc.software.connectivity." + name));
    }

    @Override public Snapshot read() throws Exception {
        initialize();
        // The stock Bluetooth manager binds asynchronously. A null list is not an empty list.
        if (!bool(bluetooth, "IbtcmIsReady")) throw new NotReady();
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) throw new NotReady();

        int profile = integer(userProfile, "getUserType");
        if (profile < 0 || profile > 2) throw new IllegalStateException("Driver profile unavailable");
        boolean aa = gpm != null && bool(gpm, "isGpmConnected");
        boolean cp = dipo != null && integer(dipo, "getCurrentDiPOStat") == 1;
        String aaAddress = aa ? address(call(projection, "getAAConnectedBTAddress")) : null;
        String cpAddress = cp ? address(call(projection, "getCPConnectedBTAddress")) : null;
        boolean busy = call(bluetooth, "IbtcmGetConnectingDevice") != null
                || (gpm != null && !aa && bool(gpm, "isGpmActivated"))
                || (aa && aaAddress == null) || (cp && cpAddress == null);

        String order = (String) call(bluetooth, "IbtcmGetAutoConnectionPriorityOrder");
        if (order == null) order = (String) call(bluetooth, "IbtcmGetPairedDeviceList");
        if (order == null) throw new NotReady();

        LinkedHashSet<String> paired = new LinkedHashSet<String>();
        for (String item : order.split(";")) {
            String valid = address(item);
            if (valid != null) paired.add(valid);
        }
        // Factory CarPlay can have a connected device outside the Bluetooth priority list.
        LinkedHashSet<String> addresses = new LinkedHashSet<String>();
        if (cpAddress != null && !paired.contains(cpAddress)) addresses.add(cpAddress);
        if (aaAddress != null && !paired.contains(aaAddress)) addresses.add(aaAddress);
        addresses.addAll(paired);

        LinkedHashSet<String> connected = new LinkedHashSet<String>();
        addDeviceAddress(connected, call(bluetooth, "IbtcmGetConnectedDevice1"));
        addDeviceAddress(connected, call(bluetooth, "IbtcmGetConnectedDevice2"));

        ArrayList<Phone> phones = new ArrayList<Phone>();
        for (String addr : addresses) {
            BluetoothDevice device = adapter.getRemoteDevice(addr);
            Object record = invoke(projection, "getWLDeviceInfo", RECORD_ARGS, addr, null, profile);
            boolean currentAA = addr.equals(aaAddress);
            boolean currentCP = addr.equals(cpAddress);
            boolean current = currentAA || currentCP;
            int type = currentAA ? 2 : currentCP ? 1 : record == null ? 0 : integer(record, "getWLDType");
            boolean supported = (type == 1 && wirelessCP || type == 2 && wirelessAA)
                    && record != null && bool(record, "getWLDOnOff");
            boolean available = current || connected.contains(addr);
            // Availability is an OR of these states. Skip extra Binder requests when already known.
            if (supported && !available) {
                available = Boolean.TRUE.equals(invoke(projection, "isWLDeviceReadyState", PHONE_ARGS, addr, null))
                        || Boolean.TRUE.equals(invoke(bluetooth, "IbtcmIsSppConnectedDevice", ADDRESS_ARG, addr));
            }
            String name = deviceName(device);
            if (record != null && (!paired.contains(addr) || name == null || name.trim().isEmpty())) {
                name = (String) call(record, "getWLDevName");
            }
            if (name == null || name.trim().isEmpty()) name = addr;
            phones.add(new Phone(addr, name, type, current, supported, available));
        }

        synchronized (StockProjection.class) {
            if (requestedPhone != null && (requestedPhone.equals(aaAddress)
                    || requestedPhone.equals(cpAddress) || SystemClock.elapsedRealtime() >= requestedUntil)) {
                requestedPhone = null;
            }
            busy |= requestedPhone != null;
        }
        return new Snapshot(profile, busy, phones);
    }

    @Override public void requestSwap(String address, int profile, int type) throws Exception {
        synchronized (StockProjection.class) {
            Snapshot latest = read();
            Phone phone = latest.find(address);
            if (latest.profile != profile || latest.busy || phone == null || phone.type != type
                    || !phone.selectable()) {
                throw new IllegalStateException("Phone is no longer available. Please try again.");
            }
            // The stock projection icon sets the last connection type before making this request.
            // The factory PhoneProjection service owns the session handover, including disconnects.
            invoke(projection, "sendLastConnectionType", LAST_ARGS, phone.address, null, true);
            invoke(projection, "sendConnectPPFromBT", PHONE_ARGS, phone.address, null);
            Log.i("PhoneSwap", "Submitted factory switch request for " + phone.projectionName());
            requestedPhone = phone.address;
            requestedUntil = SystemClock.elapsedRealtime() + 10_000;
        }
    }

    private static String address(Object value) {
        if (!(value instanceof String)) return null;
        String addr = ((String) value).trim().toUpperCase(Locale.US);
        return BluetoothAdapter.checkBluetoothAddress(addr) ? addr : null;
    }

    private static String deviceName(BluetoothDevice device) throws Exception {
        // The Device Connections screen displays the user's Bluetooth alias when present.
        try {
            String alias = (String) call(device, "getAliasName");
            if (alias != null && !alias.trim().isEmpty()) return alias;
        } catch (NoSuchMethodException ignored) {
            // Some Android Bluetooth implementations expose only the ordinary device name.
        }
        return device.getName();
    }

    private static void addDeviceAddress(LinkedHashSet<String> connected, Object device) {
        if (device instanceof BluetoothDevice) {
            String addr = address(((BluetoothDevice) device).getAddress());
            if (addr != null) connected.add(addr);
        }
    }

    private static Object call(Object target, String method) throws Exception {
        return invoke(target, method, NO_ARGS);
    }

    private static Object invoke(Object target, String method, Class<?>[] types, Object... args)
            throws Exception {
        return target.getClass().getMethod(method, types).invoke(target, args);
    }

    private static boolean bool(Object target, String method) throws Exception {
        return Boolean.TRUE.equals(call(target, method));
    }

    private static int integer(Object target, String method) throws Exception {
        return ((Number) call(target, method)).intValue();
    }

    static final class NotReady extends Exception {
        NotReady() { super("Waiting for Bluetooth"); }
    }
}
