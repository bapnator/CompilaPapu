# Especificación del lenguaje

Lenguaje para componer música de videojuegos independientes. Las notas se pueden escribir de dos formas:

- **Grados numéricos de la escala** (1 = primera nota, 2 = segunda…), al estilo de la notación numérica, dentro de pistas con nombre (sección 1).
- **Letras** (C, D, E, F, G, A, B), en listas de notas que un instrumento toca una vez o en bucle con `repeticion` (sección 1.1). Es la forma más rápida de empezar.

---

## 1. Ejemplo de programa

```
// ===== Tema del nivel 1 =====
texto autor = "Tostitoños"
titulo = "Bosque Encantado - " + autor     // unir textos
tempo = 140
compas = 4/4
escala = do mayor

// ----- Variables de distintos tipos
entero vueltas = 2
entero semitonos = 1 + 2 * 2              // operaciones con enteros: 5
logico modoJefe = falso
logico rapido = vueltas >= 2 y no modoJefe

// ----- Frases: fragmentos musicales reutilizables
frase motivo = { 1:8 3:8 5:4 1^:4 5:4 | }
frase cierre = { 6:4 5:4 3:2 | }
frase tema   = motivo + cierre            // unir frases
frase eco    = invertir(motivo)           // función predefinida

// ----- Pistas: juntas forman la mezcla
melodia cuadrada {
    mf tema
    repetir vueltas {
        [1, 3, 5]:2 0:4 1^:4 |
    }
    si modoJefe {
        ff subir(motivo, semitonos)
    } sino {
        eco
    }
}

bajo_1 triangular {
    p
    repetir x3 { 1_:2 5_:2 | }
    4_:2 5_:2 ~ |
    5_:1 |
}
```

### 1.1 Forma rápida: notas con letra y `repeticion`

```
repeticion {
    piano = {C, D, F, E}
}
```

Con esto un piano toca do, re, fa, mi y lo repite **sin fin**, como la música de fondo de un videojuego.

- **Notas:** `C D E F G A B` (do re mi fa sol la si), en mayúscula o minúscula. Se les puede agregar un sostenido `#` o un bemol `b` (`C#`, `Bb`) y una octava del 0 al 8 (`C5`, `G#3`). Sin octava, se usa la 4 (la del do central).
- **Duración:** dos puntos y la figura, igual que con los grados: `:1` redonda (en 4/4 llena el compás), `:2` blanca, `:4` negra, `:8` corchea, `:16` semicorchea; un punto suma la mitad (`:4.`). Una nota sin duración hereda la de la anterior, y la primera es negra. Así, `{c, d, e, f}` son cuatro negras, un compás de 4/4, y en `{c:1, d:2, e:4, f:4}` la redonda llena un compás y blanca + negra + negra llenan el siguiente.
- **Silencio y acordes:** `0` es un silencio y `[C, E, G]` un acorde: `{C:4, 0:4, [C, E, G]:2}`.
- **Varios instrumentos:** dentro de una `repeticion` suenan todos juntos, y cada uno repite su lista por su cuenta.
- **Repetir un número fijo de veces:** `repeticion x4 { ... }`.
- **Sin bucle:** una lista fuera de `repeticion` (`piano = {C, E, G}`) se toca una sola vez.

```
titulo = "Tema del menú"
tempo = 100
compas = 4/4

repeticion {
    piano = {C:4, E:4, G:4, C5:4, B:2, G:2}         // 2 compases
    bajo  = {C2:1}                                   // 1 compás: se repite 2 veces por cada vuelta del piano
    ruido = {0:8, C:8, 0:8, C:8, 0:8, C:8, 0:8, C:8} // percusión en contratiempo
}
```

Las dos formas se pueden mezclar en un mismo programa: las pistas con nombre, las listas y las repeticiones suenan juntas.

---

## 2. Tabla de tokens

