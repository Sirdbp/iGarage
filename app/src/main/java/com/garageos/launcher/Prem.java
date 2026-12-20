package com.garageos.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;

/**
 * Temas premium (2.24): el tema en uso y sus colores. Main pide aquí los colores y el fondo, así Aurora y Cobalto
 * comparten la barra de arriba, «Solo mapa», las transiciones y la barra de apps.
 */
final class Prem {
    private Prem() { }

    static final String[] IDS = {Ix3.ID, Aurora.ID, Cobalto.ID, Faro.ID, Carbono.ID, Cards.ID, Cockpit.ID, Mirage.ID, Panorama.ID, Custom.ID};
    static String style = Aurora.ID;

    static boolean known(String id) { return Aurora.ID.equals(id) || Cobalto.ID.equals(id) || Faro.ID.equals(id) || Carbono.ID.equals(id) || Cards.ID.equals(id) || Cockpit.ID.equals(id) || Mirage.ID.equals(id) || Panorama.ID.equals(id) || Ix3.ID.equals(id) || Custom.ID.equals(id); }

    static boolean free(String id) { return true; }   // iGARAGE (uso personal): todos los temas incluidos, sin licencia
    static boolean cob() { return Cobalto.ID.equals(style); }
    static boolean faro() { return Faro.ID.equals(style); }
    static boolean carb() { return Carbono.ID.equals(style); }
    static boolean cards() { return Cards.ID.equals(style) || pano() || mine() || ix3(); }
    /** iGARAGE: Panorama (usa la distribución de Premium Cards con sus colores). */
    static boolean ix3() { return Ix3.ID.equals(style); }
    static boolean pano() { return Panorama.ID.equals(style); }
    /** iGARAGE: el tema propio del Diseñador de temas (también con la distribución de Premium Cards). */
    static boolean mine() { return Custom.ID.equals(style); }
    /** Los temas que usan la distribución de Premium Cards (para Main: ajustes, lado del reproductor, etc.). */
    static boolean cardsId(String id) { return Cards.ID.equals(id) || Panorama.ID.equals(id) || Ix3.ID.equals(id) || Custom.ID.equals(id); }
    static boolean cockpit() { return Cockpit.ID.equals(style); }
    /** Mirage Glass (2.46): vidrio sobre un fondo elegido; no es de la familia Faro (arma todo con sus propias piezas). */
    static boolean mirage() { return Mirage.ID.equals(style); }
    /** Faro, Carbono, Premium Cards y Sport Cockpit comparten el mapa limpio y las piezas de las tarjetas. */
    static boolean faroFam() { return faro() || carb() || cards() || cockpit(); }
    /** Solo Aurora tiene «Solo mapa» (Cobalto y Faro son fijos). */
    static boolean mapOnlyOk() { return Aurora.ID.equals(style); }

    static String name(String id) { return Ix3.ID.equals(id) ? "BMW iX3 · Panoramic" : Custom.ID.equals(id) ? Custom.name : Panorama.ID.equals(id) ? "Panorama" : Cobalto.ID.equals(id) ? "Cobalto" : Faro.ID.equals(id) ? "Faro" : Carbono.ID.equals(id) ? "Carbono" : Cards.ID.equals(id) ? "Premium Cards" : Cockpit.ID.equals(id) ? "Sport Cockpit" : Mirage.ID.equals(id) ? "Mirage Glass" : "Aurora"; }
    static String desc(String id) {
        if (Ix3.ID.equals(id)) return "Mapa panorámico, música y cuatro accesos de la barra. Mantén pulsado un acceso para personalizarlo. Desliza entre las pestañas de la tarjeta inferior. La barra fina tiene su propio ajuste de nombres.";
        if (Custom.ID.equals(id)) return Custom.desc();
        if (Panorama.ID.equals(id))
            return "Azul noche con tarjetas de vidrio, brillos azul hielo y violeta, un haz de luz en diagonal y una línea de luz arriba. El reproductor, el mapa, la hora, el clima y el mantenimiento en tres columnas. Hecho para iGARAGE.";
        if (Mirage.ID.equals(id))
            return "Tarjetas de vidrio sobre el fondo de pantalla que elijas (9 incluidos o una imagen tuya). La ventana del celular de iGarage Connect va a un costado y, sin celular, muestra el mapa en vivo. La hora, el clima, el velocímetro en sus tres estilos y el reproductor con la carátula detrás del vidrio. Toca sostenido un espacio libre del fondo para cambiarlo.";
        if (Cockpit.ID.equals(id))
            return "Un tablero en píldora con tu color de acento: el velocímetro deportivo y el mapa redondos con el logo al medio, y la hora, el clima y la fecha en su pestaña. Desliza la píldora para agrandar el mapa o ver un video. Abajo, el reproductor con la carátula redonda y tus próximos mantenimientos (cámbialos de lado). La barra de apps va a un costado o abajo.";
        if (Cards.ID.equals(id))
            return "Tarjetas sobrias en tres columnas con tu color de acento: el reproductor alto con la carátula grande (se esconde hacia un lado y el mapa se agranda), el mapa con la ciudad, la hora en grande, el clima de los próximos días y el próximo mantenimiento con tres accesos a tus apps. La barra de apps va abajo o a un costado.";
        if (Carbono.ID.equals(id))
            return "Tarjetas limpias sobre un fondo carbón con textura y una luz suave desde abajo (o gris perla en claro). Tu vehículo en grande con el velocímetro y los dos mantenimientos más cercanos, el mapa con el reproductor y el clima flotando encima, y una barra de apps tipo píldora.";
        if (Faro.ID.equals(id))
            return "Fondo carbón (o perla en claro) con un haz de luz diagonal. A la izquierda, el velocímetro y un carro visto desde arriba que enciende los faros de noche; en el centro, el mapa integrado al fondo; a la derecha, el clima por horas y tus próximos mantenimientos, con el reproductor y la barra de apps debajo.";
        return Cobalto.ID.equals(id)
            ? "Azul noche en tres columnas: el mapa se difumina hasta el reproductor de carátula redonda, y tu vehículo muestra el velocímetro arriba, su foto en el medio y el mantenimiento abajo. La temperatura va sobre el mapa."
            : "Fondo con un arco de color difuminado y granulado, tarjetas translúcidas, la hora en grande con música, vehículo y clima arriba, el mapa a lo ancho y una barra tipo píldora. El botón «Solo mapa» agranda el mapa.";
    }

