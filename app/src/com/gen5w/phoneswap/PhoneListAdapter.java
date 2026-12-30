package com.gen5w.phoneswap;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Phone rows inside the factory popup. Text styles and selection colors come from the firmware. */
final class PhoneListAdapter extends BaseAdapter {
    private static final int ROW_HEIGHT_DP = 82;
    private PhoneList list;
    private String notice;
    private boolean switching;

    /** The phones, or null for none to show, under an optional line of text. */
    void update(PhoneList list, String notice, boolean switching) {
        this.list = list;
        this.notice = notice;
        this.switching = switching;
        notifyDataSetChanged();
    }

    @Override public int getCount() {
        return (notice == null ? 0 : 1) + (list == null ? 0 : list.phones.size());
    }

    @Override public PhoneList.Phone getItem(int position) {
        int index = position - (notice == null ? 0 : 1);
        return list == null || index < 0 || index >= list.phones.size() ? null : list.phones.get(index);
    }

    @Override public long getItemId(int position) { return position; }

    @Override public boolean areAllItemsEnabled() { return false; }

    @Override public boolean isEnabled(int position) {
        PhoneList.Phone phone = getItem(position);
        return phone != null && !switching && !list.busy && phone.selectable();
    }

    @Override public View getView(int position, View recycled, ViewGroup parent) {
        PhoneRow row = recycled instanceof PhoneRow ? (PhoneRow) recycled : new PhoneRow(parent);
        row.bind(getItem(position), notice, isEnabled(position), position < getCount() - 1);
        return row;
    }

    static String projection(PhoneList.Phone phone) {
        return phone.type == PhoneList.Phone.CARPLAY ? "Apple CarPlay"
                : phone.type == PhoneList.Phone.ANDROID_AUTO ? "Android Auto" : "Unavailable";
    }

    private static String status(PhoneList.Phone phone) {
        return phone.current ? "✓ Current" : !phone.supported ? "Unavailable"
                : phone.available ? "Available" : "Not connected";
    }

    static int rowHeight(Context context) { return dp(context, ROW_HEIGHT_DP); }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class PhoneRow extends LinearLayout {
        private final TextView name;
        private final TextView type;
        private final TextView status;
        private final LinearLayout details;
        private final ColorStateList nativeColors;
        private final int currentColor;
        private final float nameSize;
        private final Drawable separator;
        private final int separatorHeight;
        private boolean showSeparator;

        PhoneRow(ViewGroup parent) {
            super(parent.getContext());
            Context context = getContext();
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(context, 22), dp(context, 10), dp(context, 22), dp(context, 10));
            setLayoutParams(new AbsListView.LayoutParams(-1, rowHeight(context)));
            separator = nativeSeparator(context);
            separatorHeight = Math.max(dp(context, 1), separator.getIntrinsicHeight());

            name = nativeText(parent);
            nativeColors = name.getTextColors();
            nameSize = name.getTextSize();
            currentColor = connectedColor(context, nativeColors.getDefaultColor());
            Drawable background = name.getBackground();
            name.setBackground(null);
            if (background != null) setBackground(background);
            prepareLabel(name, Gravity.LEFT | Gravity.CENTER_VERTICAL);
            addView(name, new LinearLayout.LayoutParams(0, -1, .60f));

            details = new LinearLayout(context);
            details.setOrientation(VERTICAL);
            details.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            details.setPadding(dp(context, 12), 0, 0, 0);
            type = nativeText(parent);
            prepareLabel(type, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            type.setTextSize(TypedValue.COMPLEX_UNIT_PX, nameSize * .84f);
            details.addView(type, new LinearLayout.LayoutParams(-1, -2));
            status = nativeText(parent);
            prepareLabel(status, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            status.setTextSize(TypedValue.COMPLEX_UNIT_PX, nameSize * .70f);
            status.setPadding(0, dp(context, 3), 0, 0);
            details.addView(status, new LinearLayout.LayoutParams(-1, -2));
            addView(details, new LinearLayout.LayoutParams(0, -1, .40f));
        }

        void bind(PhoneList.Phone phone, String notice, boolean selectable, boolean hasNext) {
            setEnabled(selectable);
            showSeparator = hasNext;
            invalidate();
            if (phone == null) {
                name.setText(notice);
                name.setTextSize(TypedValue.COMPLEX_UNIT_PX, nameSize * .88f);
                name.setSingleLine(false);
                name.setMaxLines(3);
                name.setTextColor(nativeColors);
                name.setEnabled(true);
                details.setVisibility(GONE);
                return;
            }

            name.setText(phone.name);
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, nameSize);
            name.setSingleLine(true);
            name.setEnabled(selectable);
            name.setTextColor(phone.current ? ColorStateList.valueOf(currentColor) : nativeColors);
            details.setVisibility(VISIBLE);
            type.setEnabled(selectable);
            status.setEnabled(selectable);
            type.setTextColor(phone.current ? ColorStateList.valueOf(nativeColors.getDefaultColor()) : nativeColors);
            status.setTextColor(phone.current ? ColorStateList.valueOf(currentColor) : nativeColors);

            type.setText(projection(phone));
            status.setVisibility(phone.type == 0 ? GONE : VISIBLE);
            status.setText(status(phone));
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            // ListView suppresses some dividers between disabled rows. Draw the factory separator consistently.
            if (showSeparator) {
                int inset = dp(getContext(), 10);
                separator.setBounds(inset, getHeight() - separatorHeight, getWidth() - inset, getHeight());
                separator.draw(canvas);
            }
        }

        private static void prepareLabel(TextView label, int gravity) {
            label.setBackground(null);
            label.setPadding(0, 0, 0, 0);
            label.setMinHeight(0);
            label.setMinimumHeight(0);
            label.setGravity(gravity);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setFocusable(false);
            label.setClickable(false);
        }
    }

