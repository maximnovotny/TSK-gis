package cz.privatni.prohlizec;

import java.util.Locale;

/**
 * Pravidla pro vyskakovací okna a přesměrování. Bez závislosti na Androidu, aby šla otestovat.
 *
 * Princip: co udělal uživatel (klepnutí na odkaz, zadání adresy), projde. Co udělá stránka sama
 * (skript po načtení, reklama v rámečku, okno otevřené klepnutím kamkoli na stránku), se zablokuje
 * a uživatel může jedním klepnutím povolit.
 */
final class PopupBlocker {

    static final int ALLOW = 0;
    /** Zablokovat, uživateli nabídnout „Povolit“. */
    static final int BLOCK = 1;
    /** Míří na reklamní doménu. */
    static final int BLOCK_AD = 2;
    /** Vyskakovací okno je obyčejný odkaz s target=_blank: otevřít v hlavním okně. */
    static final int OPEN_HERE = 3;
    /** Vyskakovací okno stejného webu (např. přihlášení): zobrazit v překryvném okně. */
    static final int SHOW_POPUP = 4;

    /** Jak dlouho po akci uživatele smí stránka sama přesměrovat (přesměrovací stránky po kliknutí). */
    static final long USER_ACTION_WINDOW_MS = 5000;

    private PopupBlocker() {
    }

    /**
     * Přechod hlavní stránky na jinou adresu (odkaz, skript, přesměrování serveru).
     *
     * @param sinceUserAction ms od posledního klepnutí do stránky nebo zadání adresy
     */
    static int checkNavigation(String targetHost, String currentHost, boolean hasGesture,
                               boolean isServerRedirect, long sinceUserAction) {
        if (targetHost == null || currentHost == null) return ALLOW;
        if (sameSite(targetHost, currentHost)) return ALLOW;
        if (isAd(targetHost) && !isAd(currentHost)) return BLOCK_AD;
        if (hasGesture || isServerRedirect) return ALLOW;
        if (sinceUserAction >= 0 && sinceUserAction < USER_ACTION_WINDOW_MS) return ALLOW;
        return BLOCK; // stránka přesměrovává sama od sebe na cizí web
    }

    /**
     * Stránka chce otevřít nové okno (window.open nebo odkaz s target=_blank).
     *
     * @param linkHref  adresa odkazu, na který uživatel právě klepl (null = neklepl na odkaz)
     * @param imageLink klepl na obrázek v odkazu (adresu odkazu neznáme)
     */
    static int checkPopup(String targetUrl, String targetHost, String currentHost,
                          String linkHref, boolean imageLink) {
        if (targetHost != null && isAd(targetHost) && (currentHost == null || !isAd(currentHost))) {
            return BLOCK_AD;
        }
        if (imageLink || (linkHref != null && sameUrl(targetUrl, linkHref))) return OPEN_HERE;
        if (targetHost != null && currentHost != null && sameSite(targetHost, currentHost)) return SHOW_POPUP;
        return BLOCK;
    }

    static boolean isAd(String host) {
        return AdBlocker.isBlocked(host);
    }

    /** Stejný web = stejná doména druhého řádu (www.idnes.cz ~ zpravy.idnes.cz). */
    static boolean sameSite(String a, String b) {
        return siteOf(a).equals(siteOf(b));
    }

    static String siteOf(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        int last = h.lastIndexOf('.');
        if (last <= 0) return h;
        int prev = h.lastIndexOf('.', last - 1);
        return prev < 0 ? h : h.substring(prev + 1);
    }

    static boolean sameUrl(String a, String b) {
        if (a == null || b == null) return false;
        return stripFragment(a).equals(stripFragment(b));
    }

    private static String stripFragment(String u) {
        int h = u.indexOf('#');
        String s = h >= 0 ? u.substring(0, h) : u;
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
