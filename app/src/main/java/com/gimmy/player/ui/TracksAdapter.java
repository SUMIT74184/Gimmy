package com.gimmy.player.ui;

import android.graphics.drawable.GradientDrawable;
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
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.track_row, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Track track = getItem(position);
        holder.title.setText(track.title);
        holder.subtitle.setText((track.artist.isEmpty() ? "Unknown artist" : track.artist)
                + (track.duration > 0 ? "  ·  " + time(track.duration) : ""));
        art(holder.art, track.artwork == null ? null : Uri.parse(track.artwork));
        holder.itemView.setOnClickListener(view -> {
            int index = holder.getBindingAdapterPosition();
            if (index != RecyclerView.NO_POSITION) play.accept(index);
        });
        holder.options.setContentDescription("Options for " + track.title);
        holder.options.setOnClickListener(view -> options.accept(track));
    }

    static String time(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }

    /** Loads the artwork and washes its centre colour down from the top of the player. */
    static void playerArt(ImageView view, View panel, Uri uri) {
        Glide.with(view).asBitmap().disallowHardwareConfig().load(uri).placeholder(R.drawable.art_placeholder)
                .fallback(R.drawable.art_placeholder).error(R.drawable.art_placeholder)
                .into(new com.bumptech.glide.request.target.BitmapImageViewTarget(view) {
                    @Override protected void setResource(android.graphics.Bitmap image) {
                        super.setResource(image);
                        if (image == null) {
                            panel.setBackground(null);
                            return;
                        }
                        int color = image.getPixel(image.getWidth()/2, image.getHeight()/2)
                                | android.graphics.Color.BLACK;
                        int surface = MaterialColors.getColor(panel, com.google.android.material.R.attr.colorSurface);
                        panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{
                                ColorUtils.blendARGB(surface, color, 0.3f), surface}));
                    }
                });
    }

    static void art(ImageView view, Uri uri) {
        Glide.with(view).load(uri).placeholder(R.drawable.art_placeholder)
                .fallback(R.drawable.art_placeholder).error(R.drawable.art_placeholder).into(view);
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
