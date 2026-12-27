package com.gen5w.phoneswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Resources;
import android.util.Log;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ListAdapter;
import android.widget.ListView;

/** Uses the dialog framework installed on the car, including its sizing, buttons and theme. */
final class NativeDialog {
    private static final String TAG = "PhoneSwap";
    private static final Class<?>[] TEXT = {CharSequence.class};
    private static final Class<?>[] BUTTON = {CharSequence.class, DialogInterface.OnClickListener.class};
    private static final Class<?>[] ADAPTER = {ListAdapter.class, DialogInterface.OnClickListener.class};
    private static final Class<?>[] BOOLEAN = {boolean.class};
    private static final Class<?>[] INTEGER = {int.class};

    private NativeDialog() {}

    static Dialog show(Activity activity, ListAdapter adapter, AdapterView.OnItemClickListener onClick) {
        Dialog popup = null;
        try {
            popup = createFactoryPopup(activity, adapter);
            popup.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            popup.show();
            ListView list = listView(popup);
            prepareList(list, adapter, onClick);
            Log.d(TAG, "Using factory PopupDialog");
            return popup;
        } catch (ClassNotFoundException unavailable) {
            Log.d(TAG, "Factory PopupDialog unavailable");
        } catch (Exception unavailable) {
            Log.w(TAG, "Factory PopupDialog could not be created", unavailable);
        } catch (LinkageError unavailable) {
            Log.w(TAG, "Factory PopupDialog is incompatible", unavailable);
        }
        if (popup != null) {
            // A firmware implementation can fail partway through installing its window.
            try { popup.dismiss(); } catch (RuntimeException ignored) {}
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("Switch phone")
                .setNeutralButton(android.R.string.cancel, null)
                .setAdapter(adapter, null)
                .setCancelable(true);
        // The PhoneProjection app itself uses these extensions on the modified Android AlertDialog.
        boolean factoryAlert = optional(builder, "setType", INTEGER, 2);
        optional(builder, "useDefaultContentIcon", BOOLEAN, false);
        AlertDialog alert = builder.create();
        if (factoryAlert) alert.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        alert.setCanceledOnTouchOutside(true);
        alert.show();
        prepareList(alert.getListView(), adapter, onClick);
        Log.d(TAG, factoryAlert ? "Using factory AlertDialog" : "Using Android AlertDialog");
        return alert;
    }

    private static void prepareList(ListView list, ListAdapter adapter, AdapterView.OnItemClickListener onClick) {
        Context context = list.getContext();
        list.setDivider(null);
        list.setDividerHeight(0);
        int inset = PhoneListAdapter.dp(context, 6);
        list.setPadding(list.getPaddingLeft(), Math.max(inset, list.getPaddingTop()),
                list.getPaddingRight(), Math.max(inset, list.getPaddingBottom()));

        resizeList(list, adapter);
        list.setItemsCanFocus(false);
        list.setOnItemClickListener(onClick);
    }

    static boolean resize(Dialog dialog, ListAdapter adapter) {
        try {
            resizeList(listView(dialog), adapter);
            return true;
        } catch (Exception incompatible) {
            Log.d(TAG, "Popup list could not be resized", incompatible);
            return false;
        }
    }

    private static ListView listView(Dialog dialog) throws Exception {
        if (dialog instanceof AlertDialog) return ((AlertDialog) dialog).getListView();
        return (ListView) dialog.getClass().getMethod("getListView").invoke(dialog);
    }

    private static void resizeList(ListView list, ListAdapter adapter) {
        Context context = list.getContext();
        Resources resources = context.getResources();
        // A tall paired-device list scrolls within the native popup; leave room for its title and Cancel button.
        int rowHeight = PhoneListAdapter.rowHeight(context);
        int padding = list.getPaddingTop() + list.getPaddingBottom();
        int maxHeight = resources.getDisplayMetrics().heightPixels - PhoneListAdapter.dp(context, 190);
        int capacity = Math.max(1, (maxHeight - padding) / rowHeight);
        int visibleRows = Math.min(adapter.getCount(), capacity);
        ViewGroup.LayoutParams layout = list.getLayoutParams();
        layout.height = visibleRows * rowHeight + padding;
        list.setLayoutParams(layout);
        list.setClipToPadding(true);
        list.setVerticalScrollBarEnabled(visibleRows < adapter.getCount());
        list.setScrollbarFadingEnabled(false);
        list.requestLayout();
    }

    private static Dialog createFactoryPopup(Activity activity, ListAdapter adapter) throws Exception {
        Class<?> builderClass = Class.forName("com.hkmc.app.PopupDialog$Builder");
        Object builder = builderClass.getConstructor(Context.class).newInstance(activity);
        invoke(builder, "setTitle", TEXT, "Switch phone");
        invoke(builder, "setNeutralButton", BUTTON, activity.getText(android.R.string.cancel), null);
        invoke(builder, "setAdapter", ADAPTER, adapter, null);
        invoke(builder, "setCancelable", BOOLEAN, true);
        optional(builder, "useDefaultContentIcon", BOOLEAN, false);
        optional(builder, "setDismissOnTouchInside", BOOLEAN, false);
        optional(builder, "setDismissOnTouchOutside", BOOLEAN, true);

        // The OEM supplies its own popup width for each display configuration.
        Resources resources = activity.getResources();
        int maxWidth = resources.getIdentifier("popup_max_width", "dimen", "android");
        if (maxWidth != 0) {
            int width = Math.min(resources.getDimensionPixelSize(maxWidth), resources.getDisplayMetrics().widthPixels);
            optional(builder, "setWidth", INTEGER, width);
        }
        Dialog popup = (Dialog) invoke(builder, "create", new Class<?>[0]);
        popup.setCanceledOnTouchOutside(true);
        return popup;
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        return target.getClass().getMethod(name, types).invoke(target, args);
    }

    private static boolean optional(Object target, String name, Class<?>[] types, Object... args) {
        try {
            invoke(target, name, types, args);
            return true;
        } catch (NoSuchMethodException absent) {
            return false;
        } catch (Exception incompatible) {
            Log.d(TAG, "Dialog option unavailable: " + name, incompatible);
            return false;
        }
    }
}