| Categoría léxica | Token | Lexemas (ejemplos) | Descripción |
|---|---|---|---|
| Palabras reservadas | KW_TITULO | `titulo` | Nombre de la pieza. |
| Palabras reservadas | KW_TEMPO | `tempo` | Velocidad en pulsos por minuto (BPM). |
| Palabras reservadas | KW_COMPAS | `compas` | Métrica de la pieza. |
| Palabras reservadas | KW_ESCALA | `escala` | Tonalidad sobre la que se interpretan los grados. |
| Palabras reservadas | KW_REPETIR | `repetir` | Repite un bloque de notas. |
| Palabras reservadas | KW_TRANSPONER | `transponer` | Desplaza un bloque de notas una cantidad de semitonos. |
| Palabras reservadas | KW_SI | `si` | Inicio de una condición. |
| Palabras reservadas | KW_SINO | `sino` | Alternativa de una condición. |
| Palabras reservadas | KW_REPETICION | `repeticion` | Bucle: las listas de notas de adentro se repiten sin fin (o `x4` veces). |
| Palabras reservadas | TIPO_DATO | `entero`, `texto`, `logico`, `frase` | Tipo de una variable. |
| Palabras reservadas | INSTRUMENTO | `piano`, `guitarra`, `bajo`, `sintetizador`, `cuadrada`, `triangular`, `sierra`, `ruido` | Timbre de una pista; incluye ondas chiptune. |
| Palabras reservadas | TONICA | `do`, `re`, `mi`, `fa`, `sol`, `la`, `si`, `fa#`, `sib` | Nota base de la escala. |
| Palabras reservadas | MODO | `mayor`, `menor` | Modo de la escala. |
| Elementos musicales | NOTA | `1`, `5^`, `3_`, `4#`, `7b`, `1^^` | Grado de la escala, con alteración y octava opcionales. |
| Elementos musicales | NOTA_LETRA | `C`, `d`, `F#`, `Bb`, `G3`, `c#5` | Nota con letra (A a G), con alteración y octava (0 a 8) opcionales. Se usa en las listas de notas. |
| Elementos musicales | SILENCIO | `0` | Pausa. |
| Elementos musicales | DURACION | `:4`, `:8`, `:2.` | Figura rítmica con puntillo opcional. |
| Elementos musicales | CIFRA_COMPAS | `4/4`, `3/4`, `6/8` | Pulsos por compás y unidad de tiempo. |
| Elementos expresivos | DINAMICA | `pp`, `p`, `mp`, `mf`, `f`, `ff` | Intensidad. |
| Literales | ENTERO | `140`, `90`, `8` | Número entero. |
| Literales | REPETICION | `x2`, `x4` | Número de repeticiones. |
| Literales | CADENA | `"Bosque Encantado"` | Texto. |
| Literales | BOOLEANO | `verdadero`, `falso` | Valor lógico. |
| Identificadores | ID | `melodia`, `bajo_1`, `vueltas` | Nombre de variable o pista. |
| Operadores | OP_ASIG | `=` | Asignación. |
| Operadores | OP_SUMA, OP_RESTA, OP_MULT, OP_DIV | `+` `-` `*` `/` | Operaciones aritméticas. |
| Operadores | OP_IGUAL, OP_DIFERENTE | `==` `!=` | Igualdad. |
| Operadores | OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL | `<` `>` `<=` `>=` | Comparación. |
| Operadores | OP_Y, OP_O, OP_NO | `y` `o` `no` | Operaciones lógicas. |
| Operadores | LIGADURA | `~` | Une dos notas iguales. |
| Delimitadores | BARRA_COMPAS | `\|` | Cierre de compás. |
| Delimitadores | LLAVE_IZQ, LLAVE_DER | `{` `}` | Bloque. |
| Delimitadores | CORCHETE_IZQ, CORCHETE_DER | `[` `]` | Acorde. |
| Delimitadores | PAR_IZQ, PAR_DER | `(` `)` | Agrupación y llamadas a función. |
| Delimitadores | COMA | `,` | Separador. |
| Comentarios | COMENTARIO | `// intro` | Se ignora. |

**Grados (en `do mayor`):** 1 = do, 2 = re, 3 = mi, 4 = fa, 5 = sol, 6 = la, 7 = si, 0 = silencio. `^` sube una octava y `_` baja una.

**Duraciones:** `:1` redonda, `:2` blanca, `:4` negra, `:8` corchea, `:16` semicorchea. El punto (`:4.`) suma la mitad.

### Códigos de token

Cada tipo de token tiene un **código numérico** (`TipoToken.codigo()`) que la pestaña **Tokens** del IDE muestra junto con su categoría. La pestaña ordena los tokens por código (primero las palabras reservadas, luego los elementos musicales, literales, identificadores, operadores y delimitadores; con el mismo código, en el orden del programa) y no muestra los comentarios. Es solo la vista: el analizador sintáctico recibe los tokens en el orden del programa. La pestaña **Catálogo de tokens** muestra los 50 tipos de token con su código, categoría, patrón, ejemplos, descripción y cuántas veces salió cada uno en el programa compilado (los datos están en `lexico/CatalogoTokens.java`). La pestaña **Tabla de símbolos** tiene todos los símbolos del programa compilado (cada lexema distinto una vez, sin los comentarios), con el mismo orden: su token, código, categoría, tipo o valor (entero, texto, negra, mezzo forte...), dónde se declaró (variables y pistas), las líneas donde aparece y cuántas veces (`sintactico/TablaSimbolos.java`). La centena indica la categoría y las unidades el token dentro de ella, así que el código basta para saber de qué clase es un token (`codigo / 100`). `FIN` tiene el código 0.

