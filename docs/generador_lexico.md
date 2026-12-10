# Generador de analizadores léxicos

Tema **4.5 Generadores de analizadores léxicos** del temario, que también aplica los temas 2 (expresiones regulares) y 3 (autómatas finitos). La teoría está en [teoria.md](teoria.md).

Un **generador de analizadores léxicos** recibe una **especificación** (una lista de reglas "expresión regular → acción") y produce automáticamente un **analizador léxico**. Los más conocidos son Lex/Flex (para C) y JFlex (para Java).

CompilaPapu tiene **su propio generador**, escrito desde cero en el paquete `generador/`. Además hay un [ejemplo con JFlex](#ejemplo-con-jflex) para comparar.

## Cómo funciona

```mermaid
flowchart LR
    E[/"Especificación<br>EspecificacionRitmo.java<br>(58 reglas ER → acción)"/] --> P["<b>ParserER</b><br>texto de la ER → árbol"]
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
| `Regla` | Una línea de la especificación: ER, acción (token, descartar o error), verificación del valor y contexto posterior opcionales |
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
| 7 | ERROR_PEGADO | `:[0-9]+\.?[a-zA-Z_#\^][a-zA-Z0-9_#\^]*` | error léxico |  |
| 8 | CIFRA_COMPAS | `[1-9][0-9]*/(1\|2\|4\|8\|16)` | token CIFRA_COMPAS (verifica el valor) |  |
| 9 | ERROR_COMPAS | `[0-9]+/[0-9]+` | error léxico |  |
| 10 | ERROR_PEGADO | `[0-9]+/[0-9]+[a-zA-Z_#\^][a-zA-Z0-9_#\^]*` | error léxico |  |
| 11 | NOTA | `[1-7](#\|b)?(\^+\|_+)?` | token NOTA |  |
| 12 | SILENCIO | `0` | token SILENCIO |  |
| 13 | ENTERO | `[89]\|[0-9][0-9]+` | token ENTERO (verifica el valor) |  |
| 14 | ERROR_GRADO | `[089]((#\|b)(\^+\|_+)?\|\^+\|_+)` | error léxico |  |
| 15 | ERROR_PEGADO | `[0-9][a-zA-Z0-9_#\^]*` | error léxico |  |
| 16 | KW_TITULO | `titulo` | token KW_TITULO |  |
| 17 | KW_TEMPO | `tempo` | token KW_TEMPO |  |
| 18 | KW_COMPAS | `compas` | token KW_COMPAS |  |
| 19 | KW_ESCALA | `escala` | token KW_ESCALA |  |
| 20 | KW_REPETIR | `repetir` | token KW_REPETIR |  |
| 21 | KW_TRANSPONER | `transponer` | token KW_TRANSPONER |  |
| 22 | KW_SI | `si` | token KW_SI |  |
| 23 | KW_SINO | `sino` | token KW_SINO |  |
| 24 | KW_REPETICION | `repeticion` | token KW_REPETICION |  |
| 25 | TIPO_DATO | `entero\|texto\|logico\|frase` | token TIPO_DATO |  |
| 26 | BOOLEANO | `verdadero\|falso` | token BOOLEANO |  |
| 27 | OP_Y | `y` | token OP_Y |  |
| 28 | OP_O | `o` | token OP_O |  |
| 29 | OP_NO | `no` | token OP_NO |  |
| 30 | INSTRUMENTO | `piano\|guitarra\|bajo\|sintetizador\|cuadrada\|triangular\|sierra\|ruido` | token INSTRUMENTO |  |
| 31 | MODO | `mayor\|menor` | token MODO |  |
| 32 | DINAMICA | `pp\|p\|mp\|mf\|f\|ff` | token DINAMICA |  |
| 33 | TONICA | `(do\|re\|mi\|fa\|sol\|la\|si)(#\|b)?` | token TONICA |  |
| 34 | REPETICION | `x[1-9][0-9]*` | token REPETICION (verifica el valor) |  |
| 35 | NOTA_LETRA | `[A-Ga-g](#\|b)?[0-8]?` | token NOTA_LETRA |  |
| 36 | ERROR_OCTAVA | `[A-Ga-g](#\|b)?(9\|[0-9][0-9]+)` | error léxico |  |
| 37 | ID | `[a-zA-Z_][a-zA-Z0-9_]*` | token ID |  |
| 38 | OP_IGUAL | `==` | token OP_IGUAL |  |
| 39 | OP_ASIG | `=` | token OP_ASIG |  |
| 40 | OP_DIFERENTE | `!=` | token OP_DIFERENTE |  |
| 41 | ERROR_EXCLAMACION | `!` | error léxico |  |
| 42 | OP_MENOR_IGUAL | `<=` | token OP_MENOR_IGUAL |  |
| 43 | OP_MAYOR_IGUAL | `>=` | token OP_MAYOR_IGUAL |  |
| 44 | OP_MENOR | `<` | token OP_MENOR |  |
| 45 | OP_MAYOR | `>` | token OP_MAYOR |  |
| 46 | OP_SUMA | `\+` | token OP_SUMA |  |
| 47 | OP_RESTA | `-` | token OP_RESTA |  |
| 48 | OP_MULT | `\*` | token OP_MULT |  |
| 49 | OP_DIV | `/` | token OP_DIV |  |
| 50 | LIGADURA | `~` | token LIGADURA |  |
| 51 | BARRA_COMPAS | `\\|` | token BARRA_COMPAS |  |
| 52 | LLAVE_IZQ | `{` | token LLAVE_IZQ |  |
| 53 | LLAVE_DER | `}` | token LLAVE_DER |  |
| 54 | CORCHETE_IZQ | `\[` | token CORCHETE_IZQ |  |
| 55 | CORCHETE_DER | `\]` | token CORCHETE_DER |  |
| 56 | PAR_IZQ | `\(` | token PAR_IZQ |  |
| 57 | PAR_DER | `\)` | token PAR_DER |  |
| 58 | COMA | `,` | token COMA |  |

**Reglas para resolver conflictos**, las mismas que usan Flex y JFlex:
1. **Lexema más largo.** Se avanza por el AFD mientras haya transición, recordando el último estado final por el que se pasó. Por eso `4/4` es CIFRA_COMPAS y no NOTA seguida de `/`.
2. **Prioridad por orden.** Si dos reglas reconocen el mismo lexema, gana la que aparece primero. Por eso las palabras reservadas van antes que `ID`, y `si` es KW_SI y no TONICA.
3. **Reglas de error.** Reconocen el lexema mal formado completo (`:3`, `4/3`, `8#`, `C9`) para reportarlo una sola vez y seguir después de él. Van después de la regla correcta, así que solo ganan cuando la correcta no aplica. Las tres reglas `ERROR_PEGADO` son la regla 7 de desempate: como reconocen `[0-9][a-zA-Z0-9_#^]*`, por el lexema más largo ganan en cuanto algo va pegado a un número (`12abc`, `7bajo`, `1#b`), y por la prioridad pierden cuando el lexema es un número bien formado (`12`, `1#`).
4. **Verificación del valor** (acción *verifica el valor*). Algunas reglas de token revisan el lexema después de reconocerlo: ENTERO, REPETICION y el numerador de CIFRA_COMPAS deben caber en un `int`; si no, se reporta *Número demasiado grande* como error léxico. Una ER no puede expresar "menor o igual a 2147483647" de forma práctica, así que se hace en la acción, como en JFlex.
5. **Contexto posterior** (columna *Contexto*). `Regla.noSeguidaDe` hace que una regla no aplique si el siguiente carácter está en un conjunto (como el operador `r/s` de JFlex). El generador lo sigue soportando, pero la especificación de `.ritmo` ya no lo usa: antes resolvía `7bajo` como NOTA `7` + ID `bajo`, y ahora `7bajo` es un error léxico por la regla 7.
6. **Carácter no reconocido.** Si ninguna regla reconoce nada desde la posición actual, se reporta el carácter y se salta.

## Resultado para `.ritmo`

| Etapa | Estados |
|---|---|
| AFND de Thompson | 737 |
| AFD por subconjuntos | 231 |
| **AFD mínimo** | **183** (5220 transiciones) |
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
| Contexto posterior | Negativo (`noSeguidaDe`, ya no se usa en `.ritmo`) | Positivo (`r/s`) + `yypushback` |
| Se pueden ver los autómatas | Sí, en el IDE (F9) | Opción `--dot` (archivos Graphviz) |
