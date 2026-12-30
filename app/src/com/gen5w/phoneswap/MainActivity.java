package com.gen5w.phoneswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The phone popup over whatever is on the screen. It reads the car's phones when it opens and again after each event
 * from the car, never on a timer. The car is asked on a worker thread; everything else runs on the main thread.
 */
public final class MainActivity extends Activity {
    private static final String TAG = "PhoneSwap";
    private static final String WAITING = "Waiting for Bluetooth…";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final PhoneListAdapter rows = new PhoneListAdapter();
    /** Null while the popup is closed, and on a head unit without wireless projection. */
    private CarProjection car;
    private AlertDialog dialog;
    private PhoneList phones;
    private boolean reading;
    private boolean changedMeanwhile;
    private boolean switching;
    private boolean refused;
    private long openedAt;

    @Override protected void onStart() {
        super.onStart();
        openedAt = SystemClock.elapsedRealtime();
        try {
            car = new CarProjection(getApplicationContext(), () -> runOnUiThread(this::refresh));
            refresh();
        } catch (Exception | LinkageError unavailable) {
            Log.w(TAG, "No wireless projection to work with", unavailable);
            show(null, "Phone projection is unavailable on this head unit.");
        }
    }

    @Override protected void onStop() {
        super.onStop();
        if (car != null) {
            car.close();
            car = null;
        }
        dismissDialog();
        // The popup belongs to the screen it was opened over.
        if (!isChangingConfigurations()) finish();
    }

    @Override protected void onDestroy() {
        // Not shutdownNow(): a phone that was tapped just before still gets its request.
        worker.shutdown();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        // A new popup takes the car's colors and sizes for the new configuration.
        if (dialog != null && !isFinishing()) openDialog();
    }

    /** Events come in bursts: those that arrive during a read make one more read together. */
    private void refresh() {
        if (car == null || switching) return;
        if (reading) {
            changedMeanwhile = true;
            return;
        }
        reading = true;
        changedMeanwhile = false;
        CarProjection source = car;
        worker.execute(() -> {
            try {
                PhoneList list = source.read();
                runOnUiThread(() -> readDone(list, null));
            } catch (Exception | LinkageError error) {
                runOnUiThread(() -> readDone(null, error));
            }
        });
    }

    private void readDone(PhoneList list, Throwable error) {
        reading = false;
        if (car == null || switching || isFinishing()) return;
        if (list != null) {
            if (dialog == null) Log.i(TAG, "List after " + (SystemClock.elapsedRealtime() - openedAt) + " ms");
            if (dialog == null || !list.equals(phones)) show(list, notice(list));
        } else if (!changedMeanwhile) {
            if (error instanceof CarProjection.NotReady) {
                showWaiting();
            } else {
                Log.w(TAG, "Could not read the phones", error);
                show(null, "Could not read the phones.");
            }
        }
        if (changedMeanwhile) refresh();
    }

    /**
     * On the first read the car's Bluetooth manager is usually still being bound, and the event that ends it is about
     * to come. So this waits until the main thread has nothing else to do: most often the popup opens on the list.
     */
    private void showWaiting() {
        if (dialog != null) {
            show(null, WAITING);
            return;
        }
        Looper.myQueue().addIdleHandler(() -> {
            if (car != null && dialog == null && !reading && !isFinishing()) show(null, WAITING);
            return false;
        });
    }

    private String notice(PhoneList list) {
        return list.busy ? "Waiting for the current connection…"
                : list.phones.isEmpty() ? "No paired phones."
                : refused ? "The switch did not go through. Please try again." : null;
    }

    private void swap(PhoneList.Phone phone) {
        switching = true;
        refused = false;
        CarProjection source = car;
        int profile = phones.profile;
        show(phones, "Switching phone…");
        worker.execute(() -> {
            try {
                source.requestSwap(phone, profile);
                Log.i(TAG, "Asked the car for " + PhoneListAdapter.projection(phone));
                runOnUiThread(this::finish);
            } catch (Exception | LinkageError error) {
                Log.w(TAG, "The switch was not possible", error);
                runOnUiThread(this::swapRefused);
            }
        });
    }

    private void swapRefused() {
        switching = false;
        refused = true;
        phones = null;
        refresh();
    }

    private void show(PhoneList list, String notice) {
        phones = list;
        rows.update(list, notice, switching);
        if (dialog == null) openDialog();
        else NativeDialog.resize(dialog, rows);
    }

    private void openDialog() {
        dismissDialog();
        dialog = NativeDialog.show(this, rows, (parent, view, position, id) -> {
            if (rows.isEnabled(position)) swap(rows.getItem(position));
        });
        dialog.setOnDismissListener(dismissed -> finish());
    }

    private void dismissDialog() {
        if (dialog == null) return;
        dialog.setOnDismissListener(null);
        dialog.dismiss();
        dialog = null;
    }
}