    private static int connectedColor(Context context, int fallback) {
        try {
            // HKMC_BtSettings supplies the model/theme-specific color used for a connected phone.
            Resources settings = context.getPackageManager().getResourcesForApplication("com.android.btsettings");
            int color = settings.getIdentifier("connected_device_color", "color", "com.android.btsettings");
            if (color != 0) return settings.getColor(color);
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException unavailable) {
            // Other builds can use the platform's accent color for the current device.
        }
        try { return context.getResources().getColor(android.R.color.holo_blue_dark); }
        catch (Resources.NotFoundException unavailable) { return fallback; }
    }

    private static Drawable nativeSeparator(Context context) {
        Resources resources = context.getResources();
        int resource = resources.getIdentifier("co_bg_list_line", "drawable", "android");
        if (resource == 0) resource = resources.getIdentifier("divider_horizontal_popup", "drawable", "android");
        if (resource != 0) {
            try { return resources.getDrawable(resource); }
            catch (Resources.NotFoundException unavailable) { }
        }
        return new ColorDrawable(0x407f7f7f);
    }

    private static TextView nativeText(ViewGroup parent) {
        Context context = parent.getContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        Resources resources = context.getResources();
        int factoryRow = resources.getIdentifier("hkmc_select_dialog_item", "layout", "android");
        if (factoryRow != 0) {
            try {
                View view = inflater.inflate(factoryRow, parent, false);
                if (view instanceof TextView) return (TextView) view;
            } catch (RuntimeException incompatible) {
                // A different firmware can use a different list item layout.
            }
        }
        int itemLayout = android.R.layout.select_dialog_item;
        int itemAttribute = resources.getIdentifier("listItemLayout", "attr", "android");
        if (itemAttribute != 0) {
            TypedArray attrs = context.obtainStyledAttributes(null, new int[]{itemAttribute},
                    android.R.attr.alertDialogStyle, 0);
            itemLayout = attrs.getResourceId(0, itemLayout);
            attrs.recycle();
        }
        View view = inflater.inflate(itemLayout, parent, false);
        if (view instanceof TextView) return (TextView) view;
        return (TextView) inflater.inflate(android.R.layout.simple_list_item_1, parent, false);
    }
}
