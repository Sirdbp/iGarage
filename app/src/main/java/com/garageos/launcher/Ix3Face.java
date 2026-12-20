package com.garageos.launcher;

import android.graphics.*;
import android.os.SystemClock;

/** Esfera del asistente (todos los temas). Coordenadas en un disco de radio 50. */
final class Ix3Face {
    /** Color elegido en Ajustes: theme (acento del tema), blue, teal, green, violet, red, amber, silver. */
    static volatile String color = "theme";
    private static final String[] KEYS = {"theme", "blue", "teal", "green", "violet", "red", "amber", "silver"};
    static final String[] LABELS = {"Del tema", "Azul", "Turquesa", "Verde", "Violeta", "Rojo", "Ámbar", "Plata"};
    private static final float[] HUES = {-1, 205, 178, 140, 272, 358, 36, 205};
    static int index(String key) { for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i; return 0; }
    static String key(int i) { return KEYS[Math.max(0, Math.min(KEYS.length - 1, i))]; }

    /** Tono de destino (grados) y si va sin color (plata). La paleta original es azul (~205°). */
    private static float targetHue() {
        int i = index(color);
        if (i > 0) return HUES[i];
        float[] hsv = new float[3];
        Color.colorToHSV(Main.RED, hsv);
        return hsv[1] < 0.18f ? -2 : hsv[0];   // acento gris o blanco: plata
    }

