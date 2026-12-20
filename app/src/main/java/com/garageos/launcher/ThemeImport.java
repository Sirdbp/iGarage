package com.garageos.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

/**
 * iGARAGE · recibe un tema de la app «iGarage Studio» (sin pantalla propia). iGarage Studio la abre con
 * startActivityForResult y la acción {@link #ACTION}, con el JSON del tema en {@link #EXTRA_JSON}. Solo se acepta
 * de una app firmada con la misma llave que iGARAGE (así otra app no puede cambiar el tema). Guarda el tema,
 * lo deja puesto como «Tema propio» con su color de acento y vuelve al inicio.
 */
public final class ThemeImport extends Activity {
    static final String ACTION = "com.garageos.launcher.APLICAR_TEMA";
    static final String EXTRA_JSON = "tema_json";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        String err = null;
        String from = getCallingPackage();
        if (in == null || !ACTION.equals(in.getAction())) err = "pedido no válido";
        else if (from == null || getPackageManager().checkSignatures(from, getPackageName()) != PackageManager.SIGNATURE_MATCH)
            err = "solo se aceptan temas de iGarage Studio";
        else {
            SharedPreferences prefs = getSharedPreferences("launcher", MODE_PRIVATE);
            err = ThemeStudio.store(prefs, in.getStringExtra(EXTRA_JSON));
            if (err == null) {
                prefs.edit().putString("premium_theme", Custom.ID).putInt("accent", Custom.accent).apply();
            }
        }
        Intent r = new Intent();
        if (err != null) r.putExtra("error", I18n.t(err));
        setResult(err == null ? RESULT_OK : RESULT_CANCELED, r);
        if (err != null) Toast.makeText(this, I18n.t("No se pudo importar el tema:") + " " + I18n.t(err), Toast.LENGTH_LONG).show();
        finish();
    }
}