| Categoría | Códigos | Tokens |
|---|---|---|
| Palabra reservada | 101–113 | 101 `KW_TITULO`, 102 `KW_TEMPO`, 103 `KW_COMPAS`, 104 `KW_ESCALA`, 105 `KW_REPETIR`, 106 `KW_TRANSPONER`, 107 `KW_SI`, 108 `KW_SINO`, 109 `TIPO_DATO`, 110 `INSTRUMENTO`, 111 `TONICA`, 112 `MODO`, 113 `KW_REPETICION` |
| Elemento musical | 201–206 | 201 `NOTA`, 202 `SILENCIO`, 203 `DURACION`, 204 `CIFRA_COMPAS`, 205 `DINAMICA`, 206 `NOTA_LETRA` |
| Literal | 301–304 | 301 `ENTERO`, 302 `REPETICION`, 303 `CADENA`, 304 `BOOLEANO` |
| Identificador | 401 | 401 `ID` |
| Operador | 501–515 | 501 `OP_ASIG`, 502 `OP_SUMA`, 503 `OP_RESTA`, 504 `OP_MULT`, 505 `OP_DIV`, 506 `OP_IGUAL`, 507 `OP_DIFERENTE`, 508 `OP_MENOR`, 509 `OP_MAYOR`, 510 `OP_MENOR_IGUAL`, 511 `OP_MAYOR_IGUAL`, 512 `OP_Y`, 513 `OP_O`, 514 `OP_NO`, 515 `LIGADURA` |
| Delimitador | 601–608 | 601 `BARRA_COMPAS`, 602 `LLAVE_IZQ`, 603 `LLAVE_DER`, 604 `CORCHETE_IZQ`, 605 `CORCHETE_DER`, 606 `PAR_IZQ`, 607 `PAR_DER`, 608 `COMA` |
| Comentario | 701 | 701 `COMENTARIO` |
| Error léxico | 900 | 900 `ERROR_LEXICO`: no lo genera el léxico; el sintáctico lo pone donde hubo un error léxico (ver la recuperación de errores en §4) |
| Fin de archivo | 0 | 0 `FIN` |

---

## 3. Expresiones regulares

```
NOTA            → [1-7](#|b)?(\^+|_+)?
SILENCIO        → 0
DURACION        → :(1|2|4|8|16)\.?
CIFRA_COMPAS    → [1-9][0-9]*/(1|2|4|8|16)          (sin espacios)
ENTERO          → [89] | [0-9][0-9]+
REPETICION      → x[1-9][0-9]*
NOTA_LETRA      → [A-Ga-g](#|b)?[0-8]?
TONICA          → (do|re|mi|fa|sol|la|si)(#|b)?
CADENA          → "[^"\n]*"
ID              → [a-zA-Z_][a-zA-Z0-9_]*
COMENTARIO      → //[^\n]*
OP_COMPARACION  → == | != | <= | >= | < | >
ESPACIO         → [ \t\n\r]+                         (se descarta)
```

Las palabras reservadas, instrumentos, modos, dinámicas, tipos, booleanos y operadores lógicos son las listas exactas de la tabla.

### Reglas de desempate