    /** Pasa un color de la paleta original (azul) al color elegido, con la misma luz y transparencia. */
    static int tint(int argb) {
        float t = targetHue();
        if (t == -1) return argb;
        float[] hsv = new float[3];
        Color.colorToHSV(argb, hsv);
        boolean silver = t == -2 || "silver".equals(color);
        if (silver) hsv[1] *= 0.12f;
        else hsv[0] = ((hsv[0] + t - 205) % 360 + 360) % 360;
        return Color.HSVToColor(Color.alpha(argb), hsv);
    }
    static final int LISTEN = 30, CONNECT = 31, THINK = 32, SPEAK = 33, HELLO = 34;
    static final String[] names = {
        "Sereno",
        "Sonrisa",
        "Risa",
        "Divertido",
        "Triste",
        "Enfado",
        "Llanto",
        "Cariño",
        "Timidez",
        "Sorpresa",
        "Asombro",
        "Reflexión",
        "Guiño izquierdo",
        "Seguridad",
        "Descanso",
        "Beso",
        "Picardía",
        "Determinación",
        "Sueño",
        "Juguetón",
        "Confusión",
        "Guiño derecho",
        "Mira a la izquierda",
        "Mira a la derecha",
        "Mira arriba",
        "Mira abajo",
        "Arriba a la izquierda",
        "Arriba a la derecha",
        "Abajo a la izquierda",
        "Abajo a la derecha",
        "Escucha",
        "Conectando",
        "Pensando",
        "Hablando",
        "Saludo",
        "Asiente",
        "Niega",
        "Doble parpadeo",
        "Curiosidad",
        "Concentración",
        "Alerta",
        "Duda",
        "Búsqueda",
        "Aprobación",
        "Despedida",
        "Respiración",
        "Entusiasmo",
    };
    // Mirada X/Y, giro, semiancho, alturas, inclinación, arco, rebote.
    private static final int[][] poses = {
        {-4, -2, 9, 15, 9, 9, -9, 0, 0}, // Sereno
        {0, 0, 0, 14, 4, 4, 0, 8, 0}, // Sonrisa
        {0, -2, -6, 13, 3, 3, 2, 11, 4}, // Risa
        {4, -2, 13, 14, 5, 9, 4, 5, 2}, // Divertido
        {0, 7, -6, 13, 6, 6, 20, -3, 0}, // Triste
        {0, 1, 0, 15, 6, 6, -24, 0, 0}, // Enfado
        {0, 5, 0, 13, 3, 3, 16, -8, 2}, // Llanto
        {1, -1, -13, 15, 7, 7, 6, 6, 1}, // Cariño
        {-7, 6, 12, 11, 5, 5, 7, 3, 0}, // Timidez
        {0, -4, 0, 13, 15, 15, 0, 0, 3}, // Sorpresa
        {3, -6, -10, 15, 16, 13, 0, 1, 2}, // Asombro
        {6, -7, -8, 13, 6, 11, 5, 0, 0}, // Reflexión
        {0, 0, -9, 14, 1, 10, 0, 3, 0}, // Guiño izquierdo
        {0, 0, 6, 16, 5, 5, -8, 0, 0}, // Seguridad
        {0, 3, 0, 15, 2, 2, 0, -5, 0}, // Descanso
        {0, -1, 10, 11, 4, 4, 9, 4, 1}, // Beso
        {-3, -1, -12, 13, 10, 4, -8, 3, 1}, // Picardía
        {1, -2, 0, 15, 8, 8, -15, 0, 0}, // Determinación
        {0, 8, 9, 14, 3, 3, 1, -1, 1}, // Sueño
        {0, -1, -12, 14, 8, 12, -6, 4, 3}, // Juguetón
        {-2, 1, 14, 12, 11, 5, 8, -2, 0}, // Confusión
        {0, 0, 9, 14, 10, 1, 0, 3, 0}, // Guiño derecho
        {-12, 0, -3, 12, 9, 9, 0, 0, 0}, // Mira a la izquierda
        {12, 0, 3, 12, 9, 9, 0, 0, 0}, // Mira a la derecha
        {0, -12, 0, 14, 8, 8, 0, 1, 0}, // Mira arriba
        {0, 12, 0, 14, 7, 7, 0, -1, 0}, // Mira abajo
        {-10, -9, -7, 12, 9, 9, 0, 0, 0}, // Arriba a la izquierda
        {10, -9, 7, 12, 9, 9, 0, 0, 0}, // Arriba a la derecha
        {-10, 9, 6, 12, 7, 7, 0, -2, 0}, // Abajo a la izquierda
        {10, 9, -6, 12, 7, 7, 0, -2, 0}, // Abajo a la derecha
        {0, -1, 0, 13, 12, 12, 0, 1, 1}, // Escucha
        {0, 0, 0, 11, 7, 7, 0, 0, 0}, // Conectando
        {0, -5, 0, 12, 6, 6, 0, 0, 0}, // Pensando
        {0, 0, 0, 15, 9, 9, -3, 2, 2}, // Hablando
        {-2, -2, 0, 14, 6, 6, 0, 6, 2}, // Saludo
        {0, 0, 0, 14, 9, 9, -5, 0, 0}, // Asiente
        {0, 0, 0, 14, 6, 6, -6, 0, 0}, // Niega
        {0, 0, 0, 15, 10, 10, 0, 0, 0}, // Doble parpadeo
        {2, 0, -16, 12, 13, 8, 2, 0, 0}, // Curiosidad
        {0, 1, 0, 16, 3, 3, -4, 0, 0}, // Concentración
        {0, -3, 0, 12, 14, 14, -11, 0, 0}, // Alerta
        {0, 3, 4, 15, 4, 11, 4, -1, 0}, // Duda
        {0, 0, 0, 13, 8, 8, 0, 0, 0}, // Búsqueda
        {0, 2, 0, 15, 5, 5, 3, 7, 2}, // Aprobación
        {0, 1, 0, 14, 4, 4, 2, 5, 1}, // Despedida
        {0, 0, 0, 15, 7, 7, 0, -2, 0}, // Respiración
        {0, -3, 0, 14, 9, 9, 1, 6, 5}, // Entusiasmo
    };
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path eye = new Path();
    private final RectF oval = new RectF(-46,-46,46,46);
    private Shader ocean, pearl, rim;
    private int glowListen, glowIdle, browColor;
    private String builtFor;

    private static int[] tints(int... c) { for (int i = 0; i < c.length; i++) c[i] = tint(c[i]); return c; }

