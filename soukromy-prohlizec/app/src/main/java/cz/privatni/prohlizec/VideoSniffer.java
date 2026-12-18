package cz.privatni.prohlizec;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Zachytává adresy videí, které si stránka stahuje (soubory MP4/WebM a HLS streamy). */
final class VideoSniffer {

    static final int NONE = -1;
    static final int FILE = 0;
    static final int HLS = 1;
    static final int DASH = 2;
    /** Video z přehrávače bez přípony v adrese, typ se zjistí dotazem na server. */
    static final int UNKNOWN = 3;

    static final class Item {
        final String url;
        final String referer;
        final int kind;

        Item(String url, String referer, int kind) {
            this.url = url;
            this.referer = referer;
            this.kind = kind;
        }
    }

    private static final int MAX_ITEMS = 40;

    /** Klíč je adresa bez parametrů, aby se stejné video s jiným tokenem neopakovalo. */
    private final LinkedHashMap<String, Item> items = new LinkedHashMap<>();

    static int kindOf(String url) {
        if (url == null) return NONE;
        String path = stripQuery(url);
        String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot < 0) return NONE;
        switch (name.substring(dot + 1)) {
            case "m3u8":
                return HLS;
            case "mpd":
                return DASH;
            case "mp4":
            case "m4v":
            case "webm":
            case "mov":
            case "mkv":
            case "3gp":
            case "ogv":
                return FILE;
            default:
                return NONE;
        }
    }

    static String stripQuery(String url) {
        int cut = url.length();
        int q = url.indexOf('?');
        if (q >= 0) cut = q;
        int h = url.indexOf('#');
        if (h >= 0 && h < cut) cut = h;
        return url.substring(0, cut);
    }

    /** @return true, když jde o nové video (změnil se počet). */
    synchronized boolean add(String url, String referer, int kind) {
        if (kind == NONE) return false;
        String key = stripQuery(url);
        boolean isNew = items.remove(key) == null;
        items.put(key, new Item(url, referer, kind));
        if (items.size() > MAX_ITEMS) {
            Iterator<String> it = items.keySet().iterator();
            it.next();
            it.remove();
        }
        return isNew;
    }

    synchronized int size() {
        return items.size();
    }

    synchronized void clear() {
        items.clear();
    }

    /** Nejnovější první. */
    synchronized List<Item> snapshot() {
        List<Item> list = new ArrayList<>(items.values());
        java.util.Collections.reverse(list);
        return list;
    }
}
