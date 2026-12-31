package com.gimmy.player.ui;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.gimmy.player.R;

/** The full-screen message for a wait that blocks everything else, such as signing in. */
final class Loading {
    private Loading() {}

    /** Shows the loading screen with this text, or hides it when the text is null. */
    static void show(Activity activity, String text) {
        View loading = activity.findViewById(R.id.loading);
        if (loading == null) {
            if (text == null) return;
            ViewGroup window = activity.findViewById(android.R.id.content);
            loading = activity.getLayoutInflater().inflate(R.layout.loading, window, false);
            window.addView(loading);
        }
        if (text != null) ((TextView) loading.findViewById(R.id.loading_text)).setText(text);
        loading.setVisibility(text == null ? View.GONE : View.VISIBLE);
        // Keeps TalkBack and the keyboard from reaching the screen behind it.
        ViewGroup parent = (ViewGroup) loading.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View other = parent.getChildAt(i);
            if (other != loading) other.setImportantForAccessibility(text == null
                    ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
    }
}
