# Formato de un tema de iGARAGE

Un tema es un archivo `.json`. Lo hace iGarage Studio: con los controles o escribiéndolo en la pestaña **JSON**. iGARAGE lo usa como «Tema propio».

Lo lee `Custom.java` y lo revisa `ThemeCheck.java`, los dos en iGARAGE. iGarage Studio hace la misma revisión mientras escribes.

**Reglas generales**

- Solo `"garageos_theme": 1` es obligatorio. Lo demás es opcional, y lo que falta toma el valor de Panorama.
- Los campos nuevos de iGarage Studio 1.3 (iGARAGE 1.12.13) no cambian los temas viejos. Un iGARAGE más viejo los ignora.
- La forma `custom` es de iGarage Studio 1.4: necesita iGARAGE 1.12.14 (el 1.12.13 no deja importar un tema que la usa).
- El redondeo por punto (`r` y `pathRadius`) es de iGarage Studio 1.5 y iGARAGE 1.12.15; el 1.12.14 lo ignora y deja las esquinas rectas.
- Los colores van como `#RRGGBB` o `#AARRGGBB`. El alfa va primero, como en Android. `#RGB` también vale.

## Arriba del todo

| Campo | Qué es | Valores |
|---|---|---|
| `garageos_theme` | versión del formato (obligatorio) | `1` |
| `name`, `author` | nombre y autor | texto (hasta 40) |
| `accent` | color de acento | color |
| `dark`, `light` | colores y fondo de cada modo | objeto (abajo) |
| `boxes` | cuadros en horizontal, rejilla de 12 × 8 | lista (abajo) |
| `boxesPortrait` | cuadros en vertical, rejilla de 8 × 12 | lista; sin ella, iGARAGE apila los cuadros solo |
| `font` | letra de iGARAGE | `{"family", "weight", "scale"}` |
| `shadow` | sombra de todos los cuadros | `{"on", "color", "alpha", "blur", "x", "y"}` |
| `anim` | entrada de los cuadros | `{"enter", "ms"}` |
| `icons` | íconos de la barra de apps | `{"style", "color"}` |
| `bgImage` | imagen de fondo | `"data:image/jpeg;base64,…"`, hasta unos 400 KB |
| `knob` | perilla: un botón redondo encima de todo (también del mapa de fondo) | `{"x", "y", "d", "action", "color"}` (abajo) |
| `bevel` | relieve 3D de las tarjetas | `{"on", "light", "dark"}` (abajo) |

**Letra** (`font`)

- `family`: `sans`, `condensed`, `serif` o `mono`. Son las letras que trae Android.
- `weight`: de 100 a 900.
- `scale`: de 0.85 a 1.25.

**Sombra** (`shadow`)

- `alpha`: de 0 a 1.
- `blur`: de 0 a 24 dp.
- `x` e `y`: de −12 a 12 dp.
- `"on": false` la apaga.

**Animación** (`anim`)

- `enter`: `none`, `fade`, `slide` o `scale`.
- `ms`: de 100 a 1500.

**Relieve** (`bevel`, desde iGARAGE 1.12.15; uno más viejo lo ignora)

- `light`: de 0 a 1, cuánta luz baja desde el borde de arriba de cada tarjeta.
- `dark`: de 0 a 1, cuánta sombra sube desde el borde de abajo.
- El borde también cambia: brillante arriba y oscuro abajo. Junto con una `shadow` grande, las tarjetas parecen flotar.
- `"on": false` lo quita.

**Perilla** (`knob`, desde iGARAGE 1.12.15; uno más viejo la ignora)

- `x` e `y`: el centro, de 0 a 1 en toda la pantalla (`0.5, 0.5` es el centro).
- `d`: el diámetro, de 0.06 a 0.4 del alto de la pantalla.
- `action`: qué hace al tocarla: `voice`, `app:PAQUETE` o `fn:FUNCIÓN` (las de los gestos, abajo). Por ejemplo `fn:nav` abre la navegación.
- `color`: el centro de la perilla. Sin él, el color de acento.
- Solo en horizontal. Sin `action` válida no aparece.

**Íconos** (`icons`)

- `style`: `plain`, `outline` (contorno) o `filled` (relleno).
- `color`: opcional. Sin él se usa el acento para el contorno o el relleno.

