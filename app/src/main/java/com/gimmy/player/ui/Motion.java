package com.gimmy.player.ui;

import android.text.TextUtils;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;
import com.gimmy.player.R;

/** Short shared animations. They follow the system animation scale, so “Remove animations” makes them instant. */
final class Motion {
    static final int OUT = 90;
    static final int IN = 220;
    private static final float SMALL = 0.96f;
    private static final Interpolator LEAVE = new PathInterpolator(0.4f, 0f, 1f, 1f);
    private static final Interpolator ARRIVE = new PathInterpolator(0f, 0f, 0.2f, 1f);

    private Motion() {}

    /** Draws a page of overlapping views once into a layer, so each frame only blends it. Labels and art skip that. */
    private static ViewPropertyAnimator fade(View view, float alpha, int duration, Interpolator easing) {
        ViewPropertyAnimator fade = view.animate().alpha(alpha).setDuration(duration).setInterpolator(easing);
        return view.isLaidOut() && view.hasOverlappingRendering() ? fade.withLayer() : fade;
    }

    /** Fades a view out, then runs the change to make while it is hidden. A newer animation drops the change. */
    static void out(View view, Runnable hidden) {
        fade(view, 0f, OUT, LEAVE).withEndAction(hidden);
    }

    /** Fades a view back in. */
    static void in(View view) {
        fade(view, 1f, IN, ARRIVE);
    }

    /** Fades a hidden view in while it grows to full size. */
    static void arrive(View view) {
        view.setScaleX(SMALL);
        view.setScaleY(SMALL);
        fade(view, 1f, IN, ARRIVE).scaleX(1f).scaleY(1f);
    }

    /** Shows a view by fading it up into place, or fades it back down and removes it from the layout. */
    static void show(View view, boolean visible, boolean animate) {
        Object target = view.getTag(R.id.motion_target);
        boolean current = target == null ? view.getVisibility() == View.VISIBLE : (Boolean) target;
        view.setTag(R.id.motion_target, visible);
        if (!animate) {
            view.animate().cancel();
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
            return;
        }
        if (visible == current) return;
        float distance = 16 * view.getResources().getDisplayMetrics().density;
        if (visible) {
            if (view.getVisibility() != View.VISIBLE) {
                view.setAlpha(0f);
                view.setTranslationY(distance);
                view.setVisibility(View.VISIBLE);
            }
            fade(view, 1f, IN, ARRIVE).translationY(0f);
        } else {
            fade(view, 0f, OUT, LEAVE).translationY(distance).withEndAction(() -> view.setVisibility(View.GONE));
        }
    }

    /** Crossfades a label to new text. Repeating the same text does nothing. */
    static void text(TextView view, CharSequence text) {
        if (TextUtils.equals(text, (CharSequence) view.getTag(R.id.motion_target))) return;
        view.setTag(R.id.motion_target, text);
        if (view.length() == 0 || !view.isShown()) {
            view.animate().cancel();
            view.setAlpha(1f);
            view.setText(text);
            return;
        }
        out(view, () -> {
            view.setText(text);
            in(view);
        });
    }
}
