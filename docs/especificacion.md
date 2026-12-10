# Especificación del lenguaje

Lenguaje para componer música de videojuegos independientes. Las notas se escriben como **grados numéricos de la escala** (1 = primera nota, 2 = segunda…), al estilo de la notación numérica.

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
| Palabras reservadas | TIPO_DATO | `entero`, `texto`, `logico`, `frase` | Tipo de una variable. |
| Palabras reservadas | INSTRUMENTO | `piano`, `guitarra`, `bajo`, `sintetizador`, `cuadrada`, `triangular`, `sierra`, `ruido` | Timbre de una pista; incluye ondas chiptune. |
| Palabras reservadas | TONICA | `do`, `re`, `mi`, `fa`, `sol`, `la`, `si`, `fa#`, `sib` | Nota base de la escala. |
| Palabras reservadas | MODO | `mayor`, `menor` | Modo de la escala. |
| Elementos musicales | NOTA | `1`, `5^`, `3_`, `4#`, `7b`, `1^^` | Grado de la escala, con alteración y octava opcionales. |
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

Cada tipo de token tiene un **código numérico** (`TipoToken.codigo()`) que la pestaña **Tokens** del IDE muestra junto con su categoría. La centena indica la categoría y las unidades el token dentro de ella, así que el código basta para saber de qué clase es un token (`codigo / 100`). `FIN` tiene el código 0.

| Categoría | Códigos | Tokens |
|---|---|---|
| Palabra reservada | 101–112 | 101 `KW_TITULO`, 102 `KW_TEMPO`, 103 `KW_COMPAS`, 104 `KW_ESCALA`, 105 `KW_REPETIR`, 106 `KW_TRANSPONER`, 107 `KW_SI`, 108 `KW_SINO`, 109 `TIPO_DATO`, 110 `INSTRUMENTO`, 111 `TONICA`, 112 `MODO` |
| Elemento musical | 201–205 | 201 `NOTA`, 202 `SILENCIO`, 203 `DURACION`, 204 `CIFRA_COMPAS`, 205 `DINAMICA` |
| Literal | 301–304 | 301 `ENTERO`, 302 `REPETICION`, 303 `CADENA`, 304 `BOOLEANO` |
| Identificador | 401 | 401 `ID` |
| Operador | 501–515 | 501 `OP_ASIG`, 502 `OP_SUMA`, 503 `OP_RESTA`, 504 `OP_MULT`, 505 `OP_DIV`, 506 `OP_IGUAL`, 507 `OP_DIFERENTE`, 508 `OP_MENOR`, 509 `OP_MAYOR`, 510 `OP_MENOR_IGUAL`, 511 `OP_MAYOR_IGUAL`, 512 `OP_Y`, 513 `OP_O`, 514 `OP_NO`, 515 `LIGADURA` |
| Delimitador | 601–608 | 601 `BARRA_COMPAS`, 602 `LLAVE_IZQ`, 603 `LLAVE_DER`, 604 `CORCHETE_IZQ`, 605 `CORCHETE_DER`, 606 `PAR_IZQ`, 607 `PAR_DER`, 608 `COMA` |
| Comentario | 701 | 701 `COMENTARIO` |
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
7. **Bemol y octava abajo.** Una nota que termina en `b` o `_` no puede ir pegada a una letra o dígito: `7b` es una nota, pero `7bajo` es la nota `7` seguida del ID `bajo`. Si pasa, la nota se acorta un carácter a la vez hasta que quede separada.

### Errores léxicos

| Error | Ejemplo |
|---|---|
| Carácter no reconocido | `@`, `$`, `!`, `ñ` (fuera de cadenas y comentarios) |
| Cadena sin cerrar | `"Bosque` |
| Grado fuera de escala | `8#`, `9^` |
| Silencio con alteración u octava | `0#`, `0^` |
| Duración no válida | `:3`, `:` |
| Cifra de compás no válida | `4/3`, `04/4` |

---

## 4. Gramática (EBNF)

Esta es la versión **EBNF**, más fácil de leer. Para el análisis formal (FIRST, FOLLOW, matriz predictiva) se usa la versión en **BNF pura, factorizada por la izquierda**, que está en [teoria.md §5.2](teoria.md#52-gramática-libre-de-contexto-del-lenguaje) y en `gramatica/GramaticaRitmo.java`. Se verificó que esa versión es **LL(1)**: la matriz predictiva no tiene conflictos (Herramientas → Gramática LL(1), F10).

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
- Si el analizador léxico ya reportó un error en ese lugar, no se agrega un error sintáctico que solo sería su consecuencia.
- `repetir { … }`, `transponer { … }` y `si { … }` sin valor reportan qué falta y se sigue analizando el bloque.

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
