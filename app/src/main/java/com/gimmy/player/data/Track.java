package com.gimmy.player.data;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity
public class Track {
    @PrimaryKey @NonNull public String uri = "";
    @NonNull public String title = "";
    @NonNull public String artist = "";
    @NonNull public String album = "";
    @NonNull public String genre = "";
    @NonNull public String folder = "";
    public String artwork;
    public long duration;
    public long size;

    public MediaItem mediaItem() {
        MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                .setTitle(title).setArtist(artist).setAlbumTitle(album);
        if (artwork != null) metadata.setArtworkUri(Uri.parse(artwork));
        return new MediaItem.Builder().setMediaId(uri).setUri(uri)
                .setRequestMetadata(new MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(uri)).build())
                .setMediaMetadata(metadata.build()).build();
    }
}
