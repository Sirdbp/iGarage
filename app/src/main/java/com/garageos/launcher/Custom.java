package com.garageos.launcher;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * iGARAGE · «Tema propio»: un tema hecho en la app «iGarage Studio» (módulo temas/) y guardado como JSON.
 * Usa la distribución de Premium Cards (como Panorama) con los colores y el fondo del archivo, así un tema nuevo no
 * necesita tocar el código. Lo que el archivo no diga toma el valor de Panorama.
 *
 * Formato (versión 1):
 * <pre>
 * { "garageos_theme": 1, "name": "Mi tema", "author": "", "layout": "cards", "accent": "#5EC8FF",
 *   "dark":  { "base": "#06080E", "glass": "#111827", "glassEdge": "#1F9FC4FF", "pill": ..., "pillEdge": ...,
 *              "pillIcon": ..., "soft": ..., "tile": ..., "track": ..., "rail": ..., "railEdge": ..., "grain": 5,
 *              "glows": [ {"x":0.18,"y":0,"r":0.62,"color":"#4678FF","alpha":0.26} ],
 *              "beam":  {"on":true,"x0":0.42,"x1":0.62,"color":"#6EA0FF","alpha":0.08},
 *              "line":  {"on":true,"from":"#5EC8FF","to":"#8A7BFF","alpha":0.82} },
 *   "light": { ...lo mismo... },
 *   "boxes": [ {"id":"map","x":0,"y":0,"w":0.5,"h":0.875},
 *              {"ids":["music","weather"],"mode":"tabs","shape":"round","r":24,"x":0.5,...}, ... ],
 *   "boxesPortrait": [ ...los mismos cuadros, para la pantalla vertical... ] }
 * </pre>
 * «boxes» es opcional (1.1 de iGarage Studio): dónde va cada cuadro del inicio, en fracciones de la zona debajo de la
 * barra de arriba, sobre una rejilla de 12 columnas por 8 filas. Los cuadros son "music", "map", "clock", "weather",
 * "vehicle" (mantenimiento y accesos) y "dock" (barra de apps); el que no está en la lista no se muestra. Sin «boxes»
 * queda la distribución de Premium Cards de siempre.
 * Desde iGarage Studio 1.2 cada cuadro puede tener varias funciones («ids», con pestañas "tabs" o deslizando "swipe"),
 * una forma («shape»: "round" con radio «r» en dp, "square", "pill", "circle" o "diagonal"; desde iGarage Studio 1.4
 * también "custom" con «path»: nodos {x, y} de 0 a 1 dentro del cuadro y, opcional, {cx, cy}, el punto de control de
 * una curva cuadrática hacia el nodo siguiente; desde 1.5, «r» por nodo y «pathRadius» por cuadro: el redondeo de las
 * esquinas, en fracción del lado menor del cuadro) y la distribución vertical
 * va aparte en «boxesPortrait» (rejilla de 8×12). Sin ella, la vertical se arma sola apilando los cuadros.
 * Desde iGarage Studio 1.3 (iGARAGE 1.12.13), todo opcional y sin cambiar los temas viejos: «font» (letra), «shadow»
 * (sombra de los cuadros), «anim» (entrada de los cuadros), «icons» (estilo de los íconos de la barra), «background»
 * dentro de "dark"/"light" (color, degradado o imagen «bgImage») y, por cuadro, «glass», «shadow» y «actions» (qué
 * hace cada gesto). El formato completo está en temas/FORMATO-TEMA.md; {@link #validate} explica los errores.
 * Los colores van como #RRGGBB o #AARRGGBB (alfa primero, como en Android).
 */
final class Custom {
    private Custom() { }

    static final String ID = "custom";
    static final String PREF = "custom_theme_json";
    /** Hasta 4 resplandores por modo. */
    static final int MAX_GLOWS = 4;

    /** Colores y fondo de un modo (oscuro o claro). */
    static final class Mode {
        int base, glass, glassEdge, pill, pillEdge, pillIcon, soft, tile, track, rail, railEdge, grain;
        float[] gx = new float[0], gy = new float[0], gr = new float[0], ga = new float[0];
        int[] gc = new int[0];
        boolean beam, line;
        float beamX0, beamX1, beamA, lineA;
        int beamC, lineFrom, lineTo;
        /** Fondo (1.3): "color" (la base), "gradient" (2 o 3 colores con ángulo) o "image" (bgImage), con oscurecido. */
        String bgType = "color";
        int[] bgColors = new int[0];
        float bgAngle = 135, bgDim;
    }

    /** Una sombra: color con su alfa, desenfoque y desplazamiento en dp. */
    static final class Sh { int c; float b, x, y; }

    /** iGarage Studio 1.3: letra (null: la de siempre), sombra, animación de entrada, íconos e imagen de fondo. */
    static String fontFamily;
    static int fontWeight = 400;
    static float fontScale = 1f;
    static Sh shadow;
    static String animEnter = "none";
    static int animMs = 350;
    static String iconStyle = "plain";
    static int iconColor;
    static android.graphics.Bitmap bgImage;
    static final String[] FONTS = {"sans", "condensed", "serif", "mono"};
    static final String[] ANIMS = {"none", "fade", "slide", "scale"};
    static final String[] ICON_STYLES = {"plain", "outline", "filled"};
    static final String[] BG_TYPES = {"color", "gradient", "image"};
    static final String[] GESTURES = {"tap", "doubleTap", "longPress", "swipeLeft", "swipeRight", "swipeUp", "swipeDown"};
    /** Las funciones que se pueden mostrar en un cuadro con un gesto («show:…»). */
    static final String[] SHOWABLE = {"music", "clock", "weather", "vehicle", "youtube"};

    static String name = "Tema propio";
    static String author = "";
    static int accent = Panorama.ICE;
    static boolean loaded;
    static boolean mapBehindWidgets, compactMapCards;
    /** Perilla (1.12.15): botón redondo encima de todo. Centro en fracción de la pantalla, diámetro en fracción del alto. */
    static boolean knob;
    static float knobX, knobY, knobD;
    static String knobAction;
    static int knobColor;
    /** Relieve (1.12.15): luz arriba y sombra abajo en cada tarjeta, para que se vean en 3D. 0 = sin relieve. */
    static float bevelLight, bevelDark;
    /** Sube con cada tema importado (el fondo guardado de Prem se rehace). */
    static int rev;
    static final Mode DARK = panorama(false), LIGHT = panorama(true);

    /** Los cuadros que se pueden poner con «boxes». */
    static final String[] BOX_IDS = {"music", "map", "clock", "weather", "vehicle", "dock", "youtube"};
    static final String[] SHAPES = {"round", "square", "pill", "circle", "diagonal", "custom"};
    /** Nodos de una forma personalizada: mínimo y máximo. */
    static final int PATH_MIN = 3, PATH_MAX = 48;

    /** Un cuadro de la distribución libre: sus funciones, su rectángulo (fracciones de 0 a 1), forma y modo. */
    static final class Box {
        String[] fns;
        float x, y, w, h;
        boolean swipe;
        int shape;
        /** 1.12.14: la forma "custom": x, y, cx, cy, r por nodo (de 0 a 1; cx y cy NaN = recto hasta el siguiente; r = redondeo). */
        float[] path;
        /** Radio en dp de "round" (-1: el de siempre). */
        float r = -1;
        /** Opacidad del vidrio de este cuadro, 0 a 1 (-1: la del tema). */
        float glass = -1;
        /** Sombra propia: shSet dice si el cuadro trae «shadow»; sh null con shSet = sin sombra. */
        boolean shSet;
        Sh sh;
        /** Gesto → acción ("tap" → "voice", "swipeLeft" → "show:youtube"...). */
        final java.util.Map<String, String> act = new java.util.HashMap<String, String>();
    }

    /** Distribución libre horizontal (null: la de siempre) y vertical (null: la automática). */
    static Box[] boxes, boxesP;

    static Mode m(boolean light) { return light ? LIGHT : DARK; }

    static int base(boolean l) { return m(l).base; }
    static int glass(boolean l) { return m(l).glass; }
    static int glassEdge(boolean l) { return m(l).glassEdge; }
    static int pill(boolean l) { return m(l).pill; }
    static int pillEdge(boolean l) { return m(l).pillEdge; }
    static int pillIcon(boolean l) { return m(l).pillIcon; }
    static int soft(boolean l) { return m(l).soft; }
    static int tile(boolean l) { return m(l).tile; }
    static int track(boolean l) { return m(l).track; }
    static int rail(boolean l) { return m(l).rail; }
    static int railEdge(boolean l) { return m(l).railEdge; }
    static int grain(boolean l) { return m(l).grain; }

    /** Los valores de Panorama: el punto de partida y lo que se usa si el archivo no trae algo. */
    static Mode panorama(boolean l) {
        Mode d = new Mode();
        d.base = Panorama.base(l); d.glass = Panorama.glass(l); d.glassEdge = Panorama.glassEdge(l);
        d.pill = Panorama.pill(l); d.pillEdge = Panorama.pillEdge(l); d.pillIcon = Panorama.pillIcon(l);
        d.soft = Panorama.soft(l); d.tile = Panorama.tile(l); d.track = Panorama.track(l);
        d.rail = Panorama.rail(l); d.railEdge = Panorama.railEdge(l); d.grain = Panorama.grain(l);
        d.gx = new float[]{0.18f, 1f}; d.gy = new float[]{0f, 1f}; d.gr = new float[]{0.62f, 0.55f};
        d.gc = new int[]{0xFF4678FF, 0xFF8C5AFF}; d.ga = new float[]{l ? 0.16f : 0.26f, l ? 0.12f : 0.22f};
        d.beam = true; d.beamX0 = 0.42f; d.beamX1 = 0.62f; d.beamC = 0xFF6EA0FF; d.beamA = l ? 0.06f : 0.08f;
        d.line = true; d.lineFrom = Panorama.ICE; d.lineTo = Panorama.VIOLET; d.lineA = l ? 0.59f : 0.82f;
        return d;
    }

    /** Carga el tema guardado (al arrancar). Sin tema guardado o con uno dañado, quedan los colores de Panorama. */
    static void load(SharedPreferences prefs) {
        String js = prefs.getString(PREF, null);
        if (js == null) return;
        try { parse(js); } catch (Exception e) { loaded = false; }
    }

    /** Lee un archivo de tema. Lanza una excepción si no es un tema de iGARAGE (y entonces no cambia nada). */
    static void parse(String json) throws Exception {
        JSONObject o = new JSONObject(json.trim());
        if (o.optInt("garageos_theme", 0) < 1) throw new IllegalArgumentException("no es un tema de iGARAGE");
        Mode dk = panorama(false), lt = panorama(true);
        if (o.has("dark")) mode(o.getJSONObject("dark"), dk);
        if (o.has("light")) mode(o.getJSONObject("light"), lt);
        copy(dk, DARK);
        copy(lt, LIGHT);
        compactMapCards = o.optBoolean("compactMapCards", false);
        mapBehindWidgets = o.optBoolean("mapBehindWidgets", false);
        JSONObject bv = o.optJSONObject("bevel");
        boolean bvOn = bv != null && bv.optBoolean("on", true);
        bevelLight = bvOn ? f(bv, "light", 0.35f, 0f, 1f) : 0;
        bevelDark = bvOn ? f(bv, "dark", 0.45f, 0f, 1f) : 0;
        JSONObject kn = o.optJSONObject("knob");
        knob = kn != null && kn.optBoolean("on", true) && actionOk(kn.optString("action", "")) && !"default".equals(kn.optString("action"));
        if (knob) {
            knobX = f(kn, "x", 0.1f, 0f, 1f);
            knobY = f(kn, "y", 0.5f, 0f, 1f);
            knobD = f(kn, "d", 0.15f, 0.06f, 0.4f);
            knobAction = kn.optString("action");
            knobColor = color(kn.optString("color", null), 0);
        }
        String n = o.optString("name", "").trim();
        name = n.isEmpty() ? "Tema propio" : n.length() > 40 ? n.substring(0, 40) : n;
        author = o.optString("author", "").trim();
        accent = color(o.optString("accent", null), Panorama.ICE) | 0xFF000000;
        boxes = boxes(o.optJSONArray("boxes"), 12, 8);
        boxesP = boxes == null ? null : boxes(o.optJSONArray("boxesPortrait"), 8, 12);
        JSONObject fo = o.optJSONObject("font");
        fontFamily = fo == null ? null : pick(fo.optString("family", "sans"), FONTS);
        fontWeight = fo == null ? 400 : Math.max(100, Math.min(900, fo.optInt("weight", 400)));
        fontScale = fo == null ? 1f : f(fo, "scale", 1f, 0.85f, 1.25f);
        shadow = sh(o.optJSONObject("shadow"));
        JSONObject an = o.optJSONObject("anim");
        animEnter = an == null ? "none" : pick(an.optString("enter", "none"), ANIMS);
        animMs = an == null ? 350 : Math.max(100, Math.min(1500, an.optInt("ms", 350)));
        JSONObject ic = o.optJSONObject("icons");
        iconStyle = ic == null ? "plain" : pick(ic.optString("style", "plain"), ICON_STYLES);
        iconColor = ic == null ? 0 : color(ic.optString("color", null), 0);
        bgImage = image(o.optString("bgImage", null));
        loaded = true;
        rev++;
    }

    /**
     * Lee una distribución: funciones conocidas y sin repetir (cada una en un solo cuadro; el mapa y la barra de apps
     * van solos), ajustada a la rejilla de cx×cy y dentro de la pantalla.
     */
    static Box[] boxes(JSONArray a, int cx, int cy) {
        if (a == null) return null;
        java.util.List<String> known = java.util.Arrays.asList(BOX_IDS), used = new java.util.ArrayList<String>();
        java.util.List<Box> out = new java.util.ArrayList<Box>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e == null) continue;
            java.util.List<String> ok = new java.util.ArrayList<String>();
            JSONArray ids = e.optJSONArray("ids");
            int n = ids != null ? ids.length() : 1;
            for (int k = 0; k < n; k++) {
                String id = ids != null ? ids.optString(k, "") : e.optString("id", "");
                if (known.contains(id) && !used.contains(id) && !ok.contains(id)) ok.add(id);
            }
            if (ok.size() > 1) { ok.remove("map"); ok.remove("dock"); }
            if (ok.isEmpty()) continue;
            used.addAll(ok);
            int gx = grid(e, "x", cx, 0, cx - 1), gy = grid(e, "y", cy, 0, cy - 1);
            int gw = Math.max(1, Math.min(cx - gx, grid(e, "w", cx, 1, cx)));
            int gh = Math.max(1, Math.min(cy - gy, grid(e, "h", cy, 1, cy)));
            Box b = new Box();
            b.fns = ok.toArray(new String[0]);
            b.x = gx / (float) cx; b.y = gy / (float) cy; b.w = gw / (float) cx; b.h = gh / (float) cy;
            b.swipe = "swipe".equals(e.optString("mode", "tabs"));
            b.shape = Math.max(0, java.util.Arrays.asList(SHAPES).indexOf(e.optString("shape", "round")));
            if (e.has("r")) b.r = (float) Math.max(0, Math.min(60, e.optDouble("r", 18)));
            if (b.shape == 5 && (b.path = path(e.optJSONArray("path"), f(e, "pathRadius", 0f, 0f, 0.5f))) == null) b.shape = 0;
            if (e.has("glass")) b.glass = f(e, "glass", 1f, 0f, 1f);
            if (e.has("shadow")) { b.shSet = true; b.sh = e.optJSONObject("shadow") != null ? sh(e.optJSONObject("shadow")) : null; }
            JSONObject ac = e.optJSONObject("actions");
            if (ac != null) for (String g : GESTURES) { String v = ac.optString(g, ""); if (actionOk(v)) b.act.put(g, v); }
            out.add(b);
        }
        return out.toArray(new Box[0]);
    }

    /** Filas mínimas (de 12) de un cuadro en la vertical; uno con varias funciones suma la fila de las pestañas. */
    static int minRowsP(Box b) {
        int m = 1;
        for (String f : b.fns) m = Math.max(m, "music".equals(f) ? 3 : "dock".equals(f) ? 1 : 2);
        return m + (b.fns.length > 1 ? 1 : 0);
    }

    /**
     * Vertical automática (la misma cuenta que iGarage Studio): los cuadros apilados en orden de lectura, a todo lo
     * ancho, con alto según el área que tenían en horizontal; la barra de apps abajo, en una fila.
     */
    static Box[] autoPortrait(Box[] src) {
        Box[] s = src.clone();
        java.util.Arrays.sort(s, new java.util.Comparator<Box>() {
            public int compare(Box a, Box b) { return a.y != b.y ? Float.compare(a.y, b.y) : Float.compare(a.x, b.x); }
        });
        Box dock = null;
        java.util.List<Box> body = new java.util.ArrayList<Box>();
        for (Box b : s) if ("dock".equals(b.fns[0])) dock = b; else body.add(b);
        int avail = 12 - (dock != null ? 1 : 0), n = body.size(), used = 0;
        int[] h = new int[n];
        float tot = 0;
        for (int i = 0; i < n; i++) { h[i] = minRowsP(body.get(i)); used += h[i]; tot += body.get(i).w * body.get(i).h; }
        int extra = avail - used;
        if (extra > 0 && tot > 0) {
            float[] fr = new float[n];
            int given = 0;
            for (int i = 0; i < n; i++) {
                float sh = extra * body.get(i).w * body.get(i).h / tot;
                h[i] += (int) sh; given += (int) sh; fr[i] = sh - (int) sh;
            }
            for (int k = given; k < extra; k++) {
                int best = 0;
                for (int i = 1; i < n; i++) if (fr[i] > fr[best]) best = i;
                h[best]++; fr[best] = -1;
            }
        }
        for (int sum = sumOf(h); sum > avail; sum--) {
            int big = 0;
            for (int i = 1; i < n; i++) if (h[i] > h[big]) big = i;
            if (h[big] <= 1) break;
            h[big]--;
        }
        java.util.List<Box> out = new java.util.ArrayList<Box>();
        int y = 0;
        for (int i = 0; i < n; i++) { out.add(at(body.get(i), 0, y / 12f, 1, h[i] / 12f)); y += h[i]; }
        if (dock != null) out.add(at(dock, 0, 11 / 12f, 1, 1 / 12f));
        return out.toArray(new Box[0]);
    }

    /** Los nodos de «path» (null si no hay 3 que sirvan). Fuera de 0..1 se ajustan. */
    static float[] path(JSONArray a, float rDef) {
        if (a == null) return null;
        java.util.ArrayList<Float> v = new java.util.ArrayList<Float>();
        for (int i = 0; i < a.length() && v.size() < PATH_MAX * 5; i++) {
            JSONObject n = a.optJSONObject(i);
            if (n == null || !n.has("x") || !n.has("y")) continue;
            v.add(f(n, "x", 0f, 0f, 1f)); v.add(f(n, "y", 0f, 0f, 1f));
            boolean c = n.has("cx") && n.has("cy");
            v.add(c ? f(n, "cx", 0f, 0f, 1f) : Float.NaN); v.add(c ? f(n, "cy", 0f, 0f, 1f) : Float.NaN);
            v.add(n.has("r") ? f(n, "r", 0f, 0f, 0.5f) : rDef);
        }
        if (v.size() < PATH_MIN * 5) return null;
        float[] r = new float[v.size()];
        for (int i = 0; i < r.length; i++) r[i] = v.get(i);
        return r;
    }

    private static int sumOf(int[] a) { int t = 0; for (int v : a) t += v; return t; }

    private static Box at(Box o, float x, float y, float w, float h) {
        Box b = new Box();
        b.fns = o.fns; b.swipe = o.swipe; b.shape = o.shape; b.r = o.r; b.path = o.path;
        b.glass = o.glass; b.shSet = o.shSet; b.sh = o.sh; b.act.putAll(o.act);
        b.x = x; b.y = y; b.w = w; b.h = h;
        return b;
    }

    private static int grid(JSONObject o, String k, int cells, int lo, int hi) {
        double v = o.optDouble(k, 0);
        if (Double.isNaN(v)) v = 0;
        return (int) Math.max(lo, Math.min(hi, Math.round(v * cells)));
    }

    static void mode(JSONObject j, Mode d) {
        d.base = color(j.optString("base", null), d.base) | 0xFF000000;   // el fondo siempre opaco
        d.glass = color(j.optString("glass", null), d.glass);
        d.glassEdge = color(j.optString("glassEdge", null), d.glassEdge);
        d.pill = color(j.optString("pill", null), d.pill);
        d.pillEdge = color(j.optString("pillEdge", null), d.pillEdge);
        d.pillIcon = color(j.optString("pillIcon", null), d.pillIcon);
        d.soft = color(j.optString("soft", null), d.soft);
        d.tile = color(j.optString("tile", null), d.tile);
        d.track = color(j.optString("track", null), d.track);
        d.rail = color(j.optString("rail", null), d.rail);
        d.railEdge = color(j.optString("railEdge", null), d.railEdge);
        d.grain = Math.max(0, Math.min(20, j.optInt("grain", d.grain)));
        JSONArray g = j.optJSONArray("glows");
        if (g != null) {
            int n = Math.min(MAX_GLOWS, g.length());
            d.gx = new float[n]; d.gy = new float[n]; d.gr = new float[n]; d.ga = new float[n]; d.gc = new int[n];
            for (int i = 0; i < n; i++) {
                JSONObject e = g.optJSONObject(i);
                if (e == null) e = new JSONObject();
                d.gx[i] = f(e, "x", 0.5f, -0.5f, 1.5f);
                d.gy[i] = f(e, "y", 0.5f, -0.5f, 1.5f);
                d.gr[i] = f(e, "r", 0.5f, 0.05f, 2f);
                d.ga[i] = f(e, "alpha", 0.2f, 0f, 1f);
                d.gc[i] = color(e.optString("color", null), 0xFF4678FF);
            }
        }
        JSONObject b = j.optJSONObject("beam");
        if (b != null) {
            d.beam = b.optBoolean("on", true);
            d.beamX0 = f(b, "x0", d.beamX0, -0.5f, 1.5f);
            d.beamX1 = f(b, "x1", d.beamX1, -0.5f, 1.5f);
            d.beamA = f(b, "alpha", d.beamA, 0f, 1f);
            d.beamC = color(b.optString("color", null), d.beamC);
        }
        JSONObject ln = j.optJSONObject("line");
        if (ln != null) {
            d.line = ln.optBoolean("on", true);
            d.lineA = f(ln, "alpha", d.lineA, 0f, 1f);
            d.lineFrom = color(ln.optString("from", null), d.lineFrom);
            d.lineTo = color(ln.optString("to", null), d.lineTo);
        }
        JSONObject bg = j.optJSONObject("background");
        if (bg != null) {
            d.bgType = pick(bg.optString("type", "color"), BG_TYPES);
            JSONArray cs = bg.optJSONArray("colors");
            int n = cs == null ? 0 : Math.min(3, cs.length());
            d.bgColors = new int[n];
            for (int i = 0; i < n; i++) d.bgColors[i] = color(cs.optString(i, null), d.base) | 0xFF000000;
            d.bgAngle = f(bg, "angle", 135, 0, 360);
            d.bgDim = f(bg, "dim", 0, 0, 0.9f);
        }
    }

    private static String pick(String v, String[] ok) { return java.util.Arrays.asList(ok).contains(v) ? v : ok[0]; }

    /** «shadow»: {"on", "color", "alpha", "blur", "x", "y"}; null si está apagada. */
    static Sh sh(JSONObject s) {
        if (s == null || !s.optBoolean("on", true)) return null;
        Sh r = new Sh();
        r.c = Aurora.a(color(s.optString("color", null), 0xFF000000), f(s, "alpha", 0.35f, 0f, 1f));
        r.b = f(s, "blur", 12, 0, 24);
        r.x = f(s, "x", 0, -12, 12);
        r.y = f(s, "y", 4, -12, 12);
        return r;
    }

    /** La imagen de fondo: "data:image/...;base64,..." achicada a ~1600 px. */
    private static android.graphics.Bitmap image(String s) {
        if (s == null || !s.startsWith("data:image/")) return null;
        try {
            byte[] by = android.util.Base64.decode(s.substring(s.indexOf(',') + 1), android.util.Base64.DEFAULT);
            android.graphics.BitmapFactory.Options op = new android.graphics.BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(by, 0, by.length, op);
            int k = 1;
            while (Math.max(op.outWidth, op.outHeight) / k > 1600) k *= 2;
            op = new android.graphics.BitmapFactory.Options();
            op.inSampleSize = k;
            return android.graphics.BitmapFactory.decodeByteArray(by, 0, by.length, op);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Las acciones de un gesto que entiende iGARAGE. */
    static boolean actionOk(String v) {
        if (v == null || v.isEmpty()) return false;
        if ("none".equals(v) || "default".equals(v) || "next".equals(v) || "prev".equals(v) || "voice".equals(v)) return true;
        if (v.startsWith("show:")) return java.util.Arrays.asList(SHOWABLE).contains(v.substring(5));
        if (v.startsWith("app:")) return v.length() > 4 && v.substring(4).matches("[A-Za-z0-9_.]+(/[A-Za-z0-9_.$]+)?");
        if (v.startsWith("fn:")) { for (String[] f : Main.DOCK_FNS) if (f[0].equals(v.substring(3))) return true; }
        return false;
    }

    /** La letra del tema propio (null: la de siempre de iGARAGE). */
    static android.graphics.Typeface typeface(boolean medium) {
        String fam = "condensed".equals(fontFamily) ? "sans-serif-condensed" : "serif".equals(fontFamily) ? "serif"
            : "mono".equals(fontFamily) ? "monospace" : "sans-serif";
        int w = Math.min(900, fontWeight + (medium ? 100 : 0));
        if (Main.SDK >= 28) return android.graphics.Typeface.create(android.graphics.Typeface.create(fam, android.graphics.Typeface.NORMAL), w, false);
        return android.graphics.Typeface.create(fam, w >= 600 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    /** ¿Se usa la letra del tema? (solo con el tema propio puesto y si el archivo trae «font»). */
    static boolean fontOn() { return loaded && fontFamily != null && Prem.mine(); }

    private static void copy(Mode a, Mode d) {
        d.base = a.base; d.glass = a.glass; d.glassEdge = a.glassEdge; d.pill = a.pill; d.pillEdge = a.pillEdge;
        d.pillIcon = a.pillIcon; d.soft = a.soft; d.tile = a.tile; d.track = a.track; d.rail = a.rail;
        d.railEdge = a.railEdge; d.grain = a.grain;
        d.gx = a.gx; d.gy = a.gy; d.gr = a.gr; d.ga = a.ga; d.gc = a.gc;
        d.beam = a.beam; d.beamX0 = a.beamX0; d.beamX1 = a.beamX1; d.beamA = a.beamA; d.beamC = a.beamC;
        d.line = a.line; d.lineA = a.lineA; d.lineFrom = a.lineFrom; d.lineTo = a.lineTo;
        d.bgType = a.bgType; d.bgColors = a.bgColors; d.bgAngle = a.bgAngle; d.bgDim = a.bgDim;
    }

    private static float f(JSONObject o, String k, float def, float lo, float hi) {
        double v = o.optDouble(k, def);
        if (Double.isNaN(v)) v = def;
        return (float) Math.max(lo, Math.min(hi, v));
    }

    /** #RGB, #RRGGBB o #AARRGGBB; si no se entiende, el valor de antes. */
    static int color(String s, int def) {
        if (s == null) return def;
        s = s.trim();
        if (s.startsWith("#")) s = s.substring(1);
        try {
            if (s.length() == 3) s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
            if (s.length() == 6) return 0xFF000000 | (int) Long.parseLong(s, 16);
            if (s.length() == 8) return (int) Long.parseLong(s, 16);
        } catch (NumberFormatException ignored) { }
        return def;
    }

    /** El fondo: la base, los resplandores, el haz diagonal y la línea de luz de arriba (como Panorama). */
    static void paint(Canvas c, float w, float h, boolean light) {
        Mode d = m(light);
        c.drawColor(d.base);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
        if ("gradient".equals(d.bgType) && d.bgColors.length >= 2) {
            // como CSS: 0° hacia arriba, 90° hacia la derecha, 135° hacia abajo a la derecha
            double a = Math.toRadians(d.bgAngle);
            float dx = (float) Math.sin(a), dy = (float) -Math.cos(a), L = (Math.abs(w * dx) + Math.abs(h * dy)) / 2;
            p.setShader(new LinearGradient(w / 2 - dx * L, h / 2 - dy * L, w / 2 + dx * L, h / 2 + dy * L, d.bgColors, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        } else if ("image".equals(d.bgType) && bgImage != null) {
            float k = Math.max(w / bgImage.getWidth(), h / bgImage.getHeight()), iw = bgImage.getWidth() * k, ih = bgImage.getHeight() * k;
            c.drawBitmap(bgImage, null, new android.graphics.RectF((w - iw) / 2, (h - ih) / 2, (w + iw) / 2, (h + ih) / 2), p);
        }
        if (d.bgDim > 0 && !"color".equals(d.bgType)) c.drawColor(Aurora.a(0xFF000000, d.bgDim));
        float u = Math.max(w, h);
        for (int i = 0; i < d.gc.length; i++) {
            if (d.ga[i] <= 0f) continue;
            p.setShader(new RadialGradient(w * d.gx[i], h * d.gy[i], Math.max(1f, u * d.gr[i]),
                new int[]{Aurora.a(d.gc[i], d.ga[i]), Aurora.a(d.gc[i], 0f)}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
        }
        if (d.beam && d.beamA > 0f && d.beamX1 != d.beamX0) {
            p.setShader(new LinearGradient(w * d.beamX0, 0, w * d.beamX1, h * 0.35f,
                new int[]{Aurora.a(d.beamC, 0f), Aurora.a(d.beamC, d.beamA), Aurora.a(d.beamC, 0f)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
        }
        if (d.line && d.lineA > 0f) {
            float lh = Math.max(1f, h * 0.004f), ly = h * 0.001f;
            p.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{Aurora.a(d.lineFrom, 0f), d.lineFrom | 0xFF000000, d.lineTo | 0xFF000000, Aurora.a(d.lineTo, 0f)},
                new float[]{0.02f, 0.25f, 0.65f, 0.97f}, Shader.TileMode.CLAMP));
            p.setAlpha(Math.round(255 * d.lineA));
            c.drawRect(0, ly, w, ly + lh, p);
        }
    }

    /** Texto corto para la galería. */
    static String desc() {
        String by = author.isEmpty() ? "" : " Hecho por " + author + ".";
        return loaded
            ? "Tu tema hecho en iGarage Studio, " + (boxes != null ? "con tu propia distribución de los cuadros." : "con la distribución de Premium Cards.") + by + " «Editar» abre iGarage Studio; «Importar» carga otro archivo .json."
            : "Diseña tu propio tema en la app iGarage Studio: colores, vidrio, resplandores y luces, con vista previa. Se envía a iGARAGE con un botón, o se importa como archivo .json. Sin tema, se ve como Panorama.";
    }
}