## Cada modo (`dark` y `light`)

**Colores:**

- `base`: el fondo
- `glass` y `glassEdge`: las tarjetas
- `pill`, `pillEdge` y `pillIcon`: la barra de apps
- `soft`: toques suaves
- `tile`: cuadritos
- `track`: pistas de las barras
- `rail` y `railEdge`: la barra lateral

**Luces:**

- `grain`: grano de 0 a 20.
- `glows`: hasta 4 resplandores `{"x", "y", "r", "color", "alpha"}`.
- `beam`: el haz diagonal `{"on", "x0", "x1", "color", "alpha"}`.
- `line`: la línea de luz de arriba `{"on", "from", "to", "alpha"}`.

**Fondo** (`background`):

- `type`:
  - `color`: la base, que es lo de siempre.
  - `gradient`: un degradado.
  - `image`: la imagen de `bgImage`.
- `colors`: de 2 a 3 colores, solo para el degradado.
- `angle`: de 0 a 360, como en CSS: 0 va hacia arriba, 90 hacia la derecha y 135 hacia abajo a la derecha.
- `dim`: de 0 a 0.9. Oscurece el degradado o la imagen.

Los resplandores, el haz y la línea se dibujan encima del fondo.

## Cada cuadro (`boxes` y `boxesPortrait`)

| Campo | Qué es |
|---|---|
| `id` o `ids` | una función, o varias en el mismo cuadro: `music`, `map`, `clock`, `weather`, `vehicle`, `dock`, `youtube`. Cada función va en un solo cuadro. El mapa y la barra de apps van solos. |
| `x`, `y`, `w`, `h` | posición y tamaño de 0 a 1. Se ajustan a la rejilla. Los cuadros no se pueden encimar. |
| `mode` | con varias funciones: `tabs` (pestañas) o `swipe` (deslizando, con puntitos). |
| `shape` | `round` (con radio `r` de 0 a 60 dp), `square`, `pill`, `circle`, `diagonal` o `custom` (por puntos, con `path`). |
| `path` | solo con `"shape": "custom"`: la figura del cuadro, nodo por nodo (abajo). |
| `pathRadius` | solo con `"shape": "custom"`: redondeo de todas las esquinas, de 0 a 0.5 (fracción del lado menor del cuadro). Un nodo con su propio `r` usa el suyo. |
| `glass` | opacidad del vidrio de este cuadro, de 0 a 1. Con 1 queda igual que el tema. |
| `shadow` | sombra propia (como la de arriba). `{"on": false}` la quita. |
| `actions` | qué hace cada gesto (abajo). |

### Forma personalizada (`path`)

Desde iGarage Studio 1.4 y iGARAGE 1.12.14. La figura es una lista de 3 a 48 nodos que se recorren en orden y se cierran solos, del último al primero.

- `x` e `y`: dónde va el nodo, de 0 a 1 dentro del cuadro: `{"x": 0, "y": 0}` es la esquina de arriba a la izquierda y `{"x": 1, "y": 1}` la de abajo a la derecha. Así la figura se estira con el cuadro en cualquier pantalla.
- `cx` y `cy` (opcionales, los dos juntos): el punto de control de una **curva cuadrática** desde este nodo hasta el siguiente. La curva sale hacia ese punto sin tocarlo. Sin ellos, el lado es recto.
- `r` (opcional, desde iGarage Studio 1.5 y iGARAGE 1.12.15): el **redondeo de la esquina** de ese nodo, de 0 a 0.5, en fracción del lado menor del cuadro (0.5 = la mitad del lado menor). Sin `r`, el nodo usa `pathRadius` del cuadro (0 si no hay).
  - La esquina se redondea con un arco que toca los dos lados; nunca pasa de la mitad de cada lado, así que un radio grande en un lado corto queda más chico.
  - Solo se redondea un nodo con sus dos lados rectos: si el lado que sale de él (su `cx`/`cy`) o el que llega (el `cx`/`cy` del nodo anterior) es curva, el `r` no hace nada.
- Todo va de 0 a 1, también los puntos de control. Así la figura nunca se sale del cuadro.

Ejemplo, un rectángulo con cada esquina distinta (arriba a la izquierda casi recta, arriba a la derecha muy redonda, abajo a la derecha con el redondeo general y abajo a la izquierda recta):

