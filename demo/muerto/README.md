# Carpeta muerta: analizador semántico

Este código **ya no forma parte del compilador**. Está fuera de `src/main/java`, así que
ni Maven ni el IDE lo compilan. Se guarda solo como referencia.

- `semantico/`: el antiguo analizador semántico (`AnalizadorSemantico`, `TablaSimbolos`,
  `Simbolo`, `Tipo`, `InfoMusica`). Su archivo de ejemplo (`errores_semanticos.ritmo`) se borró.

El compilador ahora solo ejecuta dos fases con **▶ Compilar** (F5): léxico y sintáctico.

Para revivirlo habría que regresar `semantico/` a `src/main/java/com/compilapapu/semantico/` y
volver a llamar a `AnalizadorSemantico` desde `VentanaPrincipal.compilar()`.

La pestaña "Tabla de símbolos" del IDE ya no viene de aquí: ahora la arma
`sintactico/TablaSimbolos.java` con lo que saben el léxico y el sintáctico (identificadores,
categoría, tipo declarado y líneas), sin las revisiones semánticas de esta carpeta.
