package io.github.ege16tan.litwave.lyrics;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Small LRCLIB client (https://lrclib.net). Uses plain HttpURLConnection and
 * org.json (both part of Android). No API key, no external libraries.
 */
final class LrclibClient {

    static final int STATUS_FOUND = 0;
    static final int STATUS_NOT_FOUND = 1;
    static final int STATUS_NETWORK_ERROR = 2;

    private static final String ENDPOINT = "https://lrclib.net/api/search";
    private static final String USER_AGENT = "Litwave/1.0 (https://github.com/ege16tan/Litwave)";
    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int READ_TIMEOUT_MS = 8000;
    private static final int MAX_BODY_BYTES = 2 * 1024 * 1024;
    private static final Pattern BRACKETS = Pattern.compile("\\s*[\\(\\[].*?[\\)\\]]");

    static final class Result {
        final int status;
        final String text;
        final String trackName;
        final String artistName;

        private Result(int status, String text, String trackName, String artistName) {
            this.status = status;
            this.text = text;
            this.trackName = trackName == null ? "" : trackName;
            this.artistName = artistName == null ? "" : artistName;
        }

        boolean isFound() {
            return status == STATUS_FOUND;
        }

        boolean isNotFound() {
            return status == STATUS_NOT_FOUND;
        }

        boolean isNetworkError() {
            return status == STATUS_NETWORK_ERROR;
        }
    }

    private static final class Candidate {
        final int score;
        final int order;
        final String text;
        final String trackName;
        final String artistName;

        Candidate(int score, int order, String text, String trackName, String artistName) {
            this.score = score;
            this.order = order;
            this.text = text;
            this.trackName = trackName;
            this.artistName = artistName;
        }
    }

    private static final class HttpOutcome {
        final JSONArray items;
        final boolean networkError;

        private HttpOutcome(JSONArray items, boolean networkError) {
            this.items = items;
            this.networkError = networkError;
        }

        static HttpOutcome ok(JSONArray items) {
            return new HttpOutcome(items, false);
        }

        static HttpOutcome empty() {
            return new HttpOutcome(new JSONArray(), false);
        }

        static HttpOutcome error() {
            return new HttpOutcome(null, true);
        }
    }

    private LrclibClient() {
    }

    static Result found(String text, String trackName, String artistName) {
        return new Result(STATUS_FOUND, text, trackName, artistName);
    }

    static Result notFound() {
        return new Result(STATUS_NOT_FOUND, null, "", "");
    }

    static Result networkError() {
        return new Result(STATUS_NETWORK_ERROR, null, "", "");
    }

    /**
     * Searches LRCLIB for lyrics of the given track. Never throws. When no usable
     * match is found with the artist, the search is retried once without artist.
     */
    static Result search(String trackName, String artistName, long durationMs) {
        String title = trackName == null ? "" : trackName.trim();
        if (title.isEmpty()) return notFound();
        String artist = artistName == null ? "" : artistName.trim();
        boolean useArtist = isUsableArtist(artist);

        if (useArtist) {
            HttpOutcome first = fetch(title, artist);
            if (first.networkError) return networkError();
            Result picked = pick(first.items, title, artist, durationMs);
            if (picked != null) return picked;
        }
        HttpOutcome second = fetch(title, null);
        if (second.networkError) return networkError();
        Result picked = pick(second.items, title, useArtist ? artist : "", durationMs);
        return picked != null ? picked : notFound();
    }

    private static HttpOutcome fetch(String title, String artist) {
        HttpURLConnection conn = null;
        try {
            StringBuilder url = new StringBuilder(ENDPOINT);
            url.append("?track_name=").append(encode(title));
            if (artist != null && !artist.trim().isEmpty()) {
                url.append("&artist_name=").append(encode(artist.trim()));
            }
            conn = (HttpURLConnection) new URL(url.toString()).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code == 404) return HttpOutcome.empty();
            if (code != 200) return HttpOutcome.error();
            byte[] body;
            try (InputStream in = conn.getInputStream()) {
                body = readLimited(in, MAX_BODY_BYTES);
            }
            if (body == null) return HttpOutcome.error();
            JSONArray array = new JSONArray(new String(body, StandardCharsets.UTF_8));
            return HttpOutcome.ok(array);
        } catch (Exception e) {
            return HttpOutcome.error();
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static Result pick(JSONArray items, String songTitle, String songArtist, long durationMs) {
        if (items == null || items.length() == 0) return null;
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null) continue;
            if (o.optBoolean("instrumental", false)) continue;

            String synced = optText(o, "syncedLyrics");
            String plain = optText(o, "plainLyrics");
            boolean hasSynced = !synced.trim().isEmpty();
            String text = hasSynced ? synced : plain;
            if (text.trim().isEmpty()) continue;
            text = normalizeText(text);
            if (!looksUsable(text)) continue;
            if (parseText(text) == null) continue;

            String candTitle = optText(o, "trackName").trim();
            String candArtist = optText(o, "artistName").trim();
            double dur = optDouble(o, "duration");

            int score = hasSynced ? 600 : 0;
            if (durationMs > 0 && !Double.isNaN(dur) && dur > 0) {
                double diff = Math.abs(dur - durationMs / 1000.0);
                if (diff <= 2) score += 500;
                else if (diff <= 5) score += 400;
                else if (diff <= 10) score += 250;
                else if (diff > 20) score -= 400;
            }
            if (!songArtist.isEmpty() && !candArtist.isEmpty()) {
                if (candArtist.equalsIgnoreCase(songArtist)) {
                    score += 300;
                } else {
                    String a = normalize(candArtist);
                    String b = normalize(songArtist);
                    if (!a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a))) {
                        score += 150;
                    }
                }
            }
            String st = normalizeTrack(songTitle);
            String ct = normalizeTrack(candTitle);
            if (!st.isEmpty() && !ct.isEmpty()) {
                if (ct.equals(st)) score += 100;
                else if (ct.contains(st)) score += 40;
            }
            candidates.add(new Candidate(score, i, text, candTitle, candArtist));
        }
        if (candidates.isEmpty()) return null;
        Collections.sort(candidates, (a, b) -> {
            if (a.score != b.score) return Integer.compare(b.score, a.score);
            return Integer.compare(a.order, b.order);
        });
        Candidate best = candidates.get(0);
        return found(best.text, best.trackName, best.artistName);
    }

    private static boolean isUsableArtist(String artist) {
        if (artist == null) return false;
        String a = artist.trim().toLowerCase(Locale.ROOT);
        if (a.isEmpty()) return false;
        return !(a.equals("unbekannter interpret")
                || a.equals("unbekannt")
                || a.equals("unknown artist")
                || a.equals("unknown")
                || a.equals("<unknown>"));
    }

    private static String optText(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) return "";
        String value = o.optString(key, "");
        return value == null ? "" : value;
    }

    private static double optDouble(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) return Double.NaN;
        try {
            double v = o.optDouble(key, Double.NaN);
            return Double.isNaN(v) ? Double.NaN : v;
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    private static String normalizeText(String text) {
        String s = text;
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        return s;
    }

    private static boolean looksUsable(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("<br") || lower.contains("</") || lower.contains("&#") || lower.contains("&amp;")) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i))) return true;
        }
        return false;
    }

    private static Lyrics parseText(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        Lyrics timed = LrcParser.parse(text);
        Lyrics result = timed;
        if (result == null || result.isEmpty()) {
            result = LrcParser.parsePlain(text);
        }
        if (result == null || result.isEmpty()) return null;
        return result;
    }

    private static String normalizeTrack(String value) {
        if (value == null) return "";
        String s = BRACKETS.matcher(value).replaceAll(" ");
        return normalize(s);
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > max) return null;
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
