package io.github.ege16tan.litwave;

import java.io.Serializable;

public class Song implements Serializable {
    private static final long serialVersionUID = 1L;

    public final long id;
    public final String title;
    public final String artist;
    public final String album;
    public final String folderName;
    public final String folderPath;
    public final String path;
    public final long durationMs;
    public final long albumId;

    public Song(long id, String title, String artist, String album, String folderName, String folderPath, String path, long durationMs, long albumId) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.folderName = folderName;
        this.folderPath = folderPath;
        this.path = path;
        this.durationMs = durationMs;
        this.albumId = albumId;
    }
}
