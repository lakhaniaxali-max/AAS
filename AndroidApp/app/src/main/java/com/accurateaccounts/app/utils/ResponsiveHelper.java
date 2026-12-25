package com.accurateaccounts.app.utils;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.accurateaccounts.app.R;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * Helper for adapting dialogs, bottom sheets, and RecyclerView layouts
 * across compact phones, standard phones, landscape screens, foldables, and tablets.
 */
public final class ResponsiveHelper {

    private static final int MAX_DIALOG_WIDTH_DP = 540;
    private static final int MAX_LIST_DIALOG_HEIGHT_DP = 680;

    private ResponsiveHelper() {}

    /**
     * Configures a transparent-background Dialog with screen-responsive width (capped on tablets)
     * and optional dynamic height (for scrollable viewer/list dialogs).
     */
    public static void configureDialog(Dialog dialog, Context context, boolean fillHeightProportionally) {
        if (dialog == null || context == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;

        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        float density = metrics.density;
        int maxDialogWidthPx = (int) (MAX_DIALOG_WIDTH_DP * density);
        int width = Math.min((int) (metrics.widthPixels * 0.92f), maxDialogWidthPx);

        if (fillHeightProportionally) {
            int maxHeightPx = (int) (MAX_LIST_DIALOG_HEIGHT_DP * density);
            int height = Math.min((int) (metrics.heightPixels * 0.85f), maxHeightPx);
            window.setLayout(width, height);
        } else {
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /**
     * Expands BottomSheetDialog and caps width on tablets/landscape so sheets stay legible.
     */
    public static void configureBottomSheet(BottomSheetDialog bottomSheet, Context context) {
        if (bottomSheet == null || context == null) return;
        Window window = bottomSheet.getWindow();
        if (window == null) return;

        View sheet = window.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet != null) {
            sheet.setBackgroundResource(android.R.color.transparent);
            BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            behavior.setSkipCollapsed(true);
        }

        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int maxSheetWidthPx = (int) (MAX_DIALOG_WIDTH_DP * metrics.density);
        if (metrics.widthPixels > maxSheetWidthPx) {
            window.setLayout(maxSheetWidthPx, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    /**
     * Returns a LinearLayoutManager on narrow portrait phones or a GridLayoutManager on
     * landscape phones, foldables, and tablets according to @integer/grid_span_count.
     */
    public static RecyclerView.LayoutManager createResponsiveLayoutManager(Context context) {
        if (context == null) return null;
        int spanCount = context.getResources().getInteger(R.integer.grid_span_count);
        if (spanCount > 1) {
            return new GridLayoutManager(context, spanCount);
        }
        return new LinearLayoutManager(context);
    }
}
