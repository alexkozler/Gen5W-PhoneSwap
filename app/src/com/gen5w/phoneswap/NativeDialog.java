package com.gen5w.phoneswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ListAdapter;
import android.widget.ListView;

/**
 * The popup with the phones: Android's AlertDialog, which the car draws in its own style. The car also has a
 * PopupDialog, but that one never gives out its list ({@code getListView} always returns null).
 */
final class NativeDialog {
    /** The car's larger popup, the one its own phone projection screens use. */
    private static final int LARGE = 2;

    private NativeDialog() {}

    static AlertDialog show(Activity activity, ListAdapter rows, AdapterView.OnItemClickListener onClick) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("Switch phone")
                .setNeutralButton(android.R.string.cancel, null)
                .setAdapter(rows, null);
        boolean carStyle = extension(builder, "setType", int.class, LARGE);
        extension(builder, "useDefaultContentIcon", boolean.class, false);
        AlertDialog dialog = builder.create();
        if (carStyle) dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();

        ListView list = dialog.getListView();
        list.setDivider(null);
        int inset = PhoneListAdapter.dp(activity, 6);
        list.setPadding(list.getPaddingLeft(), Math.max(inset, list.getPaddingTop()),
                list.getPaddingRight(), Math.max(inset, list.getPaddingBottom()));
        list.setScrollbarFadingEnabled(false);
        list.setOnItemClickListener(onClick);
        resize(dialog, rows);
        return dialog;
    }

    /** As high as its rows, but with room left for the title and Cancel: a long list scrolls. */
    static void resize(AlertDialog dialog, ListAdapter rows) {
        ListView list = dialog.getListView();
        Context context = list.getContext();
        int rowHeight = PhoneListAdapter.rowHeight(context);
        int padding = list.getPaddingTop() + list.getPaddingBottom();
        int maxHeight = context.getResources().getDisplayMetrics().heightPixels - PhoneListAdapter.dp(context, 190);
        int visible = Math.min(rows.getCount(), Math.max(1, (maxHeight - padding) / rowHeight));
        ViewGroup.LayoutParams layout = list.getLayoutParams();
        layout.height = visible * rowHeight + padding;
        list.setLayoutParams(layout);
        list.setVerticalScrollBarEnabled(visible < rows.getCount());
    }

    /** Calls a method that only the car's version of the builder has. False if this Android does not have it. */
    private static boolean extension(AlertDialog.Builder builder, String name, Class<?> type, Object value) {
        try {
            AlertDialog.Builder.class.getMethod(name, type).invoke(builder, value);
            return true;
        } catch (ReflectiveOperationException absent) {
            return false;
        }
    }
}