```json
{ "id": "vehicle", "x": 0.5, "y": 0.5, "w": 0.5, "h": 0.375, "shape": "custom", "pathRadius": 0.12,
  "path": [ { "x": 0, "y": 0, "r": 0.04 }, { "x": 1, "y": 0, "r": 0.45 }, { "x": 1, "y": 1 }, { "x": 0, "y": 1, "r": 0 } ] }
```

Ejemplo, una lágrima con la punta arriba a la izquierda:

```json
{ "id": "music", "x": 0.5, "y": 0, "w": 0.3333, "h": 0.5, "shape": "custom",
  "path": [ { "x": 0, "y": 0 },
            { "x": 0.55, "y": 0, "cx": 1, "cy": 0 },
            { "x": 1, "y": 0.45, "cx": 1, "cy": 1 },
            { "x": 0.55, "y": 1, "cx": 0, "cy": 1 },
            { "x": 0, "y": 0.55 } ] }
```

En iGarage Studio, en Cuadros, elige «Personalizada (por puntos)» o toca «Convertir a personalizada»: la forma de ahora (redondeada, píldora, círculo o diagonal) queda como puntos para seguir desde ahí. Con «Editar puntos»:

- arrastra un punto con el mouse o el dedo para moverlo;
- toca o haz clic en un borde para agregar un punto ahí (en una curva, la curva no cambia);
- doble toque o clic derecho en un punto lo quita (quedan al menos 3);
- el circulito de cada lado lo curva: arrástralo y queda el punto de control (el rombo); clic derecho en el rombo vuelve el lado recto;
- «Ajustar los puntos a la rejilla» los pone en doceavos del cuadro;
- toca un punto para elegirlo: aparece el tirador naranja sobre su esquina; arrástralo hacia adentro para redondearla más. También está el deslizante «Redondeo del punto elegido»;
- para elegir varios puntos: Shift + clic, arrastrar un recuadro dentro del cuadro, o mantener presionado un punto con el dedo. El deslizante cambia el redondeo de todos los elegidos y arrastrar uno los mueve juntos;
- «Redondeo de todas las esquinas» es el `pathRadius`; «Todas con el redondeo general» quita los `r` propios;
- acercar y alejar la vista previa (100 % a 800 %): pellizcar con dos dedos, la rueda del mouse (acerca donde está el puntero) o los botones − y +; para moverse, arrastrar con dos dedos, con el botón del medio del mouse o con la barra espaciadora presionada; «Ajustar» vuelve al 100 %. Los puntos y tiradores se ven del mismo tamaño con cualquier zoom;
- «Simetría horizontal» copia en espejo la mitad izquierda a la derecha; «Reiniciar a rectángulo» vuelve a 4 esquinas; «Deshacer» deshace el último cambio.

En iGARAGE, el cuadro se dibuja con esa figura y lo de adentro se recorta con ella en cualquier versión de Android, igual que la diagonal. La sombra sigue la figura en Android 9 o más nuevo.

### Gestos (`actions`)

Los gestos son:

- `tap`: tocar
- `doubleTap`: doble toque
- `longPress`: mantener presionado
- `swipeLeft`, `swipeRight`, `swipeUp` y `swipeDown`: deslizar en cada dirección

Las acciones son:

- `default`: lo de siempre. En un cuadro con varias funciones, deslizar de lado cambia de función.
- `none`: nada.
- `next` y `prev`: la función siguiente o la anterior del cuadro.
- `show:FUNCIÓN`: muestra esa función en este cuadro, por ejemplo `show:youtube`. Hacer el mismo gesto otra vez vuelve a la primera función. Solo vale para funciones que no están en otro cuadro: `music`, `clock`, `weather`, `vehicle` o `youtube`.
- `voice`: abre el asistente de voz.
- `app:PAQUETE`: abre una app instalada, por ejemplo `app:com.spotify.music`.
- `fn:FUNCIÓN`: una función de iGARAGE. Puede ser `settings`, `apps`, `nav`, `music`, `radio`, `bt`, `cam`, `files`, `web`, `phone`, `obd`, `aa`, `carplay`, `nav_home` o `nav_work`.

**Cómo funcionan los gestos**

