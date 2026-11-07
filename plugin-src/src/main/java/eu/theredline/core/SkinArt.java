package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The NPC skins, drawn here pixel by pixel (64x64 classic layout) and shipped in the resource pack as
 * rlgmng:entity/npc/&lt;id&gt;. Every character is a few layers: skin and face, hair, shirt or armour,
 * trousers, shoes, and a hat/hood on the outer layer.
 */
public final class SkinArt {
    private SkinArt() {}

    // ---------------------------------------------------------------- the 64x64 layout

    /** A box part: u,v of its texture block, size w (x), h (y), d (z). */
    private record Part(int u, int v, int w, int h, int d) {
        int frontX() { return u + d; }
        int frontY() { return v + d; }
    }

    private static final Part HEAD = new Part(0, 0, 8, 8, 8), HAT = new Part(32, 0, 8, 8, 8),
            BODY = new Part(16, 16, 8, 12, 4), JACKET = new Part(16, 32, 8, 12, 4),
            RARM = new Part(40, 16, 4, 12, 4), RSLEEVE = new Part(40, 32, 4, 12, 4),
            LARM = new Part(32, 48, 4, 12, 4), LSLEEVE = new Part(48, 48, 4, 12, 4),
            RLEG = new Part(0, 16, 4, 12, 4), RPANT = new Part(0, 32, 4, 12, 4),
            LLEG = new Part(16, 48, 4, 12, 4), LPANT = new Part(0, 48, 4, 12, 4);

    private static final class Skin {
        final BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        final java.util.Random rnd;

        Skin(long seed) {
            rnd = new java.util.Random(seed);
        }

        void px(int x, int y, int c) {
            if (x >= 0 && y >= 0 && x < 64 && y < 64) img.setRGB(x, y, c);
        }

        /** Fills all six faces of a part (with a little noise so it isn't flat). */
        void fill(Part p, int c) {
            int tw = 2 * (p.d + p.w), th = p.d + p.h;
            for (int x = 0; x < tw; x++) for (int y = 0; y < th; y++) {
                boolean topRow = y < p.d;
                if (topRow && (x < p.d || x >= p.d + 2 * p.w)) continue;
                px(p.u + x, p.v + y, noise(c));
            }
        }

        /** Rows (top-down) of the side band only: y from 0 (top of the part) to h-1. */
        void band(Part p, int y0, int y1, int c) {
            for (int y = y0; y <= y1; y++) for (int x = 0; x < 2 * (p.d + p.w); x++) px(p.u + x, p.v + p.d + y, noise(c));
        }

        /** The top face of a part. */
        void top(Part p, int c) {
            for (int x = 0; x < p.w; x++) for (int y = 0; y < p.d; y++) px(p.u + p.d + x, p.v + y, noise(c));
        }

        /** The bottom face. */
        void bottom(Part p, int c) {
            for (int x = 0; x < p.w; x++) for (int y = 0; y < p.d; y++) px(p.u + p.d + p.w + x, p.v + y, noise(c));
        }

        /** One pixel on the front face (x from the part's left as you look at the character). */
        void front(Part p, int x, int y, int c) {
            px(p.frontX() + x, p.frontY() + y, c);
        }

        void frontRect(Part p, int x, int y, int w, int h, int c) {
            for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) front(p, x + i, y + j, c);
        }

        /** On the back face. */
        void back(Part p, int x, int y, int c) {
            px(p.u + 2 * p.d + p.w + x, p.v + p.d + y, c);
        }

        /**
         * Light from the front and above: the top a little brighter, the sides and back darker, the
         * bottom darkest, and a darker last row on the sides, so the flat colours read as 3D.
         */
        void shade(Part p) {
            for (int x = 0; x < 2 * (p.d + p.w); x++) for (int y = 0; y < p.d + p.h; y++) {
                int px = p.u + x, py = p.v + y;
                int c = img.getRGB(px, py);
                if ((c >>> 24) == 0) continue;
                double f;
                if (y < p.d) f = x < p.d + p.w ? 1.08 : 0.7;               // top, bottom
                else if (x < p.d) f = 0.86;                                  // right side
                else if (x < p.d + p.w) f = y == p.d + p.h - 1 ? 0.9 : 1.0; // front
                else if (x < 2 * p.d + p.w) f = 0.86;                       // left side
                else f = 0.76;                                               // back
                if (y >= p.d && (y == p.d + p.h - 1)) f *= 0.92;
                img.setRGB(px, py, (c & 0xFF000000) | (clamp((int) (((c >> 16) & 255) * f)) << 16) | (clamp((int) (((c >> 8) & 255) * f)) << 8) | clamp((int) ((c & 255) * f)));
            }
        }

