package com.garageos.launcher;

/** Pure geometry in Garage design units. No Android dependency. */
final class CompactMap {
    final float width, height, dock, player, panel, y, gap, touch;
    CompactMap(float w, float h, float unit, boolean labels, boolean dockOn) {
        width = Math.min(450, w * .365f);
        touch = Math.max(48, (float)Math.ceil(48 * unit));
        dock = !dockOn ? 0 : Math.max(touch, labels ? 66 : 48);
        height = h - dock - 46;
        gap = 16;
        player = Math.max(196, Math.min(242, height * .395f));
        panel = Math.max(198, Math.min(258, height * .405f));
        y = 46 + (height - player - gap - panel) * .44f;
    }
    static int night(int c, int level) {
        int r=c>>16&255, g=c>>8&255, b=c&255;
        int l=(54*r+183*g+19*b)>>8;
        // White road surfaces and near-black lettering need separate curves.
        // Avoid turning every midtone (buildings, symbols, minor labels) into a highlight.
        int road=Math.max(0,Math.min(r,Math.min(g,b))-245)*8;
        int label=Math.min(171, Math.max(0,158-l)*2);
        // Keep colored points of interest subdued relative to dark neutral lettering.
        if (Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>42) label=label*2/3;
        int arterial=r>242 && b<188 && g>128 ? 99 : 0;
        int v=14+Math.max(0,237-l)/14+Math.max(road,Math.max(label,arterial));
        v=Math.min(181,v*(level==0?80:level==1?100:113)/100);
        return (c&0xff000000) | (v<<16) | ((v+4+v/18)<<8) | (v+14+v/4);
    }
    boolean fits() {
        return width >= 350 && touch <= 48 && height >= player + gap + panel + 24;
    }
}
