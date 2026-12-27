package com.gen5w.phoneswap;

import android.app.Activity;
import android.content.Context;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Arrays;

/** Local-only backend for exercising the dialog on an Android emulator without a car framework. */
final class StockProjection implements Projection {
    private final Context context;
    private final long readyAt;

    StockProjection(Context context) {
        this.context = context;
        int delay = context instanceof Activity
                ? ((Activity) context).getIntent().getIntExtra("preview_delay_ms", 0) : 0;
        readyAt = SystemClock.elapsedRealtime() + delay;
    }

    @Override public Snapshot read() throws NotReady {
        if (SystemClock.elapsedRealtime() < readyAt) throw new NotReady();
        ArrayList<Phone> phones = new ArrayList<Phone>(Arrays.asList(
                new Phone("00:00:00:00:00:01", "iPhone 16", 0, false, false, true),
                new Phone("00:00:00:00:00:02", "Pixel 9 Pro", 2, true, true, true),
                new Phone("00:00:00:00:00:03", "Galaxy S25", 2, false, true, true)));
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            if (activity.getIntent().getBooleanExtra("preview_many", false)) {
                phones.add(new Phone("00:00:00:00:00:04", "Very Long Phone Name for Testing", 1, false, true, false));
                phones.add(new Phone("00:00:00:00:00:05", "iPhone 15", 1, false, true, true));
                phones.add(new Phone("00:00:00:00:00:06", "Pixel 8", 2, false, true, true));
            } else if (activity.getIntent().getBooleanExtra("preview_two", false)) {
                phones.remove(2);
            }
        }
        return new Snapshot(1, false, phones);
    }

    @Override public void requestSwap(String address, int profile, int type) throws NotReady {
        Phone phone = read().find(address);
        if (phone == null || !phone.selectable() || profile != 1 || phone.type != type) {
            throw new IllegalArgumentException("Unavailable sample device");
        }
    }

    static final class NotReady extends Exception {}
}
