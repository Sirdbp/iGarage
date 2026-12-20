package com.garageos.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * iGARAGE 1.12.13 · revisa un tema .json antes de guardarlo (iGarage Studio, «Importar .json» y el asistente) y explica
 * en español qué está mal, en vez de solo decir «no es un tema». Lo que se sale de rango no es error: Custom lo ajusta.
 * Es la misma revisión que hace la pestaña JSON de iGarage Studio (allá además avisa de los campos desconocidos).
 */
final class ThemeCheck {
    private ThemeCheck() { }

    private static final String[] MODE_COLORS = {"base", "glass", "glassEdge", "pill", "pillEdge", "pillIcon", "soft", "tile", "track", "rail", "railEdge"};

    /** null si el tema sirve; si no, hasta 3 errores separados por « · ». */
    static String check(String json) {
        if (json == null || json.trim().isEmpty()) return "el archivo está vacío";
        JSONObject o;
        try {
            o = new JSONObject(json.trim());
        } catch (JSONException e) {
            return syntax(json.trim(), e.getMessage());
        }
        List<String> err = new ArrayList<String>();
        if (o.optInt("garageos_theme", 0) < 1) err.add("falta \"garageos_theme\": 1 (así se reconoce un tema de iGARAGE)");
        col(err, o, "accent", "accent");
        for (String m : new String[]{"dark", "light"}) {
            JSONObject d = o.optJSONObject(m);
            if (d == null) { if (o.has(m)) err.add("\"" + m + "\" debe ser un objeto { … }"); continue; }
            for (String k : MODE_COLORS) col(err, d, k, m + "." + k);
            JSONArray g = d.optJSONArray("glows");
            if (g != null) for (int i = 0; i < g.length(); i++) { JSONObject e = g.optJSONObject(i); if (e != null) col(err, e, "color", m + ".glows[" + i + "].color"); }
            JSONObject b = d.optJSONObject("beam");
            if (b != null) col(err, b, "color", m + ".beam.color");
            JSONObject l = d.optJSONObject("line");
            if (l != null) { col(err, l, "from", m + ".line.from"); col(err, l, "to", m + ".line.to"); }
            JSONObject bg = d.optJSONObject("background");
            if (bg != null) {
                one(err, bg, "type", Custom.BG_TYPES, m + ".background.type");
                JSONArray cs = bg.optJSONArray("colors");
                if (cs != null) for (int i = 0; i < cs.length(); i++)
                    if (Custom.color(cs.optString(i, ""), 1) == 1) err.add(m + ".background.colors[" + i + "]: color mal escrito «" + cs.optString(i, "") + "» (usa #RRGGBB)");
                if ("gradient".equals(bg.optString("type")) && (cs == null || cs.length() < 2)) err.add(m + ".background: un degradado necesita 2 o 3 colores");
                if ("image".equals(bg.optString("type")) && !o.optString("bgImage", "").startsWith("data:image/")) err.add(m + ".background: falta la imagen \"bgImage\"");
            }
        }
        JSONObject fo = o.optJSONObject("font");
        if (fo != null) one(err, fo, "family", Custom.FONTS, "font.family");
        JSONObject an = o.optJSONObject("anim");
        if (an != null) one(err, an, "enter", Custom.ANIMS, "anim.enter");
        JSONObject ic = o.optJSONObject("icons");
        if (ic != null) { one(err, ic, "style", Custom.ICON_STYLES, "icons.style"); col(err, ic, "color", "icons.color"); }
        JSONObject sh = o.optJSONObject("shadow");
        if (sh != null) col(err, sh, "color", "shadow.color");
        JSONObject kn = o.optJSONObject("knob");
        if (kn != null) {
            col(err, kn, "color", "knob.color");
            String a = kn.optString("action", "");
            if (!Custom.actionOk(a) || "default".equals(a) || a.startsWith("show:") || "next".equals(a) || "prev".equals(a))
                err.add("knob.action: «" + a + "» no vale; usa voice, app:PAQUETE o fn:FUNCIÓN");
        } else if (o.has("knob")) err.add("\"knob\" debe ser un objeto { … }");
        boxes(err, o.optJSONArray("boxes"), 12, 8, "boxes");
        boxes(err, o.optJSONArray("boxesPortrait"), 8, 12, "boxesPortrait");
        if (err.isEmpty()) return null;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < Math.min(3, err.size()); i++) { if (i > 0) s.append(" · "); s.append(err.get(i)); }
        if (err.size() > 3) s.append(" (y ").append(err.size() - 3).append(" más)");
        return s.toString();
    }

    private static void col(List<String> err, JSONObject o, String k, String where) {
        if (!o.has(k) || o.isNull(k)) return;
        String v = o.optString(k, "");
        if (v.trim().isEmpty()) return;   // vacío = el de siempre
        if (Custom.color(v, 1) == 1 && Custom.color(v, 2) == 2) err.add(where + ": color mal escrito «" + v + "» (usa #RRGGBB o #AARRGGBB)");
    }

    private static void one(List<String> err, JSONObject o, String k, String[] ok, String where) {
        if (!o.has(k)) return;
        if (!Arrays.asList(ok).contains(o.optString(k))) err.add(where + ": «" + o.optString(k) + "» no vale; usa " + join(ok));
    }

    /** La forma personalizada: de 3 a 48 nodos {x, y} de 0 a 1, con {cx, cy} opcionales (los dos o ninguno). */
    private static void path(List<String> err, Object p, String where) {
        if (!(p instanceof JSONArray)) { err.add(where + ": falta; la forma personalizada necesita una lista de nodos [{\"x\":0,\"y\":0}, …]"); return; }
        JSONArray a = (JSONArray) p;
        if (a.length() < Custom.PATH_MIN || a.length() > Custom.PATH_MAX) err.add(where + ": " + a.length() + " nodos; van de " + Custom.PATH_MIN + " a " + Custom.PATH_MAX);
        for (int i = 0; i < a.length(); i++) {
            JSONObject n = a.optJSONObject(i);
            String at = where + "[" + i + "]";
            if (n == null) { err.add(at + " debe ser un nodo {\"x\": …, \"y\": …}"); continue; }
            for (String k : new String[]{"x", "y", "cx", "cy", "r"}) {
                if (!n.has(k)) { if (k.equals("x") || k.equals("y")) err.add(at + ": falta «" + k + "»"); continue; }
                double d = n.optDouble(k, Double.NaN), hi = k.equals("r") ? 0.5 : 1;
                if (Double.isNaN(d) || d < 0 || d > hi) err.add(at + "." + k + ": «" + n.opt(k) + "» va de 0 a " + (k.equals("r") ? "0.5 (fracción del lado menor del cuadro)" : "1 (fracción del cuadro)"));
            }
            if (n.has("cx") != n.has("cy")) err.add(at + ": el punto de control lleva «cx» y «cy» juntos");
        }
    }

    private static String join(String[] a) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++) s.append(i == 0 ? "" : i == a.length - 1 ? " o " : ", ").append(a[i]);
        return s.toString();
    }

    private static void boxes(List<String> err, JSONArray a, int cx, int cy, String where) {
        if (a == null) return;
        List<String> used = new ArrayList<String>();
        List<int[]> rects = new ArrayList<int[]>();
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            String at = where + "[" + i + "]";
            if (e == null) { err.add(at + " debe ser un objeto { … }"); continue; }
            JSONArray ids = e.optJSONArray("ids");
            List<String> fns = new ArrayList<String>();
            if (ids != null) for (int k = 0; k < ids.length(); k++) fns.add(ids.optString(k, ""));
            else fns.add(e.optString("id", ""));
            for (String f : fns) {
                if (!Arrays.asList(Custom.BOX_IDS).contains(f)) err.add(at + ": función «" + f + "» no existe; usa " + join(Custom.BOX_IDS));
                else if (used.contains(f)) err.add(at + ": «" + f + "» ya está en otro cuadro (cada función va en un solo cuadro)");
                else used.add(f);
            }
            if (fns.size() > 1 && (fns.contains("map") || fns.contains("dock"))) err.add(at + ": el mapa y la barra de apps van solos en su cuadro");
            if (e.has("shape")) one(err, e, "shape", Custom.SHAPES, at + ".shape");
            if ("custom".equals(e.optString("shape"))) {
                path(err, e.opt("path"), at + ".path");
                if (e.has("pathRadius")) { double d = e.optDouble("pathRadius", Double.NaN); if (Double.isNaN(d) || d < 0 || d > 0.5) err.add(at + ".pathRadius: «" + e.opt("pathRadius") + "» va de 0 a 0.5"); }
            } else for (String k : new String[]{"path", "pathRadius"}) if (e.has(k)) err.add(at + "." + k + ": solo vale con \"shape\": \"custom\"");
            JSONObject ac = e.optJSONObject("actions");
            if (ac != null) {
                JSONArray names0 = ac.names();
                for (int k = 0; names0 != null && k < names0.length(); k++) {
                    String g = names0.optString(k);
                    if (!Arrays.asList(Custom.GESTURES).contains(g)) err.add(at + ".actions: gesto «" + g + "» no existe; usa " + join(Custom.GESTURES));
                    else if (!Custom.actionOk(ac.optString(g))) err.add(at + ".actions." + g + ": acción «" + ac.optString(g) + "» no vale (none, default, next, prev, voice, show:función, app:paquete o fn:función)");
                }
            }
            int x = Math.round((float) e.optDouble("x", 0) * cx), y = Math.round((float) e.optDouble("y", 0) * cy);
            int w = Math.round((float) e.optDouble("w", 0.25) * cx), h = Math.round((float) e.optDouble("h", 0.25) * cy);
            if (x < 0 || y < 0 || w < 1 || h < 1 || x + w > cx || y + h > cy) { err.add(at + ": se sale de la pantalla (x, y, w y h van de 0 a 1)"); continue; }
            String nm = fns.isEmpty() ? "?" : fns.get(0);
            for (int k = 0; k < rects.size(); k++) {
                int[] r = rects.get(k);
                if (x < r[0] + r[2] && r[0] < x + w && y < r[1] + r[3] && r[1] < y + h) err.add(at + ": «" + nm + "» se encima con «" + names.get(k) + "»");
            }
            rects.add(new int[]{x, y, w, h});
            names.add(nm);
        }
    }

    /** «at character 57» del mensaje de Android → línea y columna. */
    private static String syntax(String s, String msg) {
        String why = msg == null ? "" : msg;
        int at = -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("at character (\\d+)").matcher(why);
        if (m.find()) at = Integer.parseInt(m.group(1));
        String es = why.startsWith("Unterminated string") ? "falta cerrar unas comillas"
            : why.startsWith("Unterminated") ? "falta cerrar una llave o un corchete"
            : why.contains("Expected ':'") ? "falta «:» después del nombre"
            : why.contains("Expected a ',' or") ? "falta una coma o sobra algo"
            : why.contains("Expected literal value") ? "valor mal escrito (¿comillas o una coma de más?)"
            : why.contains("Names must be strings") ? "los nombres van entre comillas"
            : "JSON mal escrito";
        if (at < 0) return "error de sintaxis: " + es;
        int line = 1, col = 1;
        for (int i = 0; i < Math.min(at, s.length()); i++) { if (s.charAt(i) == '\n') { line++; col = 1; } else col++; }
        return "error de sintaxis en la línea " + line + ", columna " + col + ": " + es;
    }
}