    static int base(boolean l) { return mirage() ? Mirage.base(l) : faroFam() ? Faro.base(l) : cob() ? Cobalto.base(l) : Aurora.base(l); }
    static int glass(boolean l) { return faroFam() ? Faro.glass(l) : cob() ? Cobalto.glassTop(l) : Aurora.glass(l); }
    static int glassEdge(boolean l) { return faroFam() ? Faro.glassEdge(l) : cob() ? Cobalto.glassEdge(l) : Aurora.glassEdge(l); }
    static int pill(boolean l) { return faroFam() ? Faro.pill(l) : cob() ? Cobalto.pill(l) : Aurora.pill(l); }
    static int pillEdge(boolean l) { return faroFam() ? Faro.pillEdge(l) : cob() ? Cobalto.pillEdge(l) : Aurora.pillEdge(l); }
    static int pillIcon(boolean l) { return faroFam() ? Faro.pillIcon(l) : cob() ? Cobalto.pillIcon(l) : Aurora.pillIcon(l); }
    static int soft(boolean l) { return faroFam() ? Faro.soft(l) : cob() ? Cobalto.soft(l) : Aurora.soft(l); }
    static float mapAlpha(boolean l) { return faroFam() ? Faro.mapAlpha(l) : cob() ? Cobalto.mapAlpha(l) : Aurora.mapAlpha(l); }

    private static Bitmap cache;
    private static String cacheKey;

    /** Fondo del tema en uso a media resolución, con grano; se guarda hasta que cambie el tamaño, el modo o el tema. */
    static Bitmap background(int w, int h, boolean light, int accent) {
        if (mirage() && Mirage.app != null) {
            // Mirage Glass: el fondo elegido casi a resolución completa (es lo que más se ve) y su copia desenfocada
            String mk = style + ":" + w + "x" + h + ":" + light + ":" + Mirage.key();
            if (cache != null && !cache.isRecycled() && mk.equals(cacheKey) && Mirage.blur != null) return cache;
            Bitmap mb = Mirage.background(Math.max(64, w), Math.max(64, h), light);
            cache = mb;
            cacheKey = mk;
            return mb;
        }
        int bw = Math.max(64, w / 2), bh = Math.max(64, h / 2);
        String key = style + (mine() ? "#" + Custom.rev : "") + ":" + bw + "x" + bh + ":" + light + ":" + accent;
        if (cache != null && !cache.isRecycled() && key.equals(cacheKey)) return cache;
        Bitmap b;
        try {
            b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            b.eraseColor(base(light));
            return b;
        }
        Canvas c = new Canvas(b);
        if (cockpit()) Cockpit.paint(c, bw, bh, light, accent);
        else if (cards()) Cards.paint(c, bw, bh, light, accent);
        else if (carb()) Carbono.paint(c, bw, bh, light, accent);
        else if (faro()) Faro.paint(c, bw, bh, light, accent);
        else if (cob()) Cobalto.paint(c, bw, bh, light, accent);
        else Aurora.paint(c, bw, bh, light, accent);
        if (cockpit()) Aurora.grain(b, Cockpit.grain(light));
        else if (cards()) Aurora.grain(b, Cards.grain(light));
        else if (carb()) Carbono.texture(b, light);
        else if (faro()) Aurora.grain(b, Faro.grain(light)); else Aurora.grain(b, light);
        cache = b;
        cacheKey = key;
        return b;
    }
}
