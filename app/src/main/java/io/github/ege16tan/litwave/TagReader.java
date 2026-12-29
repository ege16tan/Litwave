package io.github.ege16tan.litwave;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads tags directly from audio files: ID3v1/ID3v2 (MP3, AAC), MP4 atoms (M4A),
 * FLAC metadata blocks and Ogg Vorbis/Opus comments. Pure Java, no Android classes.
 * Embedded lyrics (ID3 USLT/SYLT, Vorbis LYRICS/UNSYNCEDLYRICS/SYNCEDLYRICS, MP4 (c)lyr)
 * are read on demand through {@link #readLyrics(File)}.
 */
public final class TagReader {

    private static final int MAX_LYRICS_BYTES = 2 * 1024 * 1024;
    private static final Charset ISO = StandardCharsets.ISO_8859_1;
    private static final Charset UTF8 = StandardCharsets.UTF_8;
    private static final Charset UTF16 = StandardCharsets.UTF_16;
    private static final Charset UTF16BE = StandardCharsets.UTF_16BE;

    private static final String[] GENRES = {
            "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
            "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock",
            "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack",
            "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance",
            "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
            "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop",
            "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic",
            "Pop-Folk", "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta",
            "Top 40", "Christian Rap", "Pop/Funk", "Jungle", "Native American", "Cabaret",
            "New Wave", "Psychadelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal",
            "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock"
    };

    private TagReader() {
    }

    static AudioTags read(File file) {
        AudioTags tags = new AudioTags();
        if (file == null || !file.isFile()) {
            return tags;
        }
        try {
            readInto(file, tags, null);
        } catch (Exception ignored) {
        }
        return tags;
    }

    /**
     * Reads embedded lyrics from an audio file. Returns LRC text when the file has synced
     * lyrics (ID3 SYLT, Vorbis SYNCEDLYRICS), otherwise plain lyrics text (ID3 USLT,
     * Vorbis LYRICS/UNSYNCEDLYRICS, MP4 (c)lyr). Returns an empty string when no lyrics are
     * embedded or the file cannot be read. AudioTags is not filled here, so MetadataCache
     * never stores lyrics.
     */
    public static String readLyrics(File file) {
        if (file == null || !file.isFile()) return "";
        try {
            LyricsSink sink = new LyricsSink();
            readInto(file, null, sink);
            return sink.best();
        } catch (Exception e) {
            return "";
        }
    }

    private static void readInto(File file, AudioTags tags, LyricsSink sink) {
        byte[] head = new byte[12];
        int headLen;
        try {
            headLen = readAt(file, 0, head);
        } catch (Exception e) {
            headLen = 0;
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (tags != null) tags.format = formatFor(name, head, headLen);
        if (startsWith(head, headLen, 0, "fLaC") || name.endsWith(".flac")) {
            readFlac(file, tags, sink);
        } else if (startsWith(head, headLen, 0, "OggS")
                || name.endsWith(".ogg") || name.endsWith(".oga") || name.endsWith(".opus")) {
            readOgg(file, tags, sink);
        } else if ((headLen >= 8 && head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p')
                || name.endsWith(".m4a") || name.endsWith(".m4b") || name.endsWith(".mp4")) {
            readMp4(file, tags, sink);
        } else if (startsWith(head, headLen, 0, "ID3") || name.endsWith(".mp3") || name.endsWith(".aac")) {
            readId3v2(file, tags, sink);
            if (tags != null && name.endsWith(".mp3")) {
                readId3v1(file, tags);
            }
        }
    }

    /** Collects embedded lyrics: the first non-empty synced text wins over plain text. */
    private static final class LyricsSink {
        private String synced = "";
        private String plain = "";

        void offerSynced(String text) {
            String clean = cleanLyricsText(text);
            if (synced.isEmpty() && !clean.isEmpty()) {
                synced = limitBytes(clean, MAX_LYRICS_BYTES);
            }
        }

        void offerPlain(String text) {
            String clean = cleanLyricsText(text);
            if (plain.isEmpty() && !clean.isEmpty()) {
                plain = limitBytes(clean, MAX_LYRICS_BYTES);
            }
        }

        String best() {
            return !synced.isEmpty() ? synced : plain;
        }
    }

    static String formatFromName(String path) {
        if (path == null) return "";
        int dot = path.lastIndexOf('.');
        String ext = dot >= 0 ? path.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        switch (ext) {
            case "mp3": return "MP3";
            case "m4a": case "m4b": case "mp4": return "M4A";
            case "flac": return "FLAC";
            case "ogg": case "oga": case "opus": return "OGG";
            case "aac": return "AAC";
            case "wav": return "WAV";
            default: return ext.isEmpty() ? "" : ext.toUpperCase(Locale.ROOT);
        }
    }

    private static String formatFor(String name, byte[] h, int n) {
        if (startsWith(h, n, 0, "fLaC") || name.endsWith(".flac")) return "FLAC";
        if (startsWith(h, n, 0, "OggS") || name.endsWith(".ogg") || name.endsWith(".oga") || name.endsWith(".opus")) return "OGG";
        if ((n >= 8 && h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p')
                || name.endsWith(".m4a") || name.endsWith(".m4b") || name.endsWith(".mp4")) return "M4A";
        if (name.endsWith(".mp3")) return "MP3";
        if (name.endsWith(".aac")) return "AAC";
        if (startsWith(h, n, 0, "RIFF")) return "WAV";
        if (startsWith(h, n, 0, "ID3")) return "MP3";
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1).toUpperCase(Locale.ROOT) : "";
    }

    // ---------------------------------------------------------------- ID3v2

    private static void readId3v2(File file, AudioTags tags, LyricsSink sink) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long fileLen = raf.length();
            if (fileLen < 10) return;
            byte[] h = new byte[10];
            raf.readFully(h);
            if (h[0] != 'I' || h[1] != 'D' || h[2] != '3') return;
            int major = h[3] & 0xFF;
            int flags = h[5] & 0xFF;
            int size = syncsafe(h, 6);
            if (major < 2 || major > 4 || size <= 0 || size > 32 * 1024 * 1024) return;
            if (10L + size > fileLen) {
                size = (int) (fileLen - 10);
                if (size <= 0) return;
            }
            byte[] data = new byte[size];
            raf.readFully(data);
            if ((flags & 0x80) != 0) data = deUnsync(data);

            int pos = 0;
            if ((flags & 0x40) != 0 && major >= 3) {
                if (data.length >= 4) {
                    pos = major == 4 ? syncsafe(data, 0) : 4 + (int) be32(data, 0);
                }
                if (pos < 0 || pos > data.length) pos = 0;
            }

            while (pos < data.length) {
                if (major == 2) {
                    if (pos + 6 > data.length) break;
                    String id = new String(data, pos, 3, ISO);
                    if (id.charAt(0) == 0) break;
                    int fsize = ((data[pos + 3] & 0xFF) << 16) | ((data[pos + 4] & 0xFF) << 8) | (data[pos + 5] & 0xFF);
                    int off = pos + 6;
                    if (fsize <= 0 || off + fsize > data.length) break;
                    handleId3Frame(id, data, off, fsize, tags, sink);
                    pos = off + fsize;
                } else {
                    if (pos + 10 > data.length) break;
                    String id = new String(data, pos, 4, ISO);
                    if (!isFrameId(id)) break;
                    long fsizeLong = major == 4 ? syncsafe(data, pos + 4) : be32(data, pos + 4);
                    int fflags = ((data[pos + 8] & 0xFF) << 8) | (data[pos + 9] & 0xFF);
                    if (fsizeLong <= 0 || fsizeLong > data.length - pos - 10) break;
                    int fsize = (int) fsizeLong;
                    int off = pos + 10;
                    boolean skip = false;
                    if (major == 3) {
                        if ((fflags & 0xC0) != 0) skip = true;
                    } else {
                        if ((fflags & 0x0C) != 0) skip = true;
                        if ((fflags & 0x0040) != 0) {
                            off += 1;
                            fsize -= 1;
                        }
                        if ((fflags & 0x0001) != 0) {
                            off += 4;
                            fsize -= 4;
                        }
                    }
                    if (!skip && fsize > 0 && off >= 0 && off + fsize <= data.length) {
                        if (major == 4 && (fflags & 0x0002) != 0) {
                            byte[] sub = new byte[fsize];
                            System.arraycopy(data, off, sub, 0, fsize);
                            sub = deUnsync(sub);
                            handleId3Frame(id, sub, 0, sub.length, tags, sink);
                        } else {
                            handleId3Frame(id, data, off, fsize, tags, sink);
                        }
                    }
                    pos += 10 + (int) fsizeLong;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isFrameId(String id) {
        if (id.length() != 4) return false;
        for (int i = 0; i < 4; i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
            if (!ok) return false;
        }
        return true;
    }

    private static void handleId3Frame(String id, byte[] data, int off, int len, AudioTags tags, LyricsSink sink) {
        if (id.equals("USLT") || id.equals("USL")) {
            if (sink != null) sink.offerPlain(decodeId3Lyrics(data, off, len));
            return;
        }
        if (id.equals("SYLT") || id.equals("SLT")) {
            if (sink != null) sink.offerSynced(decodeId3SyncedLyrics(data, off, len));
            return;
        }
        if (tags == null) return;
        switch (id) {
            case "TIT2": case "TT2":
                if (tags.title.isEmpty()) tags.title = decodeId3Text(data, off, len);
                break;
            case "TPE1": case "TP1":
                if (tags.artist.isEmpty()) tags.artist = decodeId3Text(data, off, len);
                break;
            case "TALB": case "TAL":
                if (tags.album.isEmpty()) tags.album = decodeId3Text(data, off, len);
                break;
            case "TPE2": case "TP2":
                if (tags.albumArtist.isEmpty()) tags.albumArtist = decodeId3Text(data, off, len);
                break;
            case "TRCK": case "TRK":
                if (tags.track == 0) tags.track = parseNumber(decodeId3Text(data, off, len));
                break;
            case "TPOS": case "TPA":
                if (tags.disc == 0) tags.disc = parseNumber(decodeId3Text(data, off, len));
                break;
            case "TYER": case "TYE": case "TDRC": case "TDOR":
                if (tags.year == 0) tags.year = parseYear(decodeId3Text(data, off, len));
                break;
            case "TCON": case "TCO":
                if (tags.genre.isEmpty()) tags.genre = cleanGenre(decodeId3Text(data, off, len));
                break;
            default:
                break;
        }
    }

    private static String decodeId3Text(byte[] d, int off, int len) {
        if (len <= 1 || off < 0 || off + len > d.length) return "";
        int enc = d[off] & 0xFF;
        Charset cs;
        if (enc == 0) cs = ISO;
        else if (enc == 1) cs = UTF16;
        else if (enc == 2) cs = UTF16BE;
        else if (enc == 3) cs = UTF8;
        else cs = ISO;
        String raw = new String(d, off + 1, len - 1, cs);
        if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') raw = raw.substring(1);
        raw = raw.replace("\uFEFF", "");
        String[] parts = raw.split("\u0000");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            String t = p.trim();
            if (t.isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(t);
        }
        return sb.toString().trim();
    }

    private static Charset id3Charset(int enc) {
        switch (enc) {
            case 1: return UTF16;
            case 2: return UTF16BE;
            case 3: return UTF8;
            default: return ISO;
        }
    }

    private static int id3TerminatorSize(int enc) {
        return (enc == 1 || enc == 2) ? 2 : 1;
    }

    private static int findId3Terminator(byte[] d, int off, int end, int enc) {
        if (enc == 1 || enc == 2) {
            for (int i = off; i + 1 < end; i += 2) {
                if (d[i] == 0 && d[i + 1] == 0) return i;
            }
            return end;
        }
        for (int i = off; i < end; i++) {
            if (d[i] == 0) return i;
        }
        return end;
    }

    private static String decodeId3Raw(byte[] d, int off, int len, int enc) {
        if (len <= 0 || off < 0 || off + len > d.length) return "";
        String raw = new String(d, off, len, id3Charset(enc));
        if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') raw = raw.substring(1);
        return raw.replace("\uFEFF", "");
    }

    /** ID3v2 USLT/USL: encoding, language (3 bytes), descriptor, lyrics text. */
    private static String decodeId3Lyrics(byte[] d, int off, int len) {
        if (len <= 4 || off < 0 || off + len > d.length) return "";
        int enc = d[off] & 0xFF;
        if (enc > 3) enc = 0;
        int end = off + len;
        int p = off + 4;
        int term = findId3Terminator(d, p, end, enc);
        p = Math.min(end, term + id3TerminatorSize(enc));
        return cleanLyricsText(decodeId3Raw(d, p, end - p, enc));
    }

    /** ID3v2 SYLT/SLT synced lyrics with millisecond timestamps, converted to LRC text. */
    private static String decodeId3SyncedLyrics(byte[] d, int off, int len) {
        if (len <= 7 || off < 0 || off + len > d.length) return "";
        int enc = d[off] & 0xFF;
        if (enc > 3) enc = 0;
        int timeFormat = d[off + 4] & 0xFF;
        if (timeFormat != 2) return "";
        int end = off + len;
        int termSize = id3TerminatorSize(enc);
        int p = off + 6;
        int term = findId3Terminator(d, p, end, enc);
        p = Math.min(end, term + termSize);
        StringBuilder sb = new StringBuilder();
        while (p + termSize + 4 <= end) {
            int textEnd = findId3Terminator(d, p, end, enc);
            if (textEnd + termSize + 4 > end) break;
            String text = decodeId3Raw(d, p, textEnd - p, enc).replace('\n', ' ').trim();
            long ms = be32(d, textEnd + termSize);
            p = textEnd + termSize + 4;
            if (ms < 0 || ms > 24L * 60L * 60L * 1000L) continue;
            sb.append('[').append(formatLrcTime(ms)).append(']');
            if (!text.isEmpty()) sb.append(' ').append(text);
            sb.append('\n');
        }
        return cleanLyricsText(sb.toString());
    }

    private static String formatLrcTime(long ms) {
        long sec = ms / 1000L;
        long centis = (ms % 1000L) / 10L;
        return String.format(Locale.US, "%02d:%02d.%02d", sec / 60L, sec % 60L, centis);
    }

    private static String cleanLyricsText(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\uFEFF", "");
        int nul = s.indexOf('\u0000');
        if (nul >= 0) s = s.substring(0, nul);
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        return s.trim();
    }

    private static String limitBytes(String text, int maxBytes) {
        byte[] bytes = text.getBytes(UTF8);
        if (bytes.length <= maxBytes) return text;
        int end = maxBytes;
        while (end > 0 && (bytes[end] & 0xC0) == 0x80) end--;
        return new String(bytes, 0, end, UTF8).trim();
    }

    private static String cleanGenre(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("(")) {
            int close = s.indexOf(')');
            if (close > 1) {
                String num = s.substring(1, close);
                String rest = s.substring(close + 1).trim();
                if (!rest.isEmpty()) return rest;
                if (isDigits(num)) {
                    int idx = parseNumber(num);
                    if (idx >= 0 && idx < GENRES.length) return GENRES[idx];
                }
            }
        }
        if (isDigits(s)) {
            int idx = parseNumber(s);
            if (idx >= 0 && idx < GENRES.length) return GENRES[idx];
        }
        return s;
    }

    private static void readId3v1(File file, AudioTags tags) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long len = raf.length();
            if (len < 128) return;
            raf.seek(len - 128);
            byte[] b = new byte[128];
            raf.readFully(b);
            if (b[0] != 'T' || b[1] != 'A' || b[2] != 'G') return;
            if (tags.title.isEmpty()) tags.title = fixV1(b, 3, 30);
            if (tags.artist.isEmpty()) tags.artist = fixV1(b, 33, 30);
            if (tags.album.isEmpty()) tags.album = fixV1(b, 63, 30);
            if (tags.year == 0) tags.year = parseYear(fixV1(b, 93, 4));
            if (tags.track == 0 && b[125] == 0 && (b[126] & 0xFF) != 0) {
                tags.track = b[126] & 0xFF;
            }
            if (tags.genre.isEmpty()) {
                int g = b[127] & 0xFF;
                if (g < GENRES.length) tags.genre = GENRES[g];
            }
        } catch (Exception ignored) {
        }
    }

    private static String fixV1(byte[] b, int off, int len) {
        int end = off + len;
        while (end > off && (b[end - 1] == 0 || b[end - 1] == ' ')) end--;
        return new String(b, off, end - off, ISO).trim();
    }

    // ------------------------------------------------------------------- MP4

    private static void readMp4(File file, AudioTags tags, LyricsSink sink) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long total = raf.length();
            long pos = 0;
            while (pos + 8 <= total) {
                raf.seek(pos);
                long size = readU32(raf);
                byte[] tb = new byte[4];
                raf.readFully(tb);
                String type = new String(tb, ISO);
                long header = 8;
                if (size == 1) {
                    if (pos + 16 > total) break;
                    size = readU64(raf);
                    header = 16;
                } else if (size == 0) {
                    size = total - pos;
                }
                if (size < header || pos + size > total) break;
                if (type.equals("moov")) {
                    if (size > 64L * 1024 * 1024) break;
                    byte[] moov = new byte[(int) size];
                    raf.seek(pos);
                    raf.readFully(moov);
                    parseAtoms(moov, (int) header, moov.length, tags, sink, 0);
                    break;
                }
                pos += size;
            }
        } catch (Exception ignored) {
        }
    }

    private static void parseAtoms(byte[] b, int start, int end, AudioTags tags, LyricsSink sink, int depth) {
        if (depth > 8) return;
        int pos = start;
        while (pos + 8 <= end) {
            long size = be32(b, pos);
            String type = new String(b, pos + 4, 4, ISO);
            int header = 8;
            if (size == 1) {
                if (pos + 16 > end) break;
                size = be64(b, pos + 8);
                header = 16;
            } else if (size == 0) {
                size = end - pos;
            }
            if (size < header || size > end - pos) break;
            int dataStart = pos + header;
            int dataEnd = (int) (pos + size);
            if (type.equals("mvhd")) {
                if (tags != null) parseMvhd(b, dataStart, dataEnd, tags);
            } else if (type.equals("ilst")) {
                parseIlst(b, dataStart, dataEnd, tags, sink);
            } else if (type.equals("udta")) {
                parseAtoms(b, dataStart, dataEnd, tags, sink, depth + 1);
            } else if (type.equals("meta")) {
                parseAtoms(b, dataStart + 4, dataEnd, tags, sink, depth + 1);
            } else if (type.equals("moov")) {
                parseAtoms(b, dataStart, dataEnd, tags, sink, depth + 1);
            }
            pos = dataEnd;
        }
    }

    private static void parseMvhd(byte[] b, int start, int end, AudioTags tags) {
        if (end - start < 20) return;
        long timescale;
        long duration;
        if ((b[start] & 0xFF) == 1) {
            if (end - start < 32) return;
            timescale = be32(b, start + 20);
            duration = be64(b, start + 24);
        } else {
            timescale = be32(b, start + 12);
            duration = be32(b, start + 16);
        }
        if (timescale > 0 && duration > 0) {
            long ms = duration * 1000L / timescale;
            if (ms > 0) tags.durationMs = ms;
        }
    }

    private static void parseIlst(byte[] b, int start, int end, AudioTags tags, LyricsSink sink) {
        int pos = start;
        while (pos + 8 <= end) {
            long size = be32(b, pos);
            String type = new String(b, pos + 4, 4, ISO);
            if (size < 8 || size > end - pos) break;
            int itemEnd = (int) (pos + size);
            int p = pos + 8;
            while (p + 8 <= itemEnd) {
                long dsize = be32(b, p);
                String dtype = new String(b, p + 4, 4, ISO);
                if (dsize < 8 || dsize > itemEnd - p) break;
                if (dtype.equals("data") && dsize >= 16) {
                    handleIlstValue(type, b, p + 16, (int) dsize - 16, tags, sink);
                }
                p += (int) dsize;
            }
            pos = itemEnd;
        }
    }

    private static void handleIlstValue(String type, byte[] b, int off, int len, AudioTags tags, LyricsSink sink) {
        if ("\u00A9lyr".equals(type) || "\u00A9lrc".equals(type)) {
            if (sink != null) {
                String text = cleanLyricsText(utf8(b, off, len));
                if ("\u00A9lrc".equals(type)) sink.offerSynced(text);
                else sink.offerPlain(text);
            }
            return;
        }
        if (tags == null) return;
        switch (type) {
            case "\u00A9nam":
                if (tags.title.isEmpty()) tags.title = utf8(b, off, len);
                break;
            case "\u00A9ART":
                if (tags.artist.isEmpty()) tags.artist = utf8(b, off, len);
                break;
            case "aART":
                if (tags.albumArtist.isEmpty()) tags.albumArtist = utf8(b, off, len);
                break;
            case "\u00A9alb":
                if (tags.album.isEmpty()) tags.album = utf8(b, off, len);
                break;
            case "\u00A9gen":
                if (tags.genre.isEmpty()) tags.genre = utf8(b, off, len);
                break;
            case "\u00A9day":
                if (tags.year == 0) tags.year = parseYear(utf8(b, off, len));
                break;
            case "trkn":
                if (tags.track == 0 && len >= 4) tags.track = be16(b, off + 2);
                break;
            case "disk":
                if (tags.disc == 0 && len >= 4) tags.disc = be16(b, off + 2);
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------------ FLAC

    private static void readFlac(File file, AudioTags tags, LyricsSink sink) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long total = raf.length();
            if (total < 8) return;
            byte[] magic = new byte[4];
            raf.readFully(magic);
            if (!startsWith(magic, 4, 0, "fLaC")) return;
            long pos = 4;
            while (pos + 4 <= total) {
                raf.seek(pos);
                int h = raf.read();
                int b1 = raf.read();
                int b2 = raf.read();
                int b3 = raf.read();
                if (h < 0 || b1 < 0 || b2 < 0 || b3 < 0) break;
                boolean last = (h & 0x80) != 0;
                int type = h & 0x7F;
                long size = ((long) b1 << 16) | ((long) b2 << 8) | b3;
                long dataPos = pos + 4;
                if (dataPos + size > total) break;
                if (type == 0 && tags != null && size >= 18 && size <= 100) {
                    byte[] si = new byte[(int) size];
                    raf.seek(dataPos);
                    raf.readFully(si);
                    long v = be64(si, 10);
                    long sampleRate = v >>> 44;
                    long totalSamples = v & 0xFFFFFFFFFL;
                    if (sampleRate > 0 && totalSamples > 0) {
                        tags.durationMs = totalSamples * 1000L / sampleRate;
                    }
                } else if (type == 4 && size <= 16L * 1024 * 1024) {
                    byte[] vc = new byte[(int) size];
                    raf.seek(dataPos);
                    raf.readFully(vc);
                    parseVorbisComment(vc, 0, vc.length, tags, sink);
                }
                pos = dataPos + size;
                if (last) break;
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------- OGG

    private static void readOgg(File file, AudioTags tags, LyricsSink sink) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long total = raf.length();
            if (total < 27) return;
            int headLen = (int) Math.min(total, 1024 * 1024);
            byte[] buf = new byte[headLen];
            raf.seek(0);
            raf.readFully(buf);

            List<byte[]> packets = new ArrayList<>();
            ByteArrayOutputStream packet = new ByteArrayOutputStream();
            int pos = 0;
            while (pos + 27 <= buf.length && packets.size() < 2) {
                if (!(buf[pos] == 'O' && buf[pos + 1] == 'g' && buf[pos + 2] == 'g' && buf[pos + 3] == 'S')) break;
                int nsegs = buf[pos + 26] & 0xFF;
                int segTable = pos + 27;
                int dataStart = segTable + nsegs;
                if (dataStart > buf.length) break;
                int dataLen = 0;
                for (int i = 0; i < nsegs; i++) dataLen += buf[segTable + i] & 0xFF;
                if (dataStart + dataLen > buf.length) break;
                int dp = dataStart;
                for (int i = 0; i < nsegs && packets.size() < 2; i++) {
                    int segLen = buf[segTable + i] & 0xFF;
                    packet.write(buf, dp, segLen);
                    dp += segLen;
                    if (segLen < 255) {
                        packets.add(packet.toByteArray());
                        packet.reset();
                    }
                }
                pos = dataStart + dataLen;
            }

            int sampleRate = 0;
            if (!packets.isEmpty()) {
                byte[] p = packets.get(0);
                if (p.length >= 16 && p[0] == 0x01 && startsWith(p, p.length, 1, "vorbis")) {
                    sampleRate = (int) le32(p, 12);
                } else if (p.length >= 12 && startsWith(p, p.length, 0, "OpusHead")) {
                    sampleRate = 48000;
                }
            }
            if (packets.size() >= 2) {
                byte[] c = packets.get(1);
                if (startsWith(c, c.length, 1, "vorbis")) {
                    parseVorbisComment(c, 7, c.length, tags, sink);
                } else if (startsWith(c, c.length, 0, "OpusTags")) {
                    parseVorbisComment(c, 8, c.length, tags, sink);
                }
            }

            if (sampleRate > 0 && tags != null) {
                int tailLen = (int) Math.min(total, 65536);
                byte[] tail = new byte[tailLen];
                raf.seek(total - tailLen);
                raf.readFully(tail);
                for (int i = tailLen - 27; i >= 0; i--) {
                    if (tail[i] == 'O' && tail[i + 1] == 'g' && tail[i + 2] == 'g' && tail[i + 3] == 'S'
                            && (tail[i + 4] & 0xFF) == 0) {
                        long granule = le64(tail, i + 6);
                        if (granule > 0) {
                            tags.durationMs = granule * 1000L / sampleRate;
                            break;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void parseVorbisComment(byte[] b, int off, int end, AudioTags tags, LyricsSink sink) {
        if (off < 0 || off + 4 > end) return;
        long vendorLen = le32(b, off);
        long p = off + 4 + vendorLen;
        if (vendorLen < 0 || p + 4 > end) return;
        long count = le32(b, (int) p);
        p += 4;
        if (count < 0 || count > 10000) count = Math.min(Math.max(count, 0), 10000);
        for (long i = 0; i < count && p + 4 <= end; i++) {
            long vlen = le32(b, (int) p);
            p += 4;
            if (vlen < 0 || vlen > end - p) break;
            String entry = new String(b, (int) p, (int) vlen, UTF8);
            p += vlen;
            int eq = entry.indexOf('=');
            if (eq <= 0) continue;
            String key = entry.substring(0, eq).trim().toUpperCase(Locale.ROOT);
            String value = entry.substring(eq + 1).trim();
            if (value.isEmpty()) continue;
            if (sink != null) {
                if ("SYNCEDLYRICS".equals(key)) {
                    sink.offerSynced(value);
                    continue;
                }
                if ("LYRICS".equals(key) || "UNSYNCEDLYRICS".equals(key)) {
                    sink.offerPlain(value);
                    continue;
                }
            }
            if (tags == null) continue;
            switch (key) {
                case "TITLE":
                    if (tags.title.isEmpty()) tags.title = value;
                    break;
                case "ARTIST":
                    tags.artist = appendTag(tags.artist, value);
                    break;
                case "ALBUM":
                    if (tags.album.isEmpty()) tags.album = value;
                    break;
                case "ALBUMARTIST":
                case "ALBUM ARTIST":
                case "ENSEMBLE":
                    if (tags.albumArtist.isEmpty()) tags.albumArtist = value;
                    break;
                case "TRACKNUMBER":
                case "TRACK":
                    if (tags.track == 0) tags.track = parseNumber(value);
                    break;
                case "DISCNUMBER":
                case "DISC":
                    if (tags.disc == 0) tags.disc = parseNumber(value);
                    break;
                case "DATE":
                case "YEAR":
                    if (tags.year == 0) tags.year = parseYear(value);
                    break;
                case "GENRE":
                    if (tags.genre.isEmpty()) tags.genre = value;
                    break;
                default:
                    break;
            }
        }
    }

    private static String appendTag(String current, String value) {
        if (current == null || current.isEmpty()) return value;
        if (current.equals(value)) return current;
        return current + ", " + value;
    }

    // ---------------------------------------------------------------- helpers

    private static int readAt(File file, long pos, byte[] buf) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (pos >= raf.length()) return 0;
            raf.seek(pos);
            int total = 0;
            while (total < buf.length) {
                int n = raf.read(buf, total, buf.length - total);
                if (n < 0) break;
                total += n;
            }
            return total;
        }
    }

    private static long readU32(RandomAccessFile raf) throws IOException {
        byte[] b = new byte[4];
        raf.readFully(b);
        return be32(b, 0);
    }

    private static long readU64(RandomAccessFile raf) throws IOException {
        byte[] b = new byte[8];
        raf.readFully(b);
        return be64(b, 0);
    }

    private static boolean startsWith(byte[] b, int len, int off, String s) {
        if (b == null || off < 0 || len < off + s.length()) return false;
        for (int i = 0; i < s.length(); i++) {
            if ((b[off + i] & 0xFF) != s.charAt(i)) return false;
        }
        return true;
    }

    private static int syncsafe(byte[] b, int o) {
        return ((b[o] & 0x7F) << 21) | ((b[o + 1] & 0x7F) << 14) | ((b[o + 2] & 0x7F) << 7) | (b[o + 3] & 0x7F);
    }

    private static int be16(byte[] b, int o) {
        return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
    }

    private static long be32(byte[] b, int o) {
        return ((long) (b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static long be64(byte[] b, int o) {
        long v = 0;
        for (int i = 0; i < 8; i++) v = (v << 8) | (b[o + i] & 0xFFL);
        return v;
    }

    private static long le32(byte[] b, int o) {
        return (b[o] & 0xFFL) | ((b[o + 1] & 0xFFL) << 8) | ((b[o + 2] & 0xFFL) << 16) | ((b[o + 3] & 0xFFL) << 24);
    }

    private static long le64(byte[] b, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (b[o + i] & 0xFFL);
        return v;
    }

    private static byte[] deUnsync(byte[] in) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
        for (int i = 0; i < in.length; i++) {
            out.write(in[i]);
            if ((in[i] & 0xFF) == 0xFF && i + 1 < in.length && in[i + 1] == 0x00) i++;
        }
        return out.toByteArray();
    }

    private static String utf8(byte[] b, int off, int len) {
        if (len <= 0 || off < 0 || off + len > b.length) return "";
        return new String(b, off, len, UTF8).replace("\u0000", "").trim();
    }

    private static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static int parseNumber(String s) {
        if (s == null) return 0;
        int i = 0;
        while (i < s.length() && !Character.isDigit(s.charAt(i))) i++;
        int v = 0;
        int digits = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i)) && digits < 6) {
            v = v * 10 + (s.charAt(i) - '0');
            i++;
            digits++;
        }
        return v;
    }

    private static int parseYear(String s) {
        if (s == null) return 0;
        int i = 0;
        while (i < s.length() && !Character.isDigit(s.charAt(i))) i++;
        int v = 0;
        int digits = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i)) && digits < 4) {
            v = v * 10 + (s.charAt(i) - '0');
            i++;
            digits++;
        }
        return digits == 4 ? v : 0;
    }
}
