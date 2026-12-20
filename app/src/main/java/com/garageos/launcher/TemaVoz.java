package com.garageos.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * iGARAGE 1.12.13 · las herramientas del asistente para temas y cuadros (Voz → Main → aquí): listar temas, cambiar
 * el color de acento (también por nombre o código de pintura) y, en el tema propio, cambiar la función visible de un
 * cuadro, moverlo o cambiarle el tamaño y asignar una acción a un gesto. Los cambios del tema propio pasan por la misma
 * revisión que un archivo importado ({@link ThemeCheck}) y se guardan como el tema de siempre.
 */
final class TemaVoz {
    private TemaVoz() { }

    static String run(Main act, String tool, JSONObject a) throws Exception {
        if ("self.theme.list".equals(tool)) {
            JSONArray l = new JSONArray();
            for (String id : Prem.IDS) {
                if (Custom.ID.equals(id) && !Custom.loaded) continue;
                l.put(new JSONObject().put("id", id).put("name", Prem.name(id)));
            }
            String on = act.prefs.getString("premium_theme", null);
            return new JSONObject().put("themes", l).put("active", on == null ? "none" : on)
                .put("custom", Custom.loaded ? Custom.name : "").toString();
        }
        if ("self.theme.set_accent".equals(tool)) {
            String want = a.optString("color").trim();
            int c = Custom.color(want, 1);
            String name = want;
            if (c == 1) {
                String k = Voz.norm(want);
                String[] best = null;
                for (String[] r : PaintColors.LIST) {
                    if (r[2] == null) continue;
                    String n = Voz.norm(r[1]), code = Voz.norm(r[0]);
                    if (k.equals(code) || k.equals(n)) { best = r; break; }
                    if (best == null && !k.isEmpty() && (n.contains(k) || k.contains(n))) best = r;
                }
                if (best == null) return "error: no conozco el color «" + want + "». Usa #RRGGBB o un nombre de pintura (por ejemplo Miami Blue).";
                c = PaintColors.color(best);
                name = best[1] + " (" + best[0] + ")";
            }
            c |= 0xFF000000;
            act.prefs.edit().putInt("accent", c).apply();
            act.applyAccent();
            act.rebuild();
            return "acento: " + name + String.format(" #%06X", c & 0xFFFFFF);
        }
        // lo demás cambia el tema propio
        String js = act.prefs.getString(Custom.PREF, null);
        if (js == null || !Custom.loaded) return "error: no hay tema propio; créalo en iGarage Studio";
        JSONObject o = new JSONObject(js);
        String key = act.vertical && o.has("boxesPortrait") ? "boxesPortrait" : "boxes";
        JSONArray boxes = o.optJSONArray(key);
        if (boxes == null) return "error: el tema propio usa la distribución de siempre; en iGarage Studio toca «Mover y cambiar tamaño»";
        int cx = "boxesPortrait".equals(key) ? 8 : 12, cy = "boxesPortrait".equals(key) ? 12 : 8;
        if ("self.box.list".equals(tool)) {
            JSONArray l = new JSONArray();
            for (int i = 0; i < boxes.length(); i++) {
                JSONObject e = boxes.getJSONObject(i);
                l.put(new JSONObject().put("functions", ids(e))
                    .put("x", Math.round(e.optDouble("x") * cx)).put("y", Math.round(e.optDouble("y") * cy))
                    .put("w", Math.round(e.optDouble("w") * cx)).put("h", Math.round(e.optDouble("h") * cy))
                    .put("actions", e.optJSONObject("actions") == null ? new JSONObject() : e.optJSONObject("actions")));
            }
            return new JSONObject().put("grid", cx + "x" + cy).put("boxes", l).toString();
        }
        String fn = a.optString("box").trim();
        int k = -1;
        for (int i = 0; i < boxes.length() && k < 0; i++) if (contains(ids(boxes.getJSONObject(i)), fn)) k = i;
        if (k < 0) return "error: ningún cuadro tiene «" + fn + "». Usa self.box.list para ver los cuadros.";
        JSONObject e = boxes.getJSONObject(k);
        if ("self.box.show".equals(tool)) {
            String f = a.optString("function").trim();
            if (act.cardsUi.showFn(f)) return "true";
            return "error: ese cuadro no puede mostrar «" + f + "». Sus funciones: " + ids(e)
                + ". Para otra, asigna un gesto show:" + f + " con self.box.set_gesture.";
        }
        if ("self.box.move".equals(tool)) {
            int x = a.optInt("x", Math.round((float) e.optDouble("x") * cx)), y = a.optInt("y", Math.round((float) e.optDouble("y") * cy));
            int w = a.optInt("w", Math.round((float) e.optDouble("w") * cx)), h = a.optInt("h", Math.round((float) e.optDouble("h") * cy));
            e.put("x", x / (double) cx).put("y", y / (double) cy).put("w", w / (double) cx).put("h", h / (double) cy);
        } else if ("self.box.set_gesture".equals(tool)) {
            String g = a.optString("gesture"), ac = a.optString("action").trim();
            if (!contains(new JSONArray(java.util.Arrays.asList(Custom.GESTURES)), g)) return "error: gesto «" + g + "» no existe";
            if (!Custom.actionOk(ac)) return "error: acción «" + ac + "» no vale";
            JSONObject acts = e.optJSONObject("actions");
            if (acts == null) { acts = new JSONObject(); e.put("actions", acts); }
            acts.put(g, ac);
        } else return "error: unknown tool " + tool;
        String err = ThemeStudio.store(act.prefs, o.toString());
        if (err != null) return "error: " + err;
        act.rebuild();
        return "true";
    }

    private static JSONArray ids(JSONObject e) {
        JSONArray l = e.optJSONArray("ids");
        return l != null ? l : new JSONArray().put(e.optString("id"));
    }

    private static boolean contains(JSONArray l, String v) {
        for (int i = 0; i < l.length(); i++) if (l.optString(i).equals(v)) return true;
        return false;
    }
}
