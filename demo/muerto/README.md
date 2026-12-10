# Carpeta muerta: analizador semántico

Este código **ya no forma parte del compilador**. Está fuera de `src/main/java`, así que
ni Maven ni el IDE lo compilan. Se guarda solo como referencia.

- `semantico/`: el antiguo analizador semántico (`AnalizadorSemantico`, `TablaSimbolos`,
  `Simbolo`, `Tipo`, `InfoMusica`). Su archivo de ejemplo (`errores_semanticos.ritmo`) se borró.

El compilador ahora solo ejecuta dos fases con **▶ Compilar** (F5): léxico y sintáctico.

Para revivirlo habría que regresar `semantico/` a `src/main/java/com/compilapapu/semantico/`,
volver a llamar a `AnalizadorSemantico` desde `VentanaPrincipal.compilar()` y regresar la
pestaña "Tabla de símbolos" a `PanelSalida`.
