package com.garageos.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * iGARAGE · tema «Panorama» (fase 4). Inspirado en la sensación de las cabinas nuevas: azul noche, tarjetas de
 * vidrio azulado, brillos azul hielo y violeta y un haz de luz en diagonal. Diseño propio (sin marcas ni piezas de
 * terceros). Por ahora usa la distribución de Premium Cards ({@link Prem#cards()} es true con este tema) y cambia solo
 * sus colores y el fondo; Cards pregunta aquí con {@link Cards#pano()}.
 */
final class Panorama {
    private Panorama() { }

    static final String ID = "panorama";
    /** Acento azul hielo de Panorama (si el usuario no eligió otro color). */
    static final int ICE = 0xFF5EC8FF;
    static final int VIOLET = 0xFF8A7BFF;

    static int base(boolean l) { return l ? 0xFFDFE5EE : 0xFF06080E; }
    static int glass(boolean l) { return l ? 0xFFF7F9FC : 0xFF111827; }
    static int glassEdge(boolean l) { return l ? 0xFFFFFFFF : 0x1F9FC4FF; }
    static int pill(boolean l) { return l ? 0xF7FFFFFF : 0xF0111827; }
    static int pillEdge(boolean l) { return l ? 0xFFFFFFFF : 0x229FC4FF; }
    static int pillIcon(boolean l) { return l ? 0xFF121826 : 0xFFE6EEF8; }
    static int soft(boolean l) { return l ? 0x0D0A1430 : 0x14A0C0FF; }
    static int tile(boolean l) { return l ? 0xFFE9EEF5 : 0xFF1A2232; }
    static int track(boolean l) { return l ? 0xFFCDD5E1 : 0xFF2A3446; }
    static int rail(boolean l) { return l ? 0xFFF2F5F9 : 0xFF0A0E18; }
    static int railEdge(boolean l) { return l ? 0x140A1430 : 0x1F5EC8FF; }
    static int grain(boolean light) { return light ? 3 : 5; }

    /** Azul noche con un brillo azul arriba a la izquierda, violeta abajo a la derecha y un haz de luz en diagonal. */
    static void paint(Canvas c, float w, float h, boolean light) {
        c.drawColor(base(light));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float u = Math.max(w, h);
        p.setShader(new RadialGradient(w * 0.18f, 0, u * 0.62f,
            new int[]{Aurora.a(0xFF4678FF, light ? 0.16f : 0.26f), Aurora.a(0xFF4678FF, 0f)}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w, h, u * 0.55f,
            new int[]{Aurora.a(0xFF8C5AFF, light ? 0.12f : 0.22f), Aurora.a(0xFF8C5AFF, 0f)}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        // haz diagonal (como un reflejo sobre el vidrio)
        float x0 = w * 0.42f, x1 = w * 0.62f;
        p.setShader(new LinearGradient(x0, 0, x1, h * 0.35f,
            new int[]{Aurora.a(0xFF6EA0FF, 0f), Aurora.a(0xFF6EA0FF, light ? 0.06f : 0.08f), Aurora.a(0xFF6EA0FF, 0f)},
            new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        // línea de luz azul-violeta arriba, a lo ancho
        float lh = Math.max(1f, h * 0.004f), ly = h * 0.001f;
        p.setShader(new LinearGradient(0, 0, w, 0,
            new int[]{Aurora.a(ICE, 0f), ICE, VIOLET, Aurora.a(VIOLET, 0f)}, new float[]{0.02f, 0.25f, 0.65f, 0.97f}, Shader.TileMode.CLAMP));
        p.setAlpha(light ? 150 : 210);
        c.drawRect(0, ly, w, ly + lh, p);
    }
}
