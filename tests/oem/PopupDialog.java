package com.hkmc.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.widget.ListAdapter;

/** Test-only contract for invoking the OEM builder on an emulator. Android renders the dialog. */
public final class PopupDialog {
    private PopupDialog() {}

    public static final class Builder {
        private final Context context;
        private final AlertDialog.Builder builder;
        private boolean outside;

        public Builder(Context context) {
            this.context = context;
            builder = new AlertDialog.Builder(context);
        }

        public Builder setTitle(CharSequence text) {
            builder.setTitle(text);
            return this;
        }

        public Builder setNeutralButton(CharSequence text, DialogInterface.OnClickListener listener) {
            builder.setNeutralButton(text, listener);
            return this;
        }

        public Builder setAdapter(ListAdapter adapter, DialogInterface.OnClickListener listener) {
            builder.setAdapter(adapter, listener);
            return this;
        }

        public Builder setCancelable(boolean value) {
            builder.setCancelable(value);
            return this;
        }

        public Builder setDismissOnTouchOutside(boolean value) {
            outside = value;
            return this;
        }

        public Builder setDismissOnTouchInside(boolean value) {
            if (value) throw new IllegalArgumentException("List items must handle their own taps");
            return this;
        }

        public Builder useDefaultContentIcon(boolean value) { return this; }

        public AlertDialog create() {
            if (context instanceof Activity
                    && ((Activity) context).getIntent().getBooleanExtra("fail_oem_dialog", false)) {
                throw new IllegalStateException("Simulated incompatible OEM dialog");
            }
            AlertDialog dialog = builder.create();
            dialog.setCanceledOnTouchOutside(outside);
            return dialog;
        }
    }
}
