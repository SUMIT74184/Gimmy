package com.gimmy.player.ui;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.resource.bitmap.BitmapTransitionOptions;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.bumptech.glide.request.target.BitmapImageViewTarget;
import com.bumptech.glide.request.transition.Transition;
import com.gimmy.player.R;
import com.gimmy.player.data.Track;
import com.google.android.material.color.MaterialColors;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class TracksAdapter extends ListAdapter<Track, TracksAdapter.Holder> {
    private final IntConsumer play;
    private final Consumer<Track> options;

    TracksAdapter(IntConsumer play, Consumer<Track> options) {
        super(new DiffUtil.ItemCallback<>() {
            @Override public boolean areItemsTheSame(@NonNull Track first, @NonNull Track second) {
                return first.uri.equals(second.uri);
            }

            @Override public boolean areContentsTheSame(@NonNull Track first, @NonNull Track second) {
                return first.title.equals(second.title) && first.artist.equals(second.artist)
                        && first.duration == second.duration && Objects.equals(first.artwork, second.artwork);
            }
        });
        this.play = play;
        this.options = options;
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        Holder holder = new Holder(
                LayoutInflater.from(parent.getContext()).inflate(R.layout.track_row, parent, false));
        holder.itemView.setOnClickListener(view -> {
            int index = holder.getBindingAdapterPosition();
            if (index != RecyclerView.NO_POSITION) play.accept(index);
        });
        holder.options.setOnClickListener(view -> {
            int index = holder.getBindingAdapterPosition();
            if (index != RecyclerView.NO_POSITION) options.accept(getItem(index));
        });
        return holder;
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Track track = getItem(position);
        holder.title.setText(track.title);
        holder.subtitle.setText((track.artist.isEmpty() ? "Unknown artist" : track.artist)
                + (track.duration > 0 ? "  ·  " + time(track.duration) : ""));
        art(holder.art, track.artwork == null ? null : Uri.parse(track.artwork));
        holder.options.setContentDescription("Options for " + track.title);
    }

    static String time(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }

    /**
     * Shows a track's artwork in the player. Artwork that is already on screen fades out first and the new one fades
     * in once it has loaded, so the placeholder does not flash between tracks.
     */
    static void playerArt(ImageView view, View panel, Uri uri) {
        if (view.isLaidOut()) Motion.out(view, () -> {
            if (view.isAttachedToWindow()) loadPlayerArt(view, panel, uri);
        });
        else loadPlayerArt(view, panel, uri);
    }

    private static void loadPlayerArt(ImageView view, View panel, Uri uri) {
        boolean replacing = view.getAlpha() < 1f;
        RequestBuilder<Bitmap> request = Glide.with(view).asBitmap().disallowHardwareConfig().load(uri).centerCrop()
                .placeholder(R.drawable.art_placeholder).fallback(R.drawable.art_placeholder)
                .error(R.drawable.art_placeholder);
        if (!replacing && ValueAnimator.areAnimatorsEnabled())
            request = request.transition(BitmapTransitionOptions.withCrossFade(Motion.IN));
        request.into(new BitmapImageViewTarget(view) {
            @Override public void onResourceReady(@NonNull Bitmap image, Transition<? super Bitmap> transition) {
                super.onResourceReady(image, transition);
                int color = image.getPixel(image.getWidth() / 2, image.getHeight() / 2) | Color.BLACK;
                int surface = MaterialColors.getColor(panel, com.google.android.material.R.attr.colorSurface);
                wash(panel, new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{ColorUtils.blendARGB(surface, color, 0.3f), surface}));
                if (replacing) Motion.arrive(view);
            }

            @Override public void onLoadFailed(Drawable error) {
                super.onLoadFailed(error);
                wash(panel, new ColorDrawable(
                        MaterialColors.getColor(panel, com.google.android.material.R.attr.colorSurface)));
                if (replacing) Motion.arrive(view);
            }
        });
    }

    /** Blends the player background into the artwork's centre colour, washed down from the top. */
    private static void wash(View panel, Drawable next) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            panel.setBackground(next);
            return;
        }
        Drawable current = panel.getBackground();
        if (current instanceof TransitionDrawable) current = ((TransitionDrawable) current).getDrawable(1);
        if (current == null) current = new ColorDrawable(
                MaterialColors.getColor(panel, com.google.android.material.R.attr.colorSurface));
        TransitionDrawable blend = new TransitionDrawable(new Drawable[]{current, next});
        panel.setBackground(blend);
        blend.startTransition(Motion.IN);
    }

    static void art(ImageView view, Uri uri) {
        RequestBuilder<Drawable> request = Glide.with(view).load(uri).placeholder(R.drawable.art_placeholder)
                .fallback(R.drawable.art_placeholder).error(R.drawable.art_placeholder);
        if (ValueAnimator.areAnimatorsEnabled())
            request = request.transition(DrawableTransitionOptions.withCrossFade(Motion.IN));
        request.into(view);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final TextView options;
        final ImageView art;

        Holder(View row) {
            super(row);
            title = row.findViewById(R.id.title);
            subtitle = row.findViewById(R.id.subtitle);
            options = row.findViewById(R.id.track_options);
            art = row.findViewById(R.id.art);
        }
    }
}