- **Mapa:** el gesto se hace desde el borde del cuadro, en una franja de unos 28 dp. Así el mapa se sigue arrastrando con el dedo.
- **Barra de apps:** no tiene gestos.
- **Tocar con acción propia:** el toque es del cuadro, y los botones de adentro ya no lo reciben.
- **Doble toque:** sin acción en `tap`, el primer toque del doble toque también llega a los botones de adentro.

## Ejemplo

Este tema tiene:

- un mapa que, al deslizar desde el borde, muestra YouTube;
- la música con forma de lágrima (forma personalizada, con curvas);
- el reloj y el clima en diagonal;
- el vehículo con esquinas de radios distintos;
- doble toque en el reloj para abrir el asistente;
- letra condensada;
- sombras;
- fondo con degradado.

```json
{
  "garageos_theme": 1,
  "name": "Noche pro",
  "accent": "#00A3D9",
  "font": { "family": "condensed", "weight": 500, "scale": 1.05 },
  "shadow": { "color": "#000000", "alpha": 0.5, "blur": 14, "x": 0, "y": 6 },
  "anim": { "enter": "slide", "ms": 400 },
  "icons": { "style": "outline" },
  "dark": {
    "base": "#FF06080E",
    "glass": "#E6111827",
    "background": { "type": "gradient", "colors": ["#0B1A3A", "#06080E", "#2A0F3A"], "angle": 135, "dim": 0 }
  },
  "boxes": [
    { "id": "map", "x": 0, "y": 0, "w": 0.5, "h": 0.875,
      "actions": { "swipeLeft": "show:youtube", "swipeRight": "show:youtube" } },
    { "id": "music", "x": 0.5, "y": 0, "w": 0.3333, "h": 0.5, "shape": "custom",
      "path": [ { "x": 0, "y": 0 }, { "x": 0.55, "y": 0, "cx": 1, "cy": 0 }, { "x": 1, "y": 0.45, "cx": 1, "cy": 1 },
                { "x": 0.55, "y": 1, "cx": 0, "cy": 1 }, { "x": 0, "y": 0.55 } ] },
    { "ids": ["clock", "weather"], "mode": "tabs", "x": 0.8333, "y": 0, "w": 0.1667, "h": 0.5, "shape": "diagonal",
      "actions": { "doubleTap": "voice" } },
    { "id": "vehicle", "x": 0.5, "y": 0.5, "w": 0.5, "h": 0.375, "shape": "custom", "pathRadius": 0.12,
      "path": [ { "x": 0, "y": 0, "r": 0.04 }, { "x": 1, "y": 0, "r": 0.45 }, { "x": 1, "y": 1 }, { "x": 0, "y": 1, "r": 0 } ],
      "glass": 0.7 },
    { "id": "dock", "x": 0, "y": 0.875, "w": 1, "h": 0.125 }
  ]
}
```

## Errores

iGarage Studio los muestra mientras escribes. iGARAGE los explica al importar, en vez de solo rechazar el archivo. Son estos:

- error de sintaxis, con su línea y columna;
- campo desconocido, solo en iGarage Studio, que sugiere el nombre parecido;
- función que no existe;
- función repetida en dos cuadros;
- cuadros encimados o que se salen de la pantalla;
- color mal escrito;
- valor fuera de rango (en iGARAGE, un valor fuera de rango no es error: se ajusta solo);
- gesto o acción que no existe;
- forma personalizada sin `path`, con menos de 3 o más de 48 nodos, con un nodo fuera de 0 a 1, con `cx` sin `cy`, o con `r` o `pathRadius` fuera de 0 a 0.5;
- `path` o `pathRadius` en un cuadro que no es `"shape": "custom"`.
  En iGARAGE, un `path` que no sirve deja el cuadro redondeado.

## El asistente de voz

Con el tema propio puesto, el asistente usa estas herramientas:

- `self.theme.list`: lista los temas.
- `self.theme.set_home`: pone un tema, también `custom`.
- `self.theme.set_accent`: cambia el acento. Acepta un código, un nombre de pintura como «Miami Blue» o un código de pintura.
- `self.box.list`: lista los cuadros.
- `self.box.show`: cambia la función que se ve en un cuadro.
- `self.box.move`: mueve un cuadro o le cambia el tamaño, en celdas de la rejilla.
- `self.box.set_gesture`: asigna una acción a un gesto.