1. **Lexema más largo.** `4/4` es CIFRA_COMPAS y no NOTA `4`; `bajo_1` es ID y no INSTRUMENTO; `<=` es un solo token.
2. **Palabras reservadas antes que ID.** `f`, `la`, `y`, `x2` no pueden ser nombres de variable.
3. **Un dígito solo es nota.** Un dígito aislado del 0 al 7 es NOTA o SILENCIO. En una expresión (por ejemplo `vueltas = 3`), el analizador sintáctico lo toma como número entero.
4. **`si` tiene doble uso.** Es palabra reservada para condiciones, pero después de `escala =` se acepta como la nota si. `si#` y `sib` siempre son TONICA.
5. **Barra diagonal.** Dígitos, `/` y dígitos, todo pegado, es una cifra de compás: `8/2`. Si después de la `/` no hay un dígito, la `/` es una división (o el inicio de un comentario `//`). Para dividir números se escriben espacios: `8 / 2`.
6. **Mayúsculas y minúsculas se distinguen.** `tempo` es palabra reservada y `Tempo` es un ID.
7. **Nada pegado a un número.** Un número, nota, silencio, duración o cifra de compás no puede ir pegado a letras, dígitos ni a otros `#`, `^` o `_`. Si pasa, todo el pedazo es **un solo error léxico** (lexema mal formado), en vez de partirse en tokens válidos que luego rechazaría el sintáctico: `12abc`, `140bpm`, `7bajo`, `3abc`, `1#b`, `1^_`, `:4abc` y `4/4abc` son errores léxicos. Para escribir una nota y luego otra cosa se deja un espacio: `7 bajo`.
8. **Notas con letra.** Una letra de la A a la G sola (o con `b`, `#` y una octava) es NOTA_LETRA, en mayúscula o minúscula: `c`, `Bb` y `g3` son notas, no nombres de variable; `cb` es do bemol. Con más letras ya es un ID (`cama`, `bajo_1`). La excepción es `f` sola, que sigue siendo la dinámica *forte*; dentro de una lista de notas el sintáctico la toma como la nota F (`F`, `f#` y `fb` siempre son notas).
9. **Un carácter inválido pegado arruina todo el pedazo.** Si un carácter que no es del lenguaje va pegado a una palabra o número (sin espacio, operador ni delimitador en medio), todo el pedazo es **un solo error léxico**: `ma@yor`, `@autor`, `4@/4`, `acompañamiento`. Sin esta regla, `ma@yor` se partía en `ma`, `@` y `yor`, y el sintáctico reportaba además que `ma` no es un modo. El mensaje sugiere el pedazo sin el carácter inválido si eso forma un token (`¿quisiste escribir 'mayor'?`; la `ñ` y los acentos se cambian por su letra: `acompanamiento`). Un carácter inválido suelto (`x + @ y`) sigue siendo un error de un carácter. Igual con la `:` sin figura pegada a algo (`14:`, `:a16`): es una sola duración mal escrita, y si al mover la `:` queda una nota con su duración se sugiere (`¿quisiste escribir '1:4'?`).

### Errores léxicos

| Error | Ejemplo |
|---|---|
| Carácter no reconocido | `@`, `$`, `!`, `ñ` (fuera de cadenas y comentarios) |
| Cadena sin cerrar | `"Bosque` |
| Comilla sin pareja al final de una palabra | `titulo = hola"` (falta la de apertura o sobra esa) |
| Grado fuera de escala | `8#`, `9^` |
| Silencio con alteración u octava | `0#`, `0^` |
| Duración no válida | `:3`, `:`, `:a16` |
| Duración mal escrita (regla 9) | `14:` (¿quisiste escribir `1:4`?) |
| Cifra de compás no válida | `4/3`, `04/4` |
| Lexema mal formado (regla 7) | `12abc`, `140bpm`, `7bajo`, `:4abc`, `4/4abc` |
| Lexema mal formado (regla 9) | `ma@yor`, `@autor`, `4@/4`, `acompañamiento` |
| Nota mal formada | `1#b`, `1^_`, `1##` (más de una alteración, o `^` y `_` juntos) |
| Octava fuera de rango | `C9`, `C#9`, `Bb12` (la octava va de 0 a 8) |
| Dinámica no válida | `fff`, `ppp`, `fffffffff`, `mpp` (solo letras `p`, `m` y `f`, de 3 o más, que no son `pp p mp mf f ff`) |
| Número demasiado grande | `99999999999`, `x99999999999` (el máximo es 2147483647) |

Todos estos se reportan con fase **Léxico**: si el texto no forma un lexema válido, es error léxico aunque pudiera partirse en pedazos que sí son tokens. El sintáctico solo reporta tokens válidos puestos en un orden que la gramática no acepta (por ejemplo `escala = dos mayor`: `dos` es un ID válido, pero ahí se espera una tónica).

---

## 4. Gramática (EBNF)