        BufferedImage finish() {
            for (Part p : new Part[]{HEAD, BODY, RARM, LARM, RLEG, LLEG, HAT, JACKET, RSLEEVE, LSLEEVE, RPANT, LPANT}) shade(p);
            return img;
        }

        int noise(int c) {
            int a = c >>> 24;
            if (a == 0) return 0;
            int d = rnd.nextInt(13) - 6;
            int r = clamp(((c >> 16) & 255) + d), g = clamp(((c >> 8) & 255) + d), b = clamp((c & 255) + d);
            return (a << 24) | (r << 16) | (g << 8) | b;
        }

        static int clamp(int v) {
            return Math.max(0, Math.min(255, v));
        }
    }

    private static int dark(int c, double f) {
        return 0xFF000000 | (Skin.clamp((int) (((c >> 16) & 255) * f)) << 16) | (Skin.clamp((int) (((c >> 8) & 255) * f)) << 8) | Skin.clamp((int) ((c & 255) * f));
    }

    // ---------------------------------------------------------------- a character

    /** The base: skin, a face, hair, shirt, trousers and shoes. */
    private static Skin person(long seed, int skin, int hair, int eyes, int shirt, int pants, int shoes, boolean beard) {
        Skin s = new Skin(seed);
        s.fill(HEAD, skin);
        // hair on top, back and the upper sides; a fringe on the front
        s.top(HEAD, hair);
        s.band(HEAD, 0, 2, hair);
        for (int y = 3; y < 7; y++) for (int x = 0; x < 8; x++) s.back(HEAD, x, y, s.noise(hair));
        s.frontRect(HEAD, 0, 0, 8, 2, hair);
        s.front(HEAD, 0, 2, hair);
        s.front(HEAD, 7, 2, hair);
        // eyes, brows, mouth
        int white = 0xFFFFFFFF;
        s.front(HEAD, 1, 4, white);
        s.front(HEAD, 2, 4, eyes);
        s.front(HEAD, 5, 4, eyes);
        s.front(HEAD, 6, 4, white);
        s.frontRect(HEAD, 1, 3, 2, 1, dark(hair, 0.8));
        s.frontRect(HEAD, 5, 3, 2, 1, dark(hair, 0.8));
        s.frontRect(HEAD, 3, 6, 2, 1, dark(skin, 0.65));
        s.front(HEAD, 3, 5, dark(skin, 0.85));
        s.front(HEAD, 4, 5, dark(skin, 0.85));
        if (beard) {
            s.frontRect(HEAD, 1, 6, 6, 2, hair);
            s.frontRect(HEAD, 3, 6, 2, 1, dark(hair, 0.6));
            s.band(HEAD, 5, 7, skin);
        }
        s.fill(BODY, shirt);
        s.fill(RARM, shirt);
        s.fill(LARM, shirt);
        // hands
        s.band(RARM, 10, 11, skin);
        s.band(LARM, 10, 11, skin);
        s.bottom(RARM, skin);
        s.bottom(LARM, skin);
        s.fill(RLEG, pants);
        s.fill(LLEG, pants);
        s.band(RLEG, 10, 11, shoes);
        s.band(LLEG, 10, 11, shoes);
        s.bottom(RLEG, shoes);
        s.bottom(LLEG, shoes);
        // a belt
        s.band(BODY, 10, 10, dark(pants, 0.6));
        return s;
    }

    private static final int SKIN_LIGHT = 0xFFF0C8A0, SKIN_MID = 0xFFD8A47C, SKIN_TAN = 0xFFB8805A, SKIN_DARK = 0xFF7A4E32;

    public static Map<String, BufferedImage> all() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();

        // BedWars: a knight in blue and silver armour
        Skin k = person(1, SKIN_LIGHT, 0xFF5A3A1E, 0xFF2A5AC8, 0xFFB8C0CC, 0xFF8A929E, 0xFF5A606A, false);
        k.fill(HAT, 0);
        k.top(HAT, 0xFF3A6AD8);
        k.band(HAT, 0, 1, 0xFF3A6AD8);
        k.band(HAT, 2, 2, 0xFFC8D0DC);
        k.fill(JACKET, 0);
        k.frontRect(JACKET, 1, 1, 6, 8, 0xFF3A6AD8);
        k.frontRect(JACKET, 3, 2, 2, 6, 0xFFF2C94C);
        k.frontRect(JACKET, 2, 4, 4, 1, 0xFFF2C94C);
        k.band(RARM, 0, 3, 0xFF3A6AD8);
        k.band(LARM, 0, 3, 0xFF3A6AD8);
        m.put("knight", k.finish());


        // Skyblock: a pirate with a tricorn hat and an eye patch
        Skin pi = person(3, SKIN_TAN, 0xFF6A3A12, 0xFF3A2A12, 0xFF8A4A1E, 0xFFB8202A, 0xFF2A1A0A, true);
        pi.fill(HAT, 0);
        pi.top(HAT, 0xFF2A1A0A);
        pi.band(HAT, 0, 2, 0xFF2A1A0A);
        pi.frontRect(HAT, 3, 1, 2, 1, 0xFFFFFFFF);
        pi.frontRect(HEAD, 4, 3, 3, 2, 0xFF141414);
        pi.frontRect(BODY, 2, 0, 4, 6, SKIN_TAN);
        pi.frontRect(BODY, 0, 0, 2, 10, 0xFF5A2A0A);
        pi.frontRect(BODY, 6, 0, 2, 10, 0xFF5A2A0A);
        pi.band(BODY, 10, 10, 0xFFF2C94C);
        m.put("pirate", pi.finish());

        // The Bridge: a cowboy with a red bandana
        Skin co = person(4, SKIN_MID, 0xFF5A3A1E, 0xFF5A3A1E, 0xFF8A5A2E, 0xFF5A3A1E, 0xFF3A2410, false);
        co.fill(HAT, 0);
        co.top(HAT, 0xFF7A4A1E);
        co.band(HAT, 0, 1, 0xFF7A4A1E);
        co.band(HAT, 2, 2, 0xFF5A3A12);
        co.frontRect(HEAD, 1, 5, 6, 3, 0xFFC8202A);
        co.frontRect(HEAD, 2, 6, 1, 1, 0xFFFFFFFF);
        co.frontRect(BODY, 3, 0, 2, 10, 0xFFC8A06A);
        co.band(BODY, 10, 10, 0xFFF2C94C);
        m.put("cowboy", co.finish());

        // Katastrofy: a rescuer in a high-visibility jacket
        Skin su = person(13, SKIN_MID, 0xFF3A2410, 0xFF3A6A9A, 0xFFF26A1B, 0xFF2A3A5A, 0xFF1A1A1A, false);
        su.band(BODY, 6, 7, 0xFFF2F24C);
        su.band(BODY, 8, 8, 0xFFF2F24C);
        su.frontRect(BODY, 2, 0, 1, 12, 0xFFF2F24C);
        su.frontRect(BODY, 5, 0, 1, 12, 0xFFF2F24C);
        su.band(RARM, 3, 4, 0xFFF2F24C);
        su.band(LARM, 3, 4, 0xFFF2F24C);
        su.band(RLEG, 6, 7, 0xFFF2F24C);
        su.band(LLEG, 6, 7, 0xFFF2F24C);
        m.put("survivor", su.finish());

        // Murder Mystery: a detective in a trench coat and fedora
        Skin de = person(5, SKIN_LIGHT, 0xFF2A1A0A, 0xFF3A6A3A, 0xFFB8946A, 0xFF4A3A2A, 0xFF1A1A1A, false);
        de.fill(HAT, 0);
        de.top(HAT, 0xFF3A2E24);
        de.band(HAT, 0, 1, 0xFF3A2E24);
        de.band(HAT, 2, 2, 0xFF141414);
        de.frontRect(BODY, 3, 0, 2, 4, 0xFFFFFFFF);
        de.frontRect(BODY, 3, 1, 2, 3, 0xFFC8202A);
        de.fill(RPANT, 0);
        de.fill(LPANT, 0);
        de.band(RPANT, 0, 4, 0xFFB8946A);
        de.band(LPANT, 0, 4, 0xFFB8946A);
        m.put("detective", de.finish());

        // Build Battle: a builder in a hard hat and overalls
        Skin bu = person(6, SKIN_LIGHT, 0xFFB86A2A, 0xFF2A5AC8, 0xFFE8E8E8, 0xFF2A5AC8, 0xFF5A3A1E, false);
        bu.fill(HAT, 0);
        bu.top(HAT, 0xFFF2C230);
        bu.band(HAT, 0, 1, 0xFFF2C230);
        bu.frontRect(HAT, 0, 2, 8, 1, 0xFFE0A818);
        bu.frontRect(BODY, 1, 4, 6, 6, 0xFF2A5AC8);
        bu.frontRect(BODY, 1, 0, 1, 4, 0xFF2A5AC8);
        bu.frontRect(BODY, 6, 0, 1, 4, 0xFF2A5AC8);
        bu.frontRect(BODY, 3, 6, 2, 2, 0xFFF2C230);
        m.put("builder", bu.finish());

        // Survival: a miner with a lamp helmet
        Skin mi = person(7, SKIN_TAN, 0xFF3A2A1A, 0xFF3A2A1A, 0xFF6A6A6A, 0xFF3A3A4A, 0xFF2A2A2A, true);
        mi.fill(HAT, 0);
        mi.top(HAT, 0xFFE8B020);
        mi.band(HAT, 0, 1, 0xFFE8B020);
        mi.frontRect(HAT, 3, 1, 2, 2, 0xFFFFF2A8);
        mi.frontRect(BODY, 0, 2, 8, 1, 0xFFF2C230);
        mi.frontRect(BODY, 0, 7, 8, 1, 0xFFF2C230);
        m.put("miner", mi.finish());

        // Tycoon: a businessman in a black suit with a gold tie
        Skin bz = person(8, SKIN_LIGHT, 0xFF8A8A8A, 0xFF2A3A6A, 0xFF1E1E24, 0xFF1E1E24, 0xFF101010, false);
        bz.frontRect(BODY, 3, 0, 2, 5, 0xFFFFFFFF);
        bz.frontRect(BODY, 3, 1, 2, 5, 0xFFE8A818);
        bz.fill(HAT, 0);
        bz.top(HAT, 0xFF141414);
        bz.band(HAT, 0, 1, 0xFF141414);
        bz.band(HAT, 1, 1, 0xFFC8202A);
        m.put("tycoon", bz.finish());

        // Casino: a croupier with a red vest and a bow tie
        Skin cr = person(9, SKIN_MID, 0xFF1A1A1A, 0xFF3A2A1A, 0xFFF0F0F0, 0xFF1A1A1A, 0xFF101010, false);
        cr.frontRect(BODY, 0, 1, 8, 9, 0xFFB01820);
        cr.frontRect(BODY, 3, 1, 2, 9, 0xFFF0F0F0);
        cr.frontRect(BODY, 2, 0, 4, 1, 0xFF141414);
        cr.front(BODY, 4, 4, 0xFFF2C94C);
        cr.front(BODY, 4, 7, 0xFFF2C94C);
        m.put("croupier", cr.finish());

        // Block Party: a DJ with headphones and a neon shirt
        Skin dj = person(10, SKIN_DARK, 0xFF141414, 0xFF2A1A0A, 0xFFFF4FD2, 0xFF2A2A44, 0xFFFFFFFF, false);
        dj.fill(HAT, 0);
        dj.band(HAT, 0, 0, 0xFF1A1A1A);
        dj.top(HAT, 0xFF1A1A1A);
        for (int y = 2; y < 6; y++) { dj.px(HAT.u + 7, HAT.v + 8 + y, 0xFF3FD2FF); dj.px(HAT.u + 16, HAT.v + 8 + y, 0xFF3FD2FF); dj.px(HAT.u + 23, HAT.v + 8 + y, 0xFF3FD2FF); }
        dj.frontRect(BODY, 1, 2, 6, 2, 0xFF3FD2FF);
        dj.frontRect(BODY, 2, 5, 4, 2, 0xFFF2E94C);
        m.put("dj", dj.finish());

        // PvP: a gladiator with a red cape colour and iron chest plate
        Skin gl = person(11, SKIN_TAN, 0xFF3A2A1A, 0xFF3A2A1A, 0xFFB8C0CC, 0xFF8A1018, 0xFF5A3A1E, true);
        gl.fill(HAT, 0);
        gl.top(HAT, 0xFFB8C0CC);
        gl.band(HAT, 0, 1, 0xFFB8C0CC);
        gl.frontRect(HAT, 3, 0, 2, 1, 0xFFC8202A);
        gl.fill(RARM, SKIN_TAN);
        gl.fill(LARM, SKIN_TAN);
        gl.band(RARM, 8, 11, 0xFF6A4A2A);
        gl.band(LARM, 8, 11, 0xFF6A4A2A);
        for (int y = 0; y < 12; y++) for (int x = 0; x < 8; x++) gl.back(BODY, x, y, gl.noise(0xFFB81820));
        m.put("gladiator", gl.finish());

        // Parkour: an athlete in a tracksuit and cap
        Skin at = person(12, SKIN_LIGHT, 0xFFE8C060, 0xFF2A8AC8, 0xFF2EA04A, 0xFF2EA04A, 0xFFFFFFFF, false);
        at.fill(HAT, 0);
        at.top(HAT, 0xFFFFFFFF);
        at.band(HAT, 0, 0, 0xFFFFFFFF);
        at.frontRect(HAT, 0, 1, 8, 1, 0xFFFFFFFF);
        at.band(RARM, 0, 11, 0xFF2EA04A);
        at.band(RARM, 10, 11, SKIN_LIGHT);
        for (int y = 0; y < 12; y++) { at.front(RLEG, 0, y, 0xFFFFFFFF); at.front(LLEG, 3, y, 0xFFFFFFFF); }
        at.frontRect(BODY, 0, 3, 8, 1, 0xFFFFFFFF);
        m.put("athlete", at.finish());

        // Compass (game selector): a guide in a red RLGMNG hoodie
        Skin gu = person(13, SKIN_LIGHT, 0xFF5A3A1E, 0xFF3A6A3A, 0xFFC8102E, 0xFF2A2A2E, 0xFFFFFFFF, false);
        gu.frontRect(BODY, 2, 2, 4, 4, 0xFFFFFFFF);
        gu.frontRect(BODY, 3, 3, 2, 2, 0xFFC8102E);
        gu.frontRect(BODY, 1, 8, 6, 2, 0xFFA00A22);
        gu.fill(HAT, 0);
        gu.band(HAT, 0, 0, 0xFFC8102E);
        gu.top(HAT, 0xFFC8102E);
        m.put("guide", gu.finish());

        // Wardrobe: a stylish tailor in purple
        Skin ta = person(14, SKIN_MID, 0xFFE8E8E8, 0xFF7A3AC8, 0xFF7A3AC8, 0xFF2A1A44, 0xFF141414, false);
        ta.frontRect(BODY, 3, 0, 2, 10, 0xFFF2C94C);
        ta.frontRect(BODY, 0, 0, 1, 10, 0xFFB08AE8);
        ta.frontRect(BODY, 7, 0, 1, 10, 0xFFB08AE8);
        m.put("tailor", ta.finish());

        // Fishing: a fisherman in a yellow raincoat
        Skin fi = person(15, SKIN_TAN, 0xFF8A8A8A, 0xFF2A5AC8, 0xFFF2C230, 0xFF2A3A6A, 0xFF2A2A2A, true);
        fi.fill(HAT, 0);
        fi.top(HAT, 0xFFF2C230);
        fi.band(HAT, 0, 1, 0xFFF2C230);
        fi.frontRect(BODY, 3, 0, 2, 10, 0xFFD8A818);
        m.put("fisherman", fi.finish());

        // Daily reward: a courier with a cap and a gift-box print
        Skin cu = person(16, SKIN_LIGHT, 0xFFB86A2A, 0xFF2A5AC8, 0xFF2A8AC8, 0xFF3A3A4A, 0xFF5A3A1E, false);
        cu.fill(HAT, 0);
        cu.top(HAT, 0xFF2A8AC8);
        cu.band(HAT, 0, 0, 0xFF2A8AC8);
        cu.frontRect(HAT, 0, 1, 8, 1, 0xFF1A5A98);
        cu.frontRect(BODY, 2, 3, 4, 4, 0xFFC8202A);
        cu.frontRect(BODY, 3, 3, 2, 4, 0xFFF2C94C);
        cu.frontRect(BODY, 2, 4, 4, 1, 0xFFF2C94C);
        m.put("courier", cu.finish());

        // Discord: a hoodie in Discord blurple with the white controller face on the chest
        Skin dc = person(17, SKIN_LIGHT, 0xFF2A1A0A, 0xFF3A6AD8, 0xFF5865F2, 0xFF2A2D35, 0xFFF0F0F0, false);
        dc.frontRect(BODY, 2, 3, 4, 3, 0xFFFFFFFF);
        dc.frontRect(BODY, 3, 4, 1, 1, 0xFF5865F2);
        dc.frontRect(BODY, 5, 4, 1, 1, 0xFF5865F2);
        dc.frontRect(BODY, 2, 6, 1, 1, 0xFFFFFFFF);
        dc.frontRect(BODY, 5, 6, 1, 1, 0xFFFFFFFF);
        dc.band(RARM, 0, 1, 0xFF4752C4);
        dc.band(LARM, 0, 1, 0xFF4752C4);
        m.put("discord", dc.finish());

        // Level rewards: a sage in a deep blue robe with a gold star and a white beard
        Skin sg = person(18, SKIN_MID, 0xFFE8E8E8, 0xFF2A5AC8, 0xFF2A2A8A, 0xFF2A2A8A, 0xFFC8A030, true);
        sg.fill(HAT, 0);
        sg.top(HAT, 0xFF2A2A8A);
        sg.band(HAT, 0, 1, 0xFF2A2A8A);
        sg.frontRect(HAT, 3, 0, 2, 1, 0xFFF2C94C);
        sg.frontRect(BODY, 3, 1, 2, 3, 0xFFF2C94C);
        sg.frontRect(BODY, 2, 2, 4, 1, 0xFFF2C94C);
        sg.frontRect(BODY, 0, 9, 8, 1, 0xFFF2C94C);
        m.put("sage", sg.finish());

        // VIP: a black tuxedo with gold lapels and buttons, a white shirt with a gold tie, a gold crown with
        // red stones and sunglasses
        Skin vp = person(19, SKIN_LIGHT, 0xFF2A1A0A, 0xFF3A2A1A, 0xFF16161C, 0xFF16161C, 0xFF0A0A0A, false);
        vp.frontRect(BODY, 3, 0, 2, 6, 0xFFF4F4F4);
        vp.frontRect(BODY, 3, 1, 2, 4, 0xFFF2C94C);
        vp.frontRect(BODY, 2, 0, 1, 5, 0xFFD8A830);
        vp.frontRect(BODY, 5, 0, 1, 5, 0xFFD8A830);
        vp.front(BODY, 2, 7, 0xFFF2C94C);
        vp.front(BODY, 5, 7, 0xFFF2C94C);
        vp.frontRect(BODY, 0, 9, 8, 1, 0xFF2A2A34);
        vp.band(RARM, 10, 11, 0xFFF4F4F4);
        vp.band(LARM, 10, 11, 0xFFF4F4F4);
        vp.fill(HAT, 0);
        vp.band(HAT, 0, 1, 0xFFF2C94C);
        vp.frontRect(HAT, 1, 0, 1, 1, 0);
        vp.frontRect(HAT, 3, 0, 2, 1, 0);
        vp.frontRect(HAT, 6, 0, 1, 1, 0);
        vp.front(HAT, 3, 1, 0xFFE0262B);
        vp.front(HAT, 4, 1, 0xFF3A7AE0);
        vp.frontRect(HAT, 1, 4, 6, 1, 0xFF0E0E12);
        vp.frontRect(HAT, 1, 5, 2, 1, 0xFF0E0E12);
        vp.frontRect(HAT, 5, 5, 2, 1, 0xFF0E0E12);
        m.put("vip", vp.finish());
        return m;
    }
}