    /** Rehace los degradados cuando cambia el color elegido o el acento del tema. */
    private void colors() {
        String k = color + Main.RED;
        if (k.equals(builtFor)) return;
        builtFor = k;
        ocean = new RadialGradient(4,-19,68,
            tints(0xff21c0d4,0xff087cab,0xff004c87,0xff002458,0xff0368ac),
            new float[]{0,.42f,.72f,.91f,1},Shader.TileMode.CLAMP);
        pearl = new RadialGradient(-31,23,65,
            tints(0xf9ded9cb,0xc1c3c2b9,0x5676b6cb,0x002f98b4),
            new float[]{0,.42f,.76f,1},Shader.TileMode.CLAMP);
        rim = new LinearGradient(0,-46,0,46,
            tints(0xffb8f6ff,0x2245bcff,0x0876cfff,0x990088ff),
            null,Shader.TileMode.CLAMP);
        glowListen = tint(0x8838eaff);
        glowIdle = tint(0x340073ff);
        browColor = tint(0xdf007ec4);
    }
    private int last = -1;
    private long since;
    private final float[] from = new float[9], now = new float[9];

    void draw(Canvas c,float cx,float cy,float radius,int id) {
        colors();
        long t=SystemClock.uptimeMillis();
        if (id!=last) {
            System.arraycopy(now,0,from,0,9);
            since=last<0 ? t-300 : t;
            last=id;
        }
        float mix=Math.min(1,(t-since)/270f);
        mix=mix*mix*(3-2*mix);
        int[] target=poses[id];
        for(int i=0;i<9;i++) now[i]=from[i]+(target[i]-from[i])*mix;
        float phase=(t-since)%1800/1800f;
        float pulse=(float)Math.sin(phase*Math.PI*2);
        float fast=(float)Math.sin(phase*Math.PI*6);
        float dx=now[0],dy=now[1],tilt=now[2];
        float blink=Math.min(1,Math.abs(t%4300-2150)/110f);
        float level=1;
        switch(id) {
            case CONNECT: dx+=pulse*9; dy+=5*Math.cos(phase*Math.PI*2); break;
            case THINK: dx+=pulse*8; tilt+=pulse*6; break;
            case SPEAK: level+=.28f*fast; break;
            case HELLO: tilt+=12*pulse; break;
            case 35: dy+=9*fast; break;
            case 36: dx+=11*fast; break;
            case 37: blink=Math.min(1,Math.min(Math.abs(phase-.25f),Math.abs(phase-.46f))*13); break;
            case 40: level+=.2f*fast; break;
            case 42: dx+=12*pulse; dy+=4*fast; break;
            case 43: dy+=6*pulse; break;
            case 44: tilt+=14*fast; break;
            case 45: level+=.52f*pulse; break;
            case 46: tilt+=5*fast; break;
            default: dx+=1.35f*pulse;
        }
        c.save();
        c.translate(cx,cy);
        float scale=radius/50f*(1+.014f*pulse);
        c.scale(scale,scale);
        c.translate(0,now[8]*fast*.58f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(id==LISTEN ? glowListen : glowIdle);
        c.drawCircle(0,0,48+1.5f*pulse,p);
        p.setColor(Color.WHITE);
        p.setShader(ocean);
        c.drawCircle(0,0,46,p);
        p.setShader(pearl);
        c.drawCircle(0,0,46,p);
        p.setShader(rim);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.4f);
        c.drawOval(oval,p);
        p.setShader(null);
        c.rotate(tilt);
        for(int side=-1;side<=1;side+=2) {
            c.save();
            float x=side*20+dx;
            c.translate(x,dy);
            c.rotate(side*now[6]);
            float w=now[3]*(1-.16f*Math.max(0,dx*side/12f));
            float h=Math.max(1.55f,now[side<0?4:5]*level*blink);
            float arch=now[7]*blink;
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(2.4f);
            p.setColor(browColor);
            float brow=-h-7+(id==11||id==41 ? side*3 : 0);
            eye.reset();
            eye.moveTo(-w*.86f,brow+1);
            eye.quadTo(0,brow-3,w*.72f,brow);
            c.drawPath(eye,p);
            eye.reset();
            eye.moveTo(-w,0);
            eye.cubicTo(-w,-h-arch,-w*.62f,-h-arch,0,-h-arch);
            eye.cubicTo(w*.72f,-h-arch,w,-h*.75f,w,0);
            eye.cubicTo(w,h,w*.53f,h-arch,0,h-arch);
            eye.cubicTo(-w*.7f,h-arch,-w,h*.82f,-w,0);
            eye.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xfff4fbff);
            c.drawPath(eye,p);
            p.setStyle(Paint.Style.STROKE);
            c.restore();
        }
        c.restore();
    }
}