Esta es la versión **EBNF**, más fácil de leer. Para el análisis formal (FIRST, FOLLOW, matriz predictiva) se usa la versión en **BNF pura, factorizada por la izquierda**, que está en [teoria.md §5.2](teoria.md#52-gramática-libre-de-contexto-del-lenguaje) y en `gramatica/GramaticaRitmo.java`. Se verificó que esa versión es **LL(1)**: la matriz predictiva no tiene conflictos (botón **Matriz LL(1)** de la barra de herramientas).

```
programa        → sentencia* FIN

sentencia       → KW_TITULO '=' expresion
                | KW_TEMPO  '=' expresion
                | KW_COMPAS '=' CIFRA_COMPAS
                | KW_ESCALA '=' tonica MODO
                | TIPO_DATO ID ( '=' expresion )?
                | ID '=' expresion
                | ID INSTRUMENTO bloqueMusical
                | siGlobal
                | KW_REPETICION REPETICION? '{' secuencia* '}'
                | secuencia

secuencia       → INSTRUMENTO '=' '{' ( notaDeLista ( ',' notaDeLista )* )? '}'
notaDeLista     → ( notaLetra | SILENCIO | '[' notaLetra ( ',' notaLetra )* ']' ) DURACION?
notaLetra       → NOTA_LETRA | DINAMICA          (solo "f", que en una lista es la nota F)

tonica          → TONICA | KW_SI

siGlobal        → KW_SI expresion '{' sentencia* '}' ( KW_SINO ( siGlobal | '{' sentencia* '}' ) )?

bloqueMusical   → '{' elemento* '}'

elemento        → evento
                | DINAMICA
                | BARRA_COMPAS
                | LIGADURA
                | KW_REPETIR ( REPETICION | expresion ) bloqueMusical
                | KW_TRANSPONER expresion bloqueMusical
                | siMusical
                | ID
                | ID '(' argumentos? ')'

siMusical       → KW_SI expresion bloqueMusical ( KW_SINO ( siMusical | bloqueMusical ) )?

evento          → ( NOTA | SILENCIO | acorde ) DURACION?
acorde          → '[' NOTA ( ',' NOTA )* ']'

expresion       → disyuncion
disyuncion      → conjuncion ( OP_O conjuncion )*
conjuncion      → negacion ( OP_Y negacion )*
negacion        → OP_NO negacion | comparacion
comparacion     → suma ( ( '==' | '!=' | '<' | '>' | '<=' | '>=' ) suma )?
suma            → producto ( ( '+' | '-' ) producto )*
producto        → unario ( ( '*' | '/' ) unario )*
unario          → ( '-' | '+' ) unario | primario
primario        → ENTERO | NOTA | SILENCIO | CADENA | BOOLEANO
                | ID | ID '(' argumentos? ')'
                | '(' expresion ')'
                | bloqueMusical
argumentos      → expresion ( ',' expresion )*
```

**Precedencia** (de menor a mayor): `o` → `y` → `no` → comparaciones → `+ -` → `* /` → signo unario.

**Recuperación de errores (modo pánico).** Al encontrar un error sintáctico se reporta y se descartan tokens hasta el inicio de la siguiente sentencia (o del siguiente elemento musical, si el error está dentro de una pista). Así se reportan varios errores en una sola compilación. Además:
- Si falta un token al final de una línea (por ejemplo `escala = do` sin `mayor`), el error se marca justo después del último token de esa línea, no en la línea siguiente.
- **Token de error.** Donde el léxico rechazó un lexema, el sintáctico pone un marcador `ERROR_LEXICO`. El marcador ocupa el lugar del valor, nombre, nota o cifra que se esperaba (en `entero vueltas = 99999999999` cuenta como el valor), y donde no se esperaba nada se salta. Así un error léxico nunca produce errores sintácticos en cascada, ni siquiera en las líneas siguientes.
- Si el analizador léxico ya reportó un error en ese lugar, no se agrega un error sintáctico que solo sería su consecuencia.
- `repetir { … }`, `transponer { … }` y `si { … }` sin valor reportan qué falta y se sigue analizando el bloque.
- **Producciones de error para los errores típicos.** En cada uno se reporta **un solo** error y se sigue analizando lo de adentro como lo que debía ser; sin esto, el contenido se leería como sentencias sueltas y saldrían errores en cascada:
  - pista con el instrumento mal escrito (`melodia cuadrad { … }`), sin instrumento (`melodia { … }`) o sin nombre (`cuadrada { mf 1:4 }`);
  - lista de notas con el instrumento mal escrito (`ruid = {C, D}`), también dentro de `repeticion`, y `repeticion` mal escrita (`repeticio { piano = {…} }`);
  - un token de más antes de `{` (`piano piano {`, `repetir vueltas vueltas {`);
  - falta la `{` de una pista, `repetir`, `transponer` o `si`, cuando la música empieza en la línea siguiente o la `}` está en la misma línea;
  - un bloque `{ … }` o un `( … )` suelto dentro de la música (se borró o se escribió mal `repetir`, `transponer`, `si` o el nombre de la función): se salta entero;
  - acordes: falta `[`, falta o sobra una `,`, o falta una nota (`1, 3, 5]`, `[1, 3 5]`, `[1, 3,]`);
  - falta la `,` entre los argumentos de una función (`subir(motivo 2)`);
  - música fuera de una pista (casi siempre sobra una `}`): se lee como música hasta la siguiente sentencia.
- **Sobrante en la línea.** Si después de una sentencia completa queda algo en la misma línea que no empieza otra sentencia (`entero n = 1 2`, o `x = n 1 o n != 2`, donde falta un operador), se reporta una vez y se salta el resto de la línea.
- En modo pánico, un nombre que está en la misma línea del error no se toma como inicio de otra sentencia (salvo que lo siga un instrumento, como en `voz melodia piano {`), y los bloques `{ … }` se saltan completos.
- En una lista de notas, `{C D E}` reporta la coma que falta, `{C, D,}` la coma que sobra y `piano {C, D}` el `=` que falta, y en los tres casos se sigue leyendo la lista. Un error en una nota se salta hasta la siguiente coma.
- **Errores de un carácter** (una letra o símbolo de menos, de más o volteado; ver la prueba por carácter en `PruebaMutacion --letras`). Cada uno da **un solo** mensaje, en la línea del cambio:
  - un elemento malo dentro de un acorde que sí se cierra en su línea (`[-1, 3, 5]`, `[x3, 5]`, `[11, 3]`, `[1@, 3]`) se reporta una vez y se sigue con el siguiente elemento;
  - un error dentro de los argumentos de una llamada (`subir(ata=que, 3)`) se salta hasta la `)` de esa llamada;
  - el operando de un operador va en su misma línea: `frase batalla = ataque + golpe-` al final de la línea es un valor que falta, no una suma con la sentencia de abajo;
  - un nombre suelto después de una sentencia completa (`rapido = n >= 2 y nao modoJefe`, `eco = invertir(motivo)x`) se reporta en esa línea, y si ahí ya hubo un error léxico se toma como parte de él;
  - en `transponer`, `repetir` y `si`, la `{` es el bloque, no una frase: `transponer 2 - { coro }` reporta el valor que falta y no se come el bloque;
  - dentro de un bloque, `co=ro` o `coro=` son errores ahí mismo; solo se toma como sentencia global (falta la `}`) si empieza la línea y ninguna `}` cierra el bloque;
  - una palabra del lenguaje en lugar del nombre de una variable (`entero si = 3`, `frase b = {…}`) se reporta una vez y se usa como el nombre;
  - un bloque suelto o una duración suelta justo después de otro error de la misma línea (`@transponer 2 { coro }`, `1-_:4`) no dan un segundo error;
  - dos errores en el mismo lugar son el mismo: se deja el primero;
  - una comilla sin pareja voltea la línea (lo que era texto se lee como código y al revés): solo se reporta la comilla.
- **Llaves de más o de menos.** Antes de analizar se cuentan las `{` y las `}` de todo el archivo. Si no cuadran, se sabe qué llave es la que sobra o falta, y se reporta solo ella: `Sobra '{'` dentro de un bloque, `Sobra '}'` justo después de cerrar un bloque o lista, `Falta '}' antes de 'sino'`, `Falta '{'` de una frase (`frase motivo = 1:8 3:8 }`) o de `repeticion`, y la `}` que queda sola por una `{` que faltaba no da otro error. Si a un bloque le falta su `}` y el código está sangrado, el error se marca donde la sangría regresa a la de la línea que abrió el bloque (no al final de la pista ni del archivo).
- **Palabras del lenguaje mal escritas: error sintáctico.** Si a una palabra reservada le falta, le sobra o le cambia una letra (`text`, `scala`, `frse`, `repetr`, `cuadrad`, `mayr`), el lexema cumple `[a-zA-Z_][a-zA-Z0-9_]*`: para el léxico es un nombre (ID) **válido**, y lo correcto es aceptarlo. Lo que falla es la sintaxis (un ID donde la gramática no lo acepta), así que es un **error sintáctico**, marcado en la palabra mal escrita y con lo que esperaba el parser: `'repetr' no es una palabra del lenguaje (¿quisiste escribir 'repetir'?); por eso: después de 'repetr' se esperaba '=' (asignación) o un instrumento (pista)`. Es un solo error por palabra, sin errores en cascada. Hay tres casos:
  - **La palabra rompe la sintaxis** (`text autor = "x"`, `scala = do mayor`, que falla en `do`). Para cada error se prueban las palabras de su línea que están a una letra de una palabra del lenguaje (reservadas, tónicas y funciones; distancia de Damerau-Levenshtein 1) o dos palabras que juntas forman una (`repet icion`): se cambia la palabra, se vuelve a analizar y **solo si así desaparece el error** se agrega la sugerencia y el error se marca en la palabra mal escrita (si no, queda el error sintáctico original, sin sugerencia).
  - **La palabra no rompe la sintaxis** (`tmpo = 140`, `si faso { }`, `invertr(coro)`): un nombre que nunca se declaró (con un tipo o como pista), que sale una sola vez en el programa y está a una letra de una palabra del lenguaje de 4 letras o más. Un nombre que sale en varios lugares es una variable de verdad (aunque su declaración esté rota), no una palabra mal escrita. Se buscan **siempre, aunque haya otros errores**. En una línea que ya tiene un error solo se revisan las palabras que van **después** del último error: las de antes pueden ser la causa de ese error (sería el mismo problema dos veces), pero las de después el sintáctico se las saltó al recuperarse.
  - **Dos palabras donde va el instrumento** (`bajo_1 trianguldds cuadrad {`): si una está a una letra de un instrumento, es el instrumento mal escrito (`¿quisiste escribir 'cuadrada'?`) y la otra es la que sobra (otro error: `No se esperaba 'trianguldds' entre el nombre de la pista y su instrumento`). Si ninguna se parece, es un solo error: `'foo bar' no es un instrumento`.
- **Error léxico en la cabecera de una pista** (`acompa@namiento piao {`, `acompanamiento pi@no {`): el lexema con error ocupa el lugar del nombre o del instrumento, así que se toma como tal y **se analiza el bloque de la pista igual**. Si no, la recuperación en modo pánico se saltaba el bloque entero, y los errores de adentro (`[13, 3, 5]`, una `}` que falta) no salían hasta corregir la cabecera.
- **Pedazo completo con error, como en Java.** Un error que deja inválido un pedazo de código lo marca completo, no solo el lugar del error. En Java, una palabra de más antes de los `import` hace que cada línea de abajo salga como error (`class, interface, enum, or record expected`); aquí es igual (`sintactico/BloquesConError.java`):
  - **Falta `{`** (`acompanamiento piano` sin su `{`, `repetir x3 1_:2 5_:2 | }`): desde el encabezado hasta la `}` que quedó sin pareja.
  - **Falta `}`** (`Falta '}' para cerrar el bloque abierto en la línea 42`): desde el encabezado del bloque hasta donde debía cerrarse.
  - **Falta `]` / `[`** de un acorde o **`)`** de un paréntesis: desde el que abre hasta donde falta el que cierra (o al revés).
  - **Cualquier otro error en el encabezado de un bloque** (`repetr vueltas {`, `acompanamiento pino {`, `si modoJefe == {`): la sentencia completa, con todo su bloque hasta su `}`.
  
  En el editor se subraya todo el pedazo, línea por línea. En la tabla, además del error principal (que dice qué está mal y sugiere cómo arreglarlo), cada otra línea del pedazo sale como `Parte del bloque 'acompanamiento piano { ... }' de la línea 40, que tiene un error de sintaxis: el bloque completo no es válido hasta corregirlo`. Una línea que ya tiene su propio error lo conserva. Una llave que sobra (`Sobra '{'`) se marca sola.
- **Todos los errores juntos.** La tabla de errores muestra todos los errores léxicos y sintácticos del programa, ordenados por línea y columna, y la consola cuenta cuántos son de cada fase.
- **Advertencias** (no impiden compilar, se subrayan en amarillo): un nombre sin declarar que se parece a otro que sí se declaró (`fase` cuando se declaró `fse`), o una llamada a una función que no es predefinida y no se parece a ninguna.

---

## 5. Tipos de datos y operaciones

| Tipo | Valores | Ejemplo |
|---|---|---|
| `entero` | números enteros | `entero vueltas = 2` |
| `texto` | cadenas | `texto autor = "Ana"` |
| `logico` | `verdadero`, `falso` | `logico jefe = falso` |
| `frase` | fragmento musical | `frase coro = { 1:4 3:4 5:2 \| }` |

| Operación | Tipos | Resultado |
|---|---|---|
| `a + b`, `a - b`, `a * b`, `a / b` | entero, entero | entero (división entera) |
| `-a`, `+a` | entero | entero |
| `a + b` | texto con texto, entero o logico | texto (concatenación) |
| `a + b` | frase, frase | frase (una después de la otra) |
| `a * n` o `n * a` | frase, entero | frase (repetida n veces) |
| `==`, `!=` | mismo tipo (no frase) | logico |
| `<`, `>`, `<=`, `>=` | entero, entero | logico |
| `y`, `o` | logico, logico | logico |
| `no a` | logico | logico |

### Funciones predefinidas

| Función | Recibe | Devuelve | Qué hace |
|---|---|---|---|
| `invertir(f)` | frase | frase | Toca la frase al revés. |
| `subir(f, n)` | frase, entero | frase | Sube la frase n semitonos. |
| `bajar(f, n)` | frase, entero | frase | Baja la frase n semitonos. |
| `longitud(x)` | texto o frase | entero | Número de caracteres o de notas. |

---

## 6. Reglas semánticas

> **Retirado.** El analizador semántico ya no forma parte del compilador; su código quedó en `demo/muerto/semantico/`. Estas reglas se conservan solo como referencia: el IDE ya no las verifica.

### Variables y tipos
1. Toda variable debe **declararse antes de usarse**.
2. No se puede declarar dos veces el mismo nombre, ni usar el nombre de una pista o de una función predefinida.
3. El valor asignado debe ser **del mismo tipo** que la variable.
4. Cada operador solo acepta los tipos de la tabla de la sección 5.
5. **División entre cero** con valores conocidos es un error.
6. Las funciones deben recibir el número y los tipos de argumentos correctos.
7. La condición de un `si` debe ser de tipo `logico`.
8. Cada bloque `si`/`sino` abre un **ámbito** nuevo: lo que se declara dentro no existe fuera.
9. *Advertencia:* variable declarada pero nunca usada.
10. *Advertencia:* variable usada sin haberle asignado valor.

### Configuración
11. `titulo`, `tempo`, `compas` y `escala` se declaran **una sola vez**, **al inicio** (antes de pistas y frases) y **no dentro de un `si`**.
12. `titulo` debe ser texto y `tempo` un entero entre **20 y 300**.
13. *Advertencia:* si falta alguno, se usan los valores por defecto: 120 BPM, 4/4 y do mayor.

### Música
14. **Cada compás (lo que hay entre dos `|`) debe sumar exactamente lo que indica la cifra de compás.** Por ejemplo, en 4/4 debe sumar 4 negras.
15. Una nota sin duración **hereda la duración de la anterior**; la primera es negra.
16. La **ligadura `~`** solo puede unir dos notas (o acordes) iguales.
17. Una nota no puede subir ni bajar más de **3 octavas** (`^^^` o `___`).
18. `repetir` necesita un entero **mayor que 0**. Si su contenido tiene barras, debe empezar al inicio de un compás y terminar con `|`.
19. `transponer` necesita un entero; más de 24 semitonos genera una advertencia.
20. Una frase que contiene compases completos solo puede tocarse **al inicio de un compás**. Al unir frases (`a + b`), si `b` tiene compases, `a` debe terminar con `|`.
21. Dentro de la música solo se pueden usar variables de tipo `frase`.
22. No puede haber dos pistas con el mismo nombre.
23. *Advertencia:* acorde con notas repetidas.
24. *Advertencia:* pista vacía o con el último compás incompleto.
25. *Advertencia:* las pistas duran distinto, así que la más corta se queda en silencio al final.
26. *Advertencia:* las ramas de un `si` musical duran distinto.

### Listas de notas y `repeticion`
27. En una lista de notas solo van notas con letra, silencios (`0`) y acordes; una dinámica distinta de `f` (por ejemplo `mf`) es un error.
28. Las listas de notas se cuentan como pistas sin nombre: aparecen en la tabla de símbolos como `instrumento (línea:columna)`, y las reglas 11 y 25 se les aplican igual.
29. *Advertencia:* lista de notas vacía, o `repeticion` sin instrumentos.
30. *Advertencia:* si las notas de una lista no suman compases completos (en 4/4, un múltiplo de 4 negras), el último compás queda incompleto.
31. *Advertencia:* dentro de una `repeticion`, si la lista más larga no dura un múltiplo de otra, al repetirse se van desfasando. Si es múltiplo (por ejemplo un bajo de un compás bajo una melodía de dos), no hay advertencia.
32. Las listas de una `repeticion` sin número no terminan, así que no se comparan con la duración de las demás pistas (regla 25). Con `repeticion x4`, cada lista dura 4 veces lo que suma.
33. La escala solo afecta a las notas escritas como grados. Si el programa solo usa notas con letra, no se advierte que falta la escala.
