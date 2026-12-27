package com.gen5w.phoneswap;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final long LOADING_GRACE_MS = 180;
    private static final long REFRESH_MS = 1500;
    private final Handler main = new Handler();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Projection projection;
    private Dialog dialog;
    private PhoneListAdapter rows;
    private Projection.Snapshot snapshot;
    private String notice = "Checking connected phones…";
    private boolean visible;
    private boolean reading;
    private boolean switching;
    private long openedAt;
    private int attempts;
    private boolean firstList;
    private final Runnable periodicRead = new Runnable() {
        @Override public void run() { refresh(); }
    };
    private final Runnable showLoading = new Runnable() {
        @Override public void run() {
            if (visible && dialog == null && !isFinishing()) showDialog();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        projection = new StockProjection(this);
        rows = new PhoneListAdapter();
        openedAt = SystemClock.elapsedRealtime();
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        // Start binding and fetching immediately. A fast response opens directly on the phone list.
        refresh();
        main.postDelayed(showLoading, LOADING_GRACE_MS);
    }

    @Override protected void onStop() {
        visible = false;
        main.removeCallbacks(periodicRead);
        main.removeCallbacks(showLoading);
        dismissDialog();
        super.onStop();
        // The dialog belongs to the screen it was opened over.
        if (!isChangingConfigurations()) finish();
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        dismissDialog();
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (visible && dialog != null && !isFinishing()) {
            // Let the new dialog load the firmware's resources for the new configuration.
            showDialog();
        }
    }

    private void showDialog() {
        main.removeCallbacks(showLoading);
        dismissDialog();
        rows.update(snapshot, notice, switching);
        dialog = NativeDialog.show(this, rows, new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (!rows.isEnabled(position) || snapshot == null) return;
                swap(rows.getItem(position), snapshot.profile);
            }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dismissed) { finish(); }
        });
    }

    private void dismissDialog() {
        if (dialog != null) {
            dialog.setOnDismissListener(null);
            dialog.dismiss();
            dialog = null;
        }
    }

    private void updateRows() {
        int previousCount = rows.getCount();
        rows.update(snapshot, notice, switching);
        if (!visible || isFinishing()) return;
        if (dialog == null) {
            showDialog();
        } else if (previousCount != rows.getCount() && !NativeDialog.resize(dialog, rows)) {
            // Older implementations may require a new popup to resize the list.
            showDialog();
        }
    }

    private void refresh() {
        if (!visible || reading || switching || isFinishing()) return;
        reading = true;
        attempts++;
        worker.execute(new Runnable() {
            @Override public void run() {
                try {
                    long started = SystemClock.elapsedRealtime();
                    final Projection.Snapshot data = projection.read();
                    final long readMs = SystemClock.elapsedRealtime() - started;
                    main.post(new Runnable() {
                        @Override public void run() {
                            reading = false;
                            if (!visible || isFinishing() || switching) return;
                            if (!firstList) {
                                firstList = true;
                                Log.i("PhoneSwap", "First live list in " + (SystemClock.elapsedRealtime() - openedAt)
                                        + "ms after " + attempts + " reads (successful read " + readMs + "ms)");
                            }
                            if (!same(snapshot, data)) render(data);
                            scheduleRead();
                        }
                    });
                } catch (final Exception error) {
                    main.post(new Runnable() {
                        @Override public void run() { readFailed(error); }
                    });
                } catch (final LinkageError error) {
                    main.post(new Runnable() {
                        @Override public void run() { readFailed(error); }
                    });
                }
            }
        });
    }

    private void readFailed(Throwable error) {
        reading = false;
        if (!visible || isFinishing() || switching) return;
        snapshot = null;
        if (error instanceof StockProjection.NotReady) {
            long elapsed = SystemClock.elapsedRealtime() - openedAt;
            boolean waiting = elapsed < 4000;
            notice = waiting ? "Checking connected phones…" : "Waiting for Bluetooth connections.";
            // Binding normally takes a fraction of a second. Avoid waiting a full refresh interval
            // before checking it again, then back off when Bluetooth really is unavailable.
            scheduleRead(elapsed < 1000 ? 80 : waiting ? 200 : 750);
            if (dialog == null && elapsed < LOADING_GRACE_MS) return;
        } else {
            Log.w("PhoneSwap", "Unable to read factory device connections", error);
            notice = "Phone projection is unavailable on this head unit.";
        }
        updateRows();
    }

    private void scheduleRead() {
        scheduleRead(REFRESH_MS);
    }

    private void scheduleRead(long delayMs) {
        main.removeCallbacks(periodicRead);
        main.postDelayed(periodicRead, delayMs);
    }

    private static boolean same(Projection.Snapshot before, Projection.Snapshot after) {
        if (before == null || before.profile != after.profile || before.busy != after.busy
                || before.phones.size() != after.phones.size()) return false;
        for (int i = 0; i < before.phones.size(); i++) {
            Projection.Phone a = before.phones.get(i);
            Projection.Phone b = after.phones.get(i);
            if (!a.address.equals(b.address) || !a.name.equals(b.name) || a.type != b.type
                    || a.current != b.current || a.supported != b.supported
                    || a.available != b.available) return false;
        }
        return true;
    }

    private void render(Projection.Snapshot data) {
        snapshot = data;
        int available = 0;
        int current = 0;
        for (Projection.Phone phone : data.phones) {
            if (phone.current) current++;
            else if (phone.selectable()) available++;
        }
        Log.d("PhoneSwap", "Phones=" + data.phones.size() + " current=" + current
                + " available=" + available + " busy=" + data.busy);
        notice = data.busy ? "Waiting for the current connection…"
                : data.phones.isEmpty() ? "No paired phones." : null;
        updateRows();
    }

    private void swap(final Projection.Phone phone, final int profile) {
        if (switching || !visible || snapshot == null || snapshot.busy || !phone.selectable()) return;
        switching = true;
        main.removeCallbacks(periodicRead);
        notice = "Switching phone…";
        updateRows();
        worker.execute(new Runnable() {
            @Override public void run() {
                try {
                    projection.requestSwap(phone.address, profile, phone.type);
                    main.post(new Runnable() {
                        @Override public void run() { finish(); }
                    });
                } catch (final Exception error) {
                    main.post(new Runnable() {
                        @Override public void run() { switchFailed(error); }
                    });
                } catch (final LinkageError error) {
                    main.post(new Runnable() {
                        @Override public void run() { switchFailed(error); }
                    });
                }
            }
        });
    }

    private void switchFailed(Throwable error) {
        if (!visible || isFinishing()) return;
        Log.w("PhoneSwap", "Factory switch request unavailable", error);
        switching = false;
        snapshot = null;
        notice = "Could not request the switch. Checking phones again…";
        updateRows();
        scheduleRead();
    }
}
