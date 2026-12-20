package com.garageos.launcher;

/**
 * iGARAGE solo tiene la versión de GitHub (sin Google Play, sin cobros ni licencias). PLAY queda en false como
 * constante para que el compilador quite el código de Play que sigue en el resto de la app (se limpiará aparte).
 */
final class Canal {
    private Canal() { }

    static final boolean PLAY = false;
}
