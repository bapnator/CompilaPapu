# Generador de analizadores léxicos

Tema **4.5 Generadores de analizadores léxicos** del temario, que también aplica los temas 2 (expresiones regulares) y 3 (autómatas finitos). La teoría está en [teoria.md](teoria.md).

Un **generador de analizadores léxicos** recibe una **especificación** (una lista de reglas "expresión regular → acción") y produce automáticamente un **analizador léxico**. Los más conocidos son Lex/Flex (para C) y JFlex (para Java).

CompilaPapu tiene **su propio generador**, escrito desde cero en el paquete `generador/`. Además hay un [ejemplo con JFlex](#ejemplo-con-jflex) para comparar.

## Cómo funciona

```mermaid
flowchart LR
    E[/"Especificación<br>EspecificacionRitmo.java<br>(56 reglas ER → acción)"/] --> P["<b>ParserER</b><br>texto de la ER → árbol"]
    P --> T["<b>AFND</b><br>método de Thompson"]
    T --> D["<b>AFD</b><br>construcción de subconjuntos"]
    D --> M["<b>AFD mínimo</b><br>algoritmo de Moore"]
    M --> A["<b>AnalizadorGenerado</b><br>recorre el texto con la tabla"]
    F[/"Código fuente .ritmo"/] --> A --> K[/"Tokens + errores"/]
```

| Clase | Qué hace |
|---|---|
| `ConjuntoCaracteres` | Conjunto de caracteres como rangos (`[a-z]`, `[^"\n]`). Es el símbolo de cada transición |
| `NodoER`, `ParserER` | Analiza el texto de una ER (`\|`, `*`, `+`, `?`, `( )`, `[a-z]`, `[^…]`, `\n`, `.`) y produce un árbol |
| `AFND` | Construcción de Thompson: un fragmento con estado inicial y final por cada operador. Calcula cerradura-ε y mover |
| `AFD` | Construcción de subconjuntos, minimización por refinamiento de particiones, y división del alfabeto en clases |
| `Regla` | Una línea de la especificación: ER, acción (token, descartar o error) y contexto posterior opcional |
| `GeneradorLexico` | Ejecuta la cadena ER → AFND → AFD → AFD mínimo |
| `AnalizadorGenerado` | El analizador resultante: recorre el texto con la tabla del AFD mínimo |
| `EspecificacionRitmo` | La especificación del lenguaje `.ritmo`, el equivalente a un archivo `.flex` |

## La especificación de `.ritmo`

| # | Regla | Expresión regular | Acción | Contexto |
|---|---|---|---|---|
| 1 | ESPACIO | `[ \t\n\r]+` | se descarta |  |
| 2 | COMENTARIO | `//[^\n]*` | token COMENTARIO |  |
| 3 | CADENA | `"[^"\n]*"` | token CADENA |  |
| 4 | ERROR_CADENA | `"[^"\n]*` | error léxico |  |
| 5 | DURACION | `:(1\|2\|4\|8\|16)\.?` | token DURACION |  |
| 6 | ERROR_DURACION | `:([0-9]+\.?)?` | error léxico |  |
| 7 | CIFRA_COMPAS | `[1-9][0-9]*/(1\|2\|4\|8\|16)` | token CIFRA_COMPAS |  |
| 8 | ERROR_COMPAS | `[0-9]+/[0-9]+` | error léxico |  |
| 9 | NOTA | `[1-7]((#\|b)?\^+\|#)?` | token NOTA |  |
| 10 | NOTA | `[1-7](#\|b)?_+\|[1-7]b` | token NOTA | no seguida de `[0-9A-Za-z]` |
| 11 | SILENCIO | `0` | token SILENCIO |  |
| 12 | ENTERO | `[89]\|[0-9][0-9]+` | token ENTERO |  |
| 13 | ERROR_GRADO | `[089]((#\|b)?\^+\|#)` | error léxico |  |
| 14 | ERROR_GRADO | `[089]((#\|b)?_+\|b)` | error léxico | no seguida de `[0-9A-Za-z]` |
| 15 | KW_TITULO | `titulo` | token KW_TITULO |  |
| 16 | KW_TEMPO | `tempo` | token KW_TEMPO |  |
| 17 | KW_COMPAS | `compas` | token KW_COMPAS |  |
| 18 | KW_ESCALA | `escala` | token KW_ESCALA |  |
| 19 | KW_REPETIR | `repetir` | token KW_REPETIR |  |
| 20 | KW_TRANSPONER | `transponer` | token KW_TRANSPONER |  |
| 21 | KW_SI | `si` | token KW_SI |  |
| 22 | KW_SINO | `sino` | token KW_SINO |  |
| 23 | KW_REPETICION | `repeticion` | token KW_REPETICION |  |
| 24 | TIPO_DATO | `entero\|texto\|logico\|frase` | token TIPO_DATO |  |
| 25 | BOOLEANO | `verdadero\|falso` | token BOOLEANO |  |
| 26 | OP_Y | `y` | token OP_Y |  |
| 27 | OP_O | `o` | token OP_O |  |
| 28 | OP_NO | `no` | token OP_NO |  |
| 29 | INSTRUMENTO | `piano\|guitarra\|bajo\|sintetizador\|cuadrada\|triangular\|sierra\|ruido` | token INSTRUMENTO |  |
| 30 | MODO | `mayor\|menor` | token MODO |  |
| 31 | DINAMICA | `pp\|p\|mp\|mf\|f\|ff` | token DINAMICA |  |
| 32 | TONICA | `(do\|re\|mi\|fa\|sol\|la\|si)(#\|b)?` | token TONICA |  |
| 33 | REPETICION | `x[1-9][0-9]*` | token REPETICION |  |
| 34 | NOTA_LETRA | `[A-Ga-g](#\|b)?[0-8]?` | token NOTA_LETRA |  |
| 35 | ID | `[a-zA-Z_][a-zA-Z0-9_]*` | token ID |  |
| 36 | OP_IGUAL | `==` | token OP_IGUAL |  |
| 37 | OP_ASIG | `=` | token OP_ASIG |  |
| 38 | OP_DIFERENTE | `!=` | token OP_DIFERENTE |  |
| 39 | ERROR_EXCLAMACION | `!` | error léxico |  |
| 40 | OP_MENOR_IGUAL | `<=` | token OP_MENOR_IGUAL |  |
| 41 | OP_MAYOR_IGUAL | `>=` | token OP_MAYOR_IGUAL |  |
| 42 | OP_MENOR | `<` | token OP_MENOR |  |
| 43 | OP_MAYOR | `>` | token OP_MAYOR |  |
| 44 | OP_SUMA | `\+` | token OP_SUMA |  |
| 45 | OP_RESTA | `-` | token OP_RESTA |  |
| 46 | OP_MULT | `\*` | token OP_MULT |  |
| 47 | OP_DIV | `/` | token OP_DIV |  |
| 48 | LIGADURA | `~` | token LIGADURA |  |
| 49 | BARRA_COMPAS | `\\|` | token BARRA_COMPAS |  |
| 50 | LLAVE_IZQ | `{` | token LLAVE_IZQ |  |
| 51 | LLAVE_DER | `}` | token LLAVE_DER |  |
| 52 | CORCHETE_IZQ | `\[` | token CORCHETE_IZQ |  |
| 53 | CORCHETE_DER | `\]` | token CORCHETE_DER |  |
| 54 | PAR_IZQ | `\(` | token PAR_IZQ |  |
| 55 | PAR_DER | `\)` | token PAR_DER |  |
| 56 | COMA | `,` | token COMA |  |

**Reglas para resolver conflictos**, las mismas que usan Flex y JFlex:
1. **Lexema más largo.** Se avanza por el AFD mientras haya transición, recordando el último estado final por el que se pasó. Por eso `4/4` es CIFRA_COMPAS y no NOTA seguida de `/`.
2. **Prioridad por orden.** Si dos reglas reconocen el mismo lexema, gana la que aparece primero. Por eso las palabras reservadas van antes que `ID`, y `si` es KW_SI y no TONICA.
3. **Reglas de error.** Reconocen el lexema mal formado completo (`:3`, `4/3`, `8#`) para reportarlo una sola vez y seguir después de él. Van después de la regla correcta, así que solo ganan cuando la correcta no aplica.
4. **Contexto posterior** (columna *Contexto*). Una nota que termina en `b` o `_` no se acepta si va pegada a una letra o dígito: `7bajo` es NOTA `7` + ID `bajo`, no `7b` + `ajo`. Equivale al operador `r/s` de JFlex.
5. **Carácter no reconocido.** Si ninguna regla reconoce nada desde la posición actual, se reporta el carácter y se salta.

## Resultado para `.ritmo`

| Etapa | Estados |
|---|---|
| AFND de Thompson | 701 |
| AFD por subconjuntos | 220 |
| **AFD mínimo** | **180** (4528 transiciones) |
| Alfabeto | 58 clases de caracteres (en lugar de 65 536 caracteres) |

La construcción completa tarda menos de 0.1 segundos y se hace una sola vez, la primera vez que se usa.

## Verificación

El proyecto tiene **dos analizadores léxicos** del mismo lenguaje:
- `lexico/AnalizadorLexico.java`, escrito a mano (un método por grupo de estados).
- `generador/AnalizadorGenerado`, generado automáticamente desde las ER.

Se compararon token por token y error por error:

| Prueba | Resultado |
|---|---|
| Los 4 archivos de `ejemplos/` y programas con notas con letra y `repeticion` | Idénticos |
| 200 000 textos aleatorios (combinaciones de notas, notas con letra como `C#5` o `Bb`, palabras, operadores, `b`, `_`, `/`, `"`, caracteres inválidos, etc.) | **0 diferencias** |

Que los dos coincidan demuestra que las ER de la especificación describen exactamente lo que hace el analizador escrito a mano.

## Uso en el IDE

- **Compilar → Usar el analizador léxico generado (AFD mínimo):** el botón **Compilar** (F5) usa el analizador generado en lugar del escrito a mano. La consola lo indica.
- **Herramientas → Generador léxico y autómatas (F9):**
  1. *Especificación*: las reglas.
  2. *AFND (Thompson)*: estados y transiciones, con ε.
  3. *AFD (subconjuntos)*: cada estado con el subconjunto del AFND que representa.
  4. *AFD mínimo*: cada estado con los estados del AFD que agrupa.
  5. *Diagrama*: el AFD mínimo dibujado (para una sola regla).
  6. *Probar cadena*: el recorrido estado por estado y si la cadena se acepta. Con el lenguaje completo, muestra los tokens y los compara con el analizador escrito a mano.

  En *Origen* se puede elegir el lenguaje completo, una regla, o escribir **cualquier expresión regular** (por ejemplo `(a|b)*abb`, el clásico del libro de Aho) para ver sus autómatas.

## Ejemplo con JFlex

[generadores/ritmo.flex](generadores/ritmo.flex) es la misma especificación escrita para **JFlex**, el generador de analizadores léxicos estándar para Java.

> ⚠️ **Este archivo es solo una referencia y no se ha compilado.** El proyecto no depende de JFlex, y en esta versión no se ejecutó JFlex para probarlo. Si lo usan, compárenlo con el analizador escrito a mano de la misma forma que se hizo con el generador propio.

Para generarlo se necesita JFlex (https://jflex.de):
```
java -jar jflex-full-1.9.1.jar docs/generadores/ritmo.flex -d <carpeta de salida>
```
Esto produce `LexerRitmo.java`, que se usa así:
```java
LexerRitmo lexer = new LexerRitmo(new java.io.StringReader(texto));
for (Token t = lexer.yylex(); t != null; t = lexer.yylex()) { ... }
// errores en lexer.errores
```

**Comparación:**

| | Generador propio | JFlex |
|---|---|---|
| Entrada | Lista de `Regla` en Java | Archivo `.flex` |
| Salida | Tabla del AFD en memoria, que se interpreta al analizar | Código Java generado (`LexerRitmo.java`) con la tabla comprimida |
| Algoritmos | Thompson → subconjuntos → Moore | Thompson → subconjuntos → minimización |
| Lexema más largo y prioridad por orden | Sí | Sí |
| Contexto posterior | Negativo (`noSeguidaDe`) | Positivo (`r/s`) + `yypushback` |
| Se pueden ver los autómatas | Sí, en el IDE (F9) | Opción `--dot` (archivos Graphviz) |
