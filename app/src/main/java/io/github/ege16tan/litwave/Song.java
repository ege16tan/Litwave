package io.github.ege16tan.litwave;

import java.io.Serializable;

public class Song implements Serializable {
    private static final long serialVersionUID = 2L;

    public long id;
    public String title = "";
    public String artist = "";
    public String album = "";
    public String albumArtist = "";
    public String folderName = "";
    public String folderPath = "";
    public String path = "";
    public String genre = "";
    public String format = "";
    public long durationMs;
    public long albumId;
    public long dateAdded;
    public long fileSize;
    public long modified;
    public int track;
    public int disc;
    public int year;
}
