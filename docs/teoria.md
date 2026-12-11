# CompilaPapu: fundamentos teóricos

Documento de apoyo para **Lenguajes y Autómatas I (SCD-1015)**. Explica, tema por tema del temario, la teoría detrás del compilador del lenguaje `.ritmo` y dónde está implementada.

- Especificación del lenguaje (tokens, ER, gramática EBNF, reglas semánticas): [especificacion.md](especificacion.md)
- Generador de analizadores léxicos: [generador_lexico.md](generador_lexico.md)

> **Herramientas en el IDE.** Casi todas las tablas de este documento las calcula el propio compilador, y se pueden ver en vivo:
> - **Herramientas → Generador léxico y autómatas (F9):** muestra la ER, el AFND de Thompson, el AFD por subconjuntos, el AFD mínimo, su diagrama, y permite probar cadenas.
> - **Herramientas → Gramáticas (F10):** para la gramática de `.ritmo` o cualquier otra que se escriba: conjuntos FIRST y FOLLOW, matriz predictiva, análisis de ambigüedad, conversión a forma normal de Chomsky y prueba de cadenas con CYK.
> - **Herramientas → Analizar con la tabla LL(1) (F11):** traza pila | entrada | acción, árbol de derivación y derivación por la izquierda del archivo abierto.
> - **Herramientas → Simulador de Máquinas de Turing (F8):** ejecuta máquinas de Turing paso a paso.

## Índice

1. [Introducción a la teoría de lenguajes formales](#1-introducción-a-la-teoría-de-lenguajes-formales)
2. [Expresiones regulares](#2-expresiones-regulares)
3. [Autómatas finitos](#3-autómatas-finitos)
4. [Análisis léxico](#4-análisis-léxico)
5. [Análisis sintáctico](#5-análisis-sintáctico)
6. [Máquinas de Turing](#6-máquinas-de-turing)
7. [Dónde está cada tema](#7-dónde-está-cada-tema)

---

## 1. Introducción a la teoría de lenguajes formales

### 1.1 Alfabeto

Un **alfabeto** Σ es un conjunto finito y no vacío de símbolos. En el compilador intervienen **dos** alfabetos.

**a) Alfabeto de entrada (caracteres), usado por el analizador léxico:**

| Subconjunto | Símbolos | Cantidad |
|---|---|---|
| L, letras | `a`–`z`, `A`–`Z` (sin `ñ` ni acentos) | 52 |
| D, dígitos | `0`–`9` | 10 |
| S, símbolos | `_ # ^ : . / " = ! < > + - * ~ \| { } [ ] ( ) ,` | 23 |
| B, blancos | espacio, tabulador `\t`, salto de línea `\n`, retorno `\r` | 4 |

**Σ = L ∪ D ∪ S ∪ B**, con |Σ| = 89 símbolos.

Dentro de una cadena `"..."` o de un comentario `// ...` se acepta además cualquier carácter excepto `\n`, como `ñ`, `á` o `@`. Fuera de ellos, un carácter que no esté en Σ es un **error léxico** ("Carácter no reconocido").

**b) Alfabeto de tokens, usado por el analizador sintáctico:**

Para el sintáctico, cada token es un solo símbolo. Su alfabeto es el conjunto de **48 terminales** de la gramática (sección 5.2): `KW_TEMPO`, `OP_ASIG`, `NOTA`, `ID`, `FIN`, etc.

### 1.2 Cadenas

Una **cadena** sobre Σ es una secuencia finita de símbolos de Σ.

| Concepto | Definición | Ejemplo en `.ritmo` |
|---|---|---|
| Cadena vacía | ε, la cadena sin símbolos; \|ε\| = 0 | La parte opcional de `\.?` en DURACION puede ser ε |
| Longitud | \|w\| = número de símbolos | \|`tempo`\| = 5, \|`4/4`\| = 3 |
| Concatenación | w·v = los símbolos de w seguidos de los de v | `fa` · `#` = `fa#` |
| Potencia | wⁿ = w concatenada n veces, w⁰ = ε | `^`³ = `^^^` (tres octavas arriba) |
| Prefijo, sufijo, subcadena | Partes inicial, final o intermedia de w | `fa` es prefijo de `fa#` |
| Σ\* | Todas las cadenas sobre Σ (incluye ε) | |
| Σ⁺ | Σ\* − {ε} | |

### 1.3 Lenguajes, tipos y herramientas

Un **lenguaje** es un conjunto de cadenas: L ⊆ Σ\*. Por ejemplo, L(DURACION) = {`:1`, `:2`, `:4`, `:8`, `:16`, `:1.`, `:2.`, `:4.`, `:8.`, `:16.`} es un lenguaje finito de 10 cadenas, y L(ID) es infinito.

Operaciones sobre lenguajes: unión L ∪ M, concatenación LM = {xy | x ∈ L, y ∈ M}, cerradura de Kleene L\* = ε ∪ L ∪ LL ∪ ...

**Jerarquía de Chomsky** y en qué parte del compilador aparece cada tipo:

| Tipo | Lenguaje | Se describe con | Se reconoce con | En CompilaPapu |
|---|---|---|---|---|
| 3 | Regular | Expresión regular, gramática regular | Autómata finito | **Tokens** (análisis léxico) |
| 2 | Libre de contexto | Gramática libre de contexto (GLC) | Autómata de pila | **Estructura del programa** (análisis sintáctico). La pila es la de la recursión |
| 1 | Dependiente del contexto | Gramática dependiente del contexto | Autómata linealmente acotado | **Reglas semánticas**: declarar antes de usar, tipos, que cada compás sume lo que dice la cifra. Se verifican con la tabla de símbolos |
| 0 | Recursivamente enumerable | Gramática sin restricciones | Máquina de Turing | Simulador de MT (§6, IDE F8) |

**Herramientas**: para lenguajes regulares hay generadores de analizadores léxicos (Lex/Flex, JFlex y el [generador propio del proyecto](generador_lexico.md)). Para lenguajes libres de contexto hay generadores de analizadores sintácticos (Yacc/Bison, CUP, ANTLR, JavaCC).

### 1.4 Estructura de un traductor

Un **traductor** recibe un programa escrito en un lenguaje fuente y produce uno equivalente en un lenguaje objeto, reportando los errores que encuentre. Un **compilador** traduce todo el programa antes de ejecutarlo. Un **intérprete** lo ejecuta instrucción por instrucción.

Todo traductor tiene dos partes:
- **Análisis (front-end):** entiende el programa fuente. Es lo que implementa CompilaPapu.
- **Síntesis (back-end):** produce el programa objeto. En este lenguaje sería generar el audio o un archivo MIDI.

```mermaid
flowchart LR
    F[/"Programa fuente<br>(.ritmo)"/] --> A
    subgraph A ["Análisis (front-end) — CompilaPapu"]
        L[Léxico] --> S[Sintáctico] --> M[Semántico]
    end
    A --> R[Representación intermedia<br>AST + tabla de símbolos]
    R --> B
    subgraph B ["Síntesis (back-end) — trabajo futuro"]
        G[Generación de código] --> O[Optimización]
    end
    B --> X[/"Programa objeto<br>(audio / MIDI)"/]
    T[(Tabla de símbolos)] -.- A
    E[Manejo de errores] -.- A
```

### 1.5 Fases de un compilador

```mermaid
flowchart TD
    F[/"Texto fuente"/] -->|caracteres| L["<b>1. Análisis léxico</b><br>AnalizadorLexico<br>(o AnalizadorGenerado)"]
    L -->|"tokens (tipo, lexema, línea, columna)"| S["<b>2. Análisis sintáctico</b><br>AnalizadorSintactico<br>LL(1) descendente recursivo"]
    S -->|"árbol de derivación + árbol abstracto (AST)"| R[/"Resultado"/]
    L -.->|errores léxicos| E[(Lista de errores)]
    S -.->|errores sintácticos| E
```

| Fase | Entrada → salida | Código | Pestaña del IDE |
|---|---|---|---|
| Léxico | caracteres → tokens | `lexico/AnalizadorLexico.java`, `generador/*` | Tokens |
| Sintáctico | tokens → árbol de derivación y AST | `sintactico/AnalizadorSintactico.java`, `ast/*`, `gramatica/AnalizadorPredictivo.java` | Árbol de derivación, Árbol abstracto (AST) |
| ~~Semántico~~ | retirado: el código está en `demo/muerto/semantico/` y ya no se compila | | |
| Errores | todas | `errores/ErrorCompilacion.java` | Errores, y subrayado en el editor |

Las dos fases (léxico y sintáctico) se ejecutan juntas con el botón **▶ Compilar** (F5), y cada una llena su pestaña. El analizador semántico se retiró del proyecto.

---

## 2. Expresiones regulares

### 2.1 Definición formal

Sobre un alfabeto Σ, las expresiones regulares (ER) y el lenguaje L(r) que denotan se definen así:

| ER | Lenguaje | Significado |
|---|---|---|
| ∅ | ∅ | Ninguna cadena |
| ε | {ε} | La cadena vacía |
| a (a ∈ Σ) | {a} | Un símbolo |
| r \| s | L(r) ∪ L(s) | Unión (alternativa) |
| r s | L(r) L(s) | Concatenación |
| r\* | L(r)\* | Cerradura de Kleene |

**Operadores derivados** que usamos: r⁺ = r r\*, r? = r | ε, la clase `[a-z]` = a | b | … | z, y la clase negada `[^"\n]` = cualquier símbolo excepto `"` y `\n`.

**Precedencia**, de mayor a menor: `* + ?`, después la concatenación, después `|`. Los paréntesis agrupan.

### 2.2 Diseño de las ER del lenguaje

Las ER de todos los tokens están en la [sección 3 de la especificación](especificacion.md#3-expresiones-regulares). Algunas, con su diseño explicado:

| Token | ER | Cómo se construyó |
|---|---|---|
| NOTA | `[1-7](#\|b)?(\^+\|_+)?` | Un grado del 1 al 7, luego una alteración opcional, luego una o más marcas de octava (todas iguales) opcionales |
| DURACION | `:(1\|2\|4\|8\|16)\.?` | Dos puntos, una figura de un conjunto finito y un puntillo opcional |
| CIFRA_COMPAS | `[1-9][0-9]*/(1\|2\|4\|8\|16)` | Un numerador sin ceros a la izquierda, `/` y una figura válida |
| ENTERO | `[89]\|[0-9][0-9]+` | Los dígitos del 1 al 7 solos ya son NOTA, así que un entero es 8, 9 o dos dígitos o más |
| REPETICION | `x[1-9][0-9]*` | Una `x` seguida de un número positivo |
| NOTA_LETRA | `[A-Ga-g](#\|b)?[0-8]?` | Una letra de la A a la G (mayúscula o minúscula), una alteración opcional y una octava opcional del 0 al 8 |
| CADENA | `"[^"\n]*"` | Comillas que encierran cualquier cosa excepto comillas o salto de línea |

### 2.3 Aplicaciones: generar cadenas desde una ER, y una ER desde cadenas

- **De ER a cadenas.** `x[1-9][0-9]*` genera `x1`, `x2`, …, `x9`, `x10`, `x11`, … (infinitas). No genera `x0` ni `x05`, que el analizador reconoce como ID.
- **De cadenas a ER.** Para describir {`do`, `re`, `mi`, `fa`, `sol`, `la`, `si`, `do#`, `fa#`, `sib`, `mib`, …} se generaliza a "nombre de nota seguido de `#` o `b` opcional": `(do|re|mi|fa|sol|la|si)(#|b)?`.
- **Aplicación real.** Las ER son la entrada del [generador de analizadores léxicos](generador_lexico.md): a partir de ellas se construye automáticamente el analizador.

En el IDE (F9 → "Expresión regular propia…") se puede escribir cualquier ER y ver su autómata.

---

## 3. Autómatas finitos

### 3.1 Definición y clasificación

Un **autómata finito determinista (AFD)** es una quíntupla **M = (Q, Σ, δ, q₀, F)**:
- Q, conjunto finito de estados
- Σ, alfabeto de entrada
- δ : Q × Σ → Q, función de transición (para cada estado y símbolo hay **a lo más un** estado siguiente)
- q₀ ∈ Q, estado inicial
- F ⊆ Q, estados finales (de aceptación)

M acepta w si, partiendo de q₀ y leyendo w símbolo por símbolo, termina en un estado de F.

Un **autómata finito no determinista (AFND)** cambia la función de transición por **δ : Q × (Σ ∪ {ε}) → P(Q)**: desde un estado, con un mismo símbolo se puede ir a varios estados, y existen transiciones ε que no consumen ningún símbolo. Acepta w si **algún** camino termina en un estado final.

| Tipo | Transiciones | ¿Transiciones ε? | Uso en el proyecto |
|---|---|---|---|
| AFD | Una por símbolo (o ninguna) | No | El analizador léxico se ejecuta con un AFD mínimo |
| AFND | Varias por símbolo | No | |
| AFND-ε | Varias por símbolo | Sí | Lo produce el método de Thompson a partir de una ER |

**Teorema (Kleene):** las ER, los AFND-ε, los AFND y los AFD describen exactamente la misma clase de lenguajes: los **regulares**. Las construcciones de las secciones 3.2 a 3.4 son la demostración en forma de algoritmo, y el generador las ejecuta en ese orden: **ER → AFND-ε → AFD → AFD mínimo**.

### 3.3 Representación de ER usando AFND (método de Thompson)

*Se presenta antes que el 3.2 porque el AFD se construye a partir de este AFND.*

Cada operador de la ER se convierte en un fragmento de AFND con **un estado inicial y un estado final**, y los fragmentos se conectan con transiciones ε:

| ER | Fragmento (i = inicial, f = final) | Estados nuevos |
|---|---|---|
| a | i —a→ f | 2 |
| r s | (r) —ε→ (s); el inicio de r y el final de s | 0 |
| r \| s | i —ε→ r, i —ε→ s; r —ε→ f, s —ε→ f | 2 |
| r\* | i —ε→ r, i —ε→ f; r —ε→ inicio de r, r —ε→ f | 2 |
| r⁺ | igual que r\*, sin i —ε→ f | 2 |
| r? | i —ε→ r, i —ε→ f; r —ε→ f | 2 |

Implementación: `generador/AFND.java` (método `construir`).

**Ejemplo: DURACION = `:(1|2|4|8|16)\.?`**. El AFND resultante tiene **26 estados** (el 0 es el inicial y el 25 el final):

| Estado | Transiciones | Final |
|---|---|---|
| → 0 | `:` → 1 |  |
| 1 | ε → 2 |  |
| 2 | ε → 3, ε → 4 |  |
| 3 | ε → 5, ε → 6 |  |
| 4 | `1` → 7 |  |
| 5 | ε → 8, ε → 9 |  |
| 6 | `8` → 10 |  |
| 7 | ε → 11 |  |
| 8 | ε → 12, ε → 13 |  |
| 9 | `4` → 14 |  |
| 10 | ε → 15 |  |
| 11 | `6` → 16 |  |
| 12 | `1` → 17 |  |
| 13 | `2` → 18 |  |
| 14 | ε → 19 |  |
| 15 | ε → 20 |  |
| 16 | ε → 20 |  |
| 17 | ε → 21 |  |
| 18 | ε → 21 |  |
| 19 | ε → 15 |  |
| 20 | ε → 22 |  |
| 21 | ε → 19 |  |
| 22 | ε → 23, ε → 24 |  |
| 23 | `.` → 25 |  |
| 24 |  | ✔ |
| 25 | ε → 24 |  |

### 3.2 Conversión de AFND a AFD (construcción de subconjuntos)

Cada estado del AFD es un **conjunto** de estados del AFND:

```
D0 = cerradura-ε({q0})
mientras haya un estado T del AFD sin procesar:
    para cada símbolo a:
        U = cerradura-ε(mover(T, a))
        si U no está en el AFD, se agrega como estado nuevo
        δ(T, a) = U
Un estado del AFD es final si contiene un estado final del AFND.
```

- **cerradura-ε(T)**: los estados alcanzables desde T usando solo transiciones ε.
- **mover(T, a)**: los estados a los que se llega desde T leyendo a.

Para no procesar los 65 536 caracteres uno por uno, el alfabeto se divide en **clases**: caracteres que se comportan igual en todas las transiciones. En DURACION las clases son `.`, `1`, `2`, `4`, `6`, `8` y `:`.

Resultado para DURACION: **AFD de 8 estados**.

| Estado | Subconjunto del AFND | `.` | `1` | `2` | `4` | `6` | `8` | `:` | Final |
|---|---|---|---|---|---|---|---|---|---|
| → D0 | {0} | — | — | — | — | — | — | D1 |  |
| D1 | {1, 2, 3, 4, 5, 6, 8, 9, 12, 13} | — | D2 | D3 | D4 | — | D5 | — |  |
| D2 | {7, 11, 15, 17, 19, 20, 21, 22, 23, 24} | D6 | — | — | — | D7 | — | — | ✔ |
| D3 | {15, 18, 19, 20, 21, 22, 23, 24} | D6 | — | — | — | — | — | — | ✔ |
| D4 | {14, 15, 19, 20, 22, 23, 24} | D6 | — | — | — | — | — | — | ✔ |
| D5 | {10, 15, 20, 22, 23, 24} | D6 | — | — | — | — | — | — | ✔ |
| D6 | {24, 25} | — | — | — | — | — | — | — | ✔ |
| D7 | {16, 20, 22, 23, 24} | D6 | — | — | — | — | — | — | ✔ |

Implementación: `generador/AFD.java` (método `porSubconjuntos`).

### 3.4 Minimización de estados

Dos estados son **equivalentes** si, para toda cadena w, ambos aceptan w o ambos la rechazan. El AFD mínimo junta cada grupo de estados equivalentes en uno solo.

**Algoritmo de Moore (refinamiento de particiones):**
1. Partición inicial Π₀: estados no finales y estados finales. En el lenguaje completo, los finales se separan además por el token que reconocen.
2. Dos estados siguen en el mismo grupo solo si, para cada símbolo, sus transiciones van al mismo grupo.
3. Se repite el paso 2 hasta que la partición ya no cambie.

Para DURACION:

- **Π0** = {D0, D1} {D2, D3, D4, D5, D6, D7}
- **Π1** = {D0} {D1} {D2} {D3, D4, D5, D7} {D6}
- **Π2** = {D0} {D1} {D2} {D3, D4, D5, D7} {D6}

D3, D4, D5 y D7 (después de `:2`, `:4`, `:8` y `:16`) son equivalentes: desde todos ellos solo se puede leer un `.` opcional. D2 (después de `:1`) es distinto porque todavía puede leer un `6`. **Resultado: 5 estados** (pasó de 8 a 5).

| Estado | Agrupa | `.` | `1` | `2` | `4` | `6` | `8` | `:` | Final |
|---|---|---|---|---|---|---|---|---|---|
| → q0 | {D0} | — | — | — | — | — | — | q1 |  |
| q1 | {D1} | — | q2 | q3 | q3 | — | q3 | — |  |
| q2 | {D2} | q4 | — | — | — | q3 | — | — | ✔ |
| q3 | {D3, D4, D5, D7} | q4 | — | — | — | — | — | — | ✔ |
| q4 | {D6} | — | — | — | — | — | — | — | ✔ |

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0)) -->|":"| q1((q1))
    q1 -->|"1"| q2(((q2)))
    q1 -->|"[248]"| q3(((q3)))
    q2 -->|"6"| q3
    q2 -->|"."| q4(((q4)))
    q3 -->|"."| q4
```

Implementación: `generador/AFD.java` (método `minimizar`).

### 3.5 Aplicación: los autómatas del lenguaje `.ritmo`

**AFD mínimos de los tokens principales**, generados por el propio compilador:

#### NOTA — `[1-7](#|b)?(\^+|_+)?`

AFND: 22 estados → AFD: 6 → AFD mínimo: 5 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1(((q1)))
    q2(((q2)))
    q3(((q3)))
    q4(((q4)))
    q0 -->|"[1-7]"| q1
    q1 -->|"[#35;b]"| q2
    q1 -->|"^"| q3
    q1 -->|"_"| q4
    q2 -->|"^"| q3
    q2 -->|"_"| q4
    q3 -->|"^"| q3
    q4 -->|"_"| q4
```

#### DURACION — `:(1|2|4|8|16)\.?`

AFND: 26 estados → AFD: 8 → AFD mínimo: 5 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2(((q2)))
    q3(((q3)))
    q4(((q4)))
    q0 -->|":"| q1
    q1 -->|"1"| q2
    q1 -->|"[248]"| q3
    q2 -->|"."| q4
    q2 -->|"6"| q3
    q3 -->|"."| q4
```

#### CIFRA_COMPAS — `[1-9][0-9]*/(1|2|4|8|16)`

AFND: 28 estados → AFD: 9 → AFD mínimo: 5 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2((q2))
    q3(((q3)))
    q4(((q4)))
    q0 -->|"[1-9]"| q1
    q1 -->|"/"| q2
    q1 -->|"[0-9]"| q1
    q2 -->|"1"| q3
    q2 -->|"[248]"| q4
    q3 -->|"6"| q4
```

#### ENTERO — `[89]|[0-9][0-9]+`

AFND: 10 estados → AFD: 4 → AFD mínimo: 3 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2(((q2)))
    q0 -->|"[0-7]"| q1
    q0 -->|"[89]"| q2
    q1 -->|"[0-9]"| q2
    q2 -->|"[0-9]"| q2
```

#### REPETICION — `x[1-9][0-9]*`

AFND: 8 estados → AFD: 4 → AFD mínimo: 3 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2(((q2)))
    q0 -->|"x"| q1
    q1 -->|"[1-9]"| q2
    q2 -->|"[0-9]"| q2
```

#### TONICA — `(do|re|mi|fa|sol|la|si)(#|b)?`

AFND: 50 estados → AFD: 17 → AFD mínimo: 9 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2((q2))
    q3((q3))
    q4((q4))
    q5((q5))
    q6(((q6)))
    q7((q7))
    q8(((q8)))
    q0 -->|"d"| q1
    q0 -->|"[fl]"| q2
    q0 -->|"m"| q3
    q0 -->|"r"| q4
    q0 -->|"s"| q5
    q1 -->|"o"| q6
    q2 -->|"a"| q6
    q3 -->|"i"| q6
    q4 -->|"e"| q6
    q5 -->|"i"| q6
    q5 -->|"o"| q7
    q6 -->|"[#35;b]"| q8
    q7 -->|"l"| q6
```

#### ID — `[a-zA-Z_][a-zA-Z0-9_]*`

AFND: 6 estados → AFD: 3 → AFD mínimo: 2 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1(((q1)))
    q0 -->|"[A-Z_a-z]"| q1
    q1 -->|"[0-9A-Z_a-z]"| q1
```

#### CADENA — `"[^"\n]*"`

AFND: 8 estados → AFD: 4 → AFD mínimo: 3 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2(((q2)))
    q0 -->|"#quot;"| q1
    q1 -->|"[^\n#quot;]"| q1
    q1 -->|"#quot;"| q2
```

#### COMENTARIO — `//[^\n]*`

AFND: 8 estados → AFD: 4 → AFD mínimo: 3 estados.

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0((q0))
    q1((q1))
    q2(((q2)))
    q0 -->|"/"| q1
    q1 -->|"/"| q2
    q2 -->|"[^\n]"| q2
```

**El analizador léxico completo.** Las 58 reglas de la especificación (tokens, palabras reservadas, operadores y reglas de error) se combinan en un solo AFND con un estado inicial nuevo, que tiene una transición ε hacia el AFND de cada regla:

| Etapa | Estados |
|---|---|
| AFND (Thompson) | 737 |
| AFD (subconjuntos) | 231 |
| AFD mínimo | **183** (con 5220 transiciones) |
| Alfabeto | 58 clases de caracteres |

Cuando un estado final reconoce varias reglas, gana la que aparece primero (por eso las palabras reservadas van antes que ID). Al recorrer el texto se aplica la **regla del lexema más largo**: se avanza mientras haya transición y se regresa al último estado final por el que se pasó.

**Relación con el analizador escrito a mano.** `lexico/AnalizadorLexico.java` implementa el mismo AFD con código: cada método `leerNumero`, `leerPalabra`, `leerCadena`, etc. es un grupo de estados, y cada `if`/`while` es una transición. Se verificó que **los dos analizadores producen exactamente los mismos tokens y errores** en los 4 ejemplos y en 200 000 textos generados al azar. En el IDE se puede usar cualquiera de los dos (menú *Compilar → Usar el analizador léxico generado*).

---

## 4. Análisis léxico

### 4.1 Funciones del analizador léxico
- Leer el texto carácter por carácter y agruparlo en **lexemas**.
- Clasificar cada lexema en un **token** y guardar su línea y columna.
- Descartar espacios y saltos de línea. Los comentarios se reconocen como token COMENTARIO y el sintáctico los ignora.
- Detectar y reportar **errores léxicos** sin detenerse.

### 4.2 Componentes léxicos, patrones y lexemas
- **Token (componente léxico):** la categoría, por ejemplo `NOTA`.
- **Patrón:** la regla que describe sus lexemas; aquí, una ER: `[1-7](#|b)?(\^+|_+)?`.
- **Lexema:** el texto concreto del programa, por ejemplo `5^`.

La tabla completa de tokens está en la [sección 2 de la especificación](especificacion.md#2-tabla-de-tokens).

### 4.3 Tabla de tokens
La pestaña **Tokens** del IDE (se llena al compilar, F5) muestra, para cada token encontrado: número, lexema, tipo de token, **código numérico**, categoría, línea y columna. Los códigos se agrupan por centenas según la categoría (100 palabras reservadas, 200 elementos musicales, 300 literales, 400 identificadores, 500 operadores, 600 delimitadores, 700 comentarios y 0 para el fin de archivo); la lista completa está en la [especificación](especificacion.md#códigos-de-token).

| Lexema | Token | Código | Categoría |
|---|---|---|---|
| `tempo` | KW_TEMPO | 102 | Palabra reservada |
| `=` | OP_ASIG | 501 | Operador |
| `120` | ENTERO | 301 | Literal |
| `5^` | NOTA | 201 | Elemento musical |
| `{` | LLAVE_IZQ | 602 | Delimitador |

### 4.4 Errores léxicos
Están documentados en la [especificación](especificacion.md#errores-léxicos): carácter no reconocido, cadena sin cerrar, grado fuera de escala, silencio con alteración, duración no válida y cifra de compás no válida. En el generador son **reglas de error**: ER que reconocen el lexema mal formado completo (por ejemplo `:([0-9]+\.?)?` para `:3`). Así el error se reporta una sola vez y el análisis continúa después del lexema.

### 4.5 Generadores de analizadores léxicos
Ver [generador_lexico.md](generador_lexico.md): el generador propio del proyecto (ER → AFND → AFD → AFD mínimo → analizador por tabla) y un ejemplo con JFlex.

### 4.6 Caso de estudio
`ejemplos/errores_lexicos.ritmo` produce 7 errores léxicos y ninguno sintáctico. `proyectos/errores_lexicos_mal_formados.ritmo` produce 12, todos de lexemas mal formados (`140bpm`, `12abc`, `1#b`, `C9`...) que antes se partían en tokens válidos y el error salía como sintáctico; ahora son léxicos y, gracias al marcador `ERROR_LEXICO` que el sintáctico pone en su lugar, tampoco provocan errores sintácticos en cascada.

---

## 5. Análisis sintáctico

### 5.1 Definición y clasificación de gramáticas

Una **gramática** es una cuádrupla **G = (V, T, P, S)**:
- V, no terminales (variables)
- T, terminales (los tokens), con V ∩ T = ∅
- P, producciones de la forma α → β
- S ∈ V, símbolo inicial

Clasificación de Chomsky según la forma de las producciones (A, B ∈ V; a ∈ T; α, β, γ ∈ (V ∪ T)\*):

| Tipo | Forma de las producciones |
|---|---|
| 0, sin restricciones | α → β |
| 1, dependiente del contexto | αAβ → αγβ, con γ ≠ ε |
| 2, libre de contexto | A → γ |
| 3, regular | A → aB o A → a |

### 5.2 Gramática libre de contexto del lenguaje

La especificación muestra la gramática en **EBNF**, que es más fácil de leer porque usa `*`, `?` y paréntesis. Para analizarla formalmente se convirtió a **BNF pura** con estas transformaciones:

| EBNF | BNF equivalente |
|---|---|
| `A → X*` | `A → X A \| ε` |
| `A → X?` | `A → X \| ε` |
| `A → α β \| α γ` (mismo inicio) | **Factorización por la izquierda:** `A → α A'`, `A' → β \| γ` |
| `E → E + T \| T` (recursiva por la izquierda) | **Eliminación de recursión izquierda:** `E → T E'`, `E' → + T E' \| ε` |

Por ejemplo, `sentencia → ID '=' expresion | ID INSTRUMENTO bloqueMusical` empezaba dos veces con ID. Factorizada queda `sentencia → ID restoId` y `restoId → OP_ASIG expresion | INSTRUMENTO bloqueMusical`.

**G = (V, T, P, programa)** con:

- **V** (51 no terminales): `programa`, `sentencias`, `sentencia`, `inicializacion`, `restoId`, `tonica`, `siGlobal`, `sinoGlobal`, `restoSinoGlobal`, `bloqueMusical`, `elementos`, `elemento`, `veces`, `siMusical`, `sinoMusical`, `restoSinoMusical`, `evento`, `sonido`, `duracionOpcional`, `acorde`, `masNotas`, `llamadaOpcional`, `argumentosOpcional`, `argumentos`, `masArgumentos`, `expresion`, `disyuncion`, `restoDisyuncion`, `conjuncion`, `restoConjuncion`, `negacion`, `comparacion`, `restoComparacion`, `opComparacion`, `suma`, `restoSuma`, `opSuma`, `producto`, `restoProducto`, `opProducto`, `unario`, `primario`, `vecesBucle`, `secuenciasBucle`, `secuencia`, `listaNotas`, `masNotasLista`, `notaDeLista`, `sonidoLetra`, `notaLetra`, `masNotasLetra`
- **T** (48 terminales): `FIN`, `KW_TITULO`, `OP_ASIG`, `KW_TEMPO`, `KW_COMPAS`, `CIFRA_COMPAS`, `KW_ESCALA`, `MODO`, `TIPO_DATO`, `ID`, `INSTRUMENTO`, `TONICA`, `KW_SI`, `LLAVE_IZQ`, `LLAVE_DER`, `KW_SINO`, `DINAMICA`, `BARRA_COMPAS`, `LIGADURA`, `KW_REPETIR`, `KW_TRANSPONER`, `REPETICION`, `NOTA`, `SILENCIO`, `DURACION`, `CORCHETE_IZQ`, `CORCHETE_DER`, `COMA`, `PAR_IZQ`, `PAR_DER`, `OP_O`, `OP_Y`, `OP_NO`, `OP_IGUAL`, `OP_DIFERENTE`, `OP_MENOR`, `OP_MAYOR`, `OP_MENOR_IGUAL`, `OP_MAYOR_IGUAL`, `OP_SUMA`, `OP_RESTA`, `OP_MULT`, `OP_DIV`, `ENTERO`, `CADENA`, `BOOLEANO`, `KW_REPETICION`, `NOTA_LETRA`
- **S** = `programa`
- **P** (112 producciones). Las producciones 94 a 112 son las de `repeticion` y las listas de notas con letra; se agregaron al final para no cambiar la numeración de las demás:

| # | Producción |
|---|---|
| 1 | `programa → sentencias FIN` |
| 2 | `sentencias → sentencia sentencias` |
| 3 | `sentencias → ε` |
| 4 | `sentencia → KW_TITULO OP_ASIG expresion` |
| 5 | `sentencia → KW_TEMPO OP_ASIG expresion` |
| 6 | `sentencia → KW_COMPAS OP_ASIG CIFRA_COMPAS` |
| 7 | `sentencia → KW_ESCALA OP_ASIG tonica MODO` |
| 8 | `sentencia → TIPO_DATO ID inicializacion` |
| 9 | `sentencia → ID restoId` |
| 10 | `sentencia → siGlobal` |
| 11 | `inicializacion → OP_ASIG expresion` |
| 12 | `inicializacion → ε` |
| 13 | `restoId → OP_ASIG expresion` |
| 14 | `restoId → INSTRUMENTO bloqueMusical` |
| 15 | `tonica → TONICA` |
| 16 | `tonica → KW_SI` |
| 17 | `siGlobal → KW_SI expresion LLAVE_IZQ sentencias LLAVE_DER sinoGlobal` |
| 18 | `sinoGlobal → KW_SINO restoSinoGlobal` |
| 19 | `sinoGlobal → ε` |
| 20 | `restoSinoGlobal → siGlobal` |
| 21 | `restoSinoGlobal → LLAVE_IZQ sentencias LLAVE_DER` |
| 22 | `bloqueMusical → LLAVE_IZQ elementos LLAVE_DER` |
| 23 | `elementos → elemento elementos` |
| 24 | `elementos → ε` |
| 25 | `elemento → evento` |
| 26 | `elemento → DINAMICA` |
| 27 | `elemento → BARRA_COMPAS` |
| 28 | `elemento → LIGADURA` |
| 29 | `elemento → KW_REPETIR veces bloqueMusical` |
| 30 | `elemento → KW_TRANSPONER expresion bloqueMusical` |
| 31 | `elemento → siMusical` |
| 32 | `elemento → ID llamadaOpcional` |
| 33 | `veces → REPETICION` |
| 34 | `veces → expresion` |
| 35 | `siMusical → KW_SI expresion bloqueMusical sinoMusical` |
| 36 | `sinoMusical → KW_SINO restoSinoMusical` |
| 37 | `sinoMusical → ε` |
| 38 | `restoSinoMusical → siMusical` |
| 39 | `restoSinoMusical → bloqueMusical` |
| 40 | `evento → sonido duracionOpcional` |
| 41 | `sonido → NOTA` |
| 42 | `sonido → SILENCIO` |
| 43 | `sonido → acorde` |
| 44 | `duracionOpcional → DURACION` |
| 45 | `duracionOpcional → ε` |
| 46 | `acorde → CORCHETE_IZQ NOTA masNotas CORCHETE_DER` |
| 47 | `masNotas → COMA NOTA masNotas` |
| 48 | `masNotas → ε` |
| 49 | `llamadaOpcional → PAR_IZQ argumentosOpcional PAR_DER` |
| 50 | `llamadaOpcional → ε` |
| 51 | `argumentosOpcional → argumentos` |
| 52 | `argumentosOpcional → ε` |
| 53 | `argumentos → expresion masArgumentos` |
| 54 | `masArgumentos → COMA expresion masArgumentos` |
| 55 | `masArgumentos → ε` |
| 56 | `expresion → disyuncion` |
| 57 | `disyuncion → conjuncion restoDisyuncion` |
| 58 | `restoDisyuncion → OP_O conjuncion restoDisyuncion` |
| 59 | `restoDisyuncion → ε` |
| 60 | `conjuncion → negacion restoConjuncion` |
| 61 | `restoConjuncion → OP_Y negacion restoConjuncion` |
| 62 | `restoConjuncion → ε` |
| 63 | `negacion → OP_NO negacion` |
| 64 | `negacion → comparacion` |
| 65 | `comparacion → suma restoComparacion` |
| 66 | `restoComparacion → opComparacion suma` |
| 67 | `restoComparacion → ε` |
| 68 | `opComparacion → OP_IGUAL` |
| 69 | `opComparacion → OP_DIFERENTE` |
| 70 | `opComparacion → OP_MENOR` |
| 71 | `opComparacion → OP_MAYOR` |
| 72 | `opComparacion → OP_MENOR_IGUAL` |
| 73 | `opComparacion → OP_MAYOR_IGUAL` |
| 74 | `suma → producto restoSuma` |
| 75 | `restoSuma → opSuma producto restoSuma` |
| 76 | `restoSuma → ε` |
| 77 | `opSuma → OP_SUMA` |
| 78 | `opSuma → OP_RESTA` |
| 79 | `producto → unario restoProducto` |
| 80 | `restoProducto → opProducto unario restoProducto` |
| 81 | `restoProducto → ε` |
| 82 | `opProducto → OP_MULT` |
| 83 | `opProducto → OP_DIV` |
| 84 | `unario → opSuma unario` |
| 85 | `unario → primario` |
| 86 | `primario → ENTERO` |
| 87 | `primario → NOTA` |
| 88 | `primario → SILENCIO` |
| 89 | `primario → CADENA` |
| 90 | `primario → BOOLEANO` |
| 91 | `primario → ID llamadaOpcional` |
| 92 | `primario → PAR_IZQ expresion PAR_DER` |
| 93 | `primario → bloqueMusical` |
| 94 | `sentencia → KW_REPETICION vecesBucle LLAVE_IZQ secuenciasBucle LLAVE_DER` |
| 95 | `sentencia → secuencia` |
| 96 | `vecesBucle → REPETICION` |
| 97 | `vecesBucle → ε` |
| 98 | `secuenciasBucle → secuencia secuenciasBucle` |
| 99 | `secuenciasBucle → ε` |
| 100 | `secuencia → INSTRUMENTO OP_ASIG LLAVE_IZQ listaNotas LLAVE_DER` |
| 101 | `listaNotas → notaDeLista masNotasLista` |
| 102 | `listaNotas → ε` |
| 103 | `masNotasLista → COMA notaDeLista masNotasLista` |
| 104 | `masNotasLista → ε` |
| 105 | `notaDeLista → sonidoLetra duracionOpcional` |
| 106 | `sonidoLetra → notaLetra` |
| 107 | `sonidoLetra → SILENCIO` |
| 108 | `sonidoLetra → CORCHETE_IZQ notaLetra masNotasLetra CORCHETE_DER` |
| 109 | `notaLetra → NOTA_LETRA` |
| 110 | `notaLetra → DINAMICA` |
| 111 | `masNotasLetra → COMA notaLetra masNotasLetra` |
| 112 | `masNotasLetra → ε` |

La gramática está en el código, en `gramatica/GramaticaRitmo.java`, y el analizador sintáctico la implementa con un método por cada no terminal.

### 5.3 Árboles de derivación

Una **derivación por la izquierda** reemplaza en cada paso el no terminal que está más a la izquierda. Para el programa `tempo = 120`, cuyos tokens son `KW_TEMPO OP_ASIG ENTERO FIN`:

| Paso | Forma sentencial | Producción |
|---|---|---|
| 0 | programa | |
| 1 | sentencias FIN | 1 |
| 2 | sentencia sentencias FIN | 2 |
| 3 | KW_TEMPO OP_ASIG expresion sentencias FIN | 5 |
| 4 | KW_TEMPO OP_ASIG disyuncion sentencias FIN | 56 |
| 5 | … conjuncion restoDisyuncion sentencias FIN | 57 |
| 6 | … negacion restoConjuncion restoDisyuncion … | 60 |
| 7 | … comparacion restoConjuncion … | 64 |
| 8 | … suma restoComparacion … | 65 |
| 9 | … producto restoSuma … | 74 |
| 10 | … unario restoProducto … | 79 |
| 11 | … primario restoProducto … | 85 |
| 12 | KW_TEMPO OP_ASIG **ENTERO** restoProducto restoSuma restoComparacion restoConjuncion restoDisyuncion sentencias FIN | 86 |
| 13–17 | los cinco `resto…` se derivan en ε | 81, 76, 67, 62, 59 |
| 18 | KW_TEMPO OP_ASIG ENTERO FIN | 3 |

**Árbol de derivación** (las hojas ε se omiten en la cadena de expresión para que se lea mejor):

```mermaid
flowchart TD
    P[programa] --> SS[sentencias] & FIN([FIN])
    SS --> S[sentencia] & SS2[sentencias]
    SS2 --> E0([ε])
    S --> T([KW_TEMPO]) & A([OP_ASIG]) & EX[expresion]
    EX --> D[disyuncion] --> C[conjuncion] & RD[restoDisyuncion]
    RD --> E1([ε])
    C --> N[negacion] & RC[restoConjuncion]
    RC --> E2([ε])
    N --> CO[comparacion] --> SU[suma] & RCO[restoComparacion]
    RCO --> E3([ε])
    SU --> PR[producto] & RS[restoSuma]
    RS --> E4([ε])
    PR --> U[unario] & RP[restoProducto]
    RP --> E5([ε])
    U --> PRI[primario] --> ENT(["ENTERO (120)"])
```

Al compilar (F5), el IDE muestra los dos árboles en el panel de abajo, dibujados de arriba hacia abajo:
- Pestaña **Árbol de derivación**: el **árbol sintáctico concreto** de este tipo, que es el que define la teoría. La raíz es `programa`, cada nodo interno es un no terminal con el número de la producción que se aplicó (en azul), las hojas son los tokens con su lexema (en verde) y las ε (en gris). Leídas de izquierda a derecha, las hojas son exactamente el programa (la *frontera* que se muestra abajo). Si hay errores, en rojo aparecen los no terminales sin producción en la tabla y los tokens que faltaban. Lo construye el analizador predictivo por tabla con la misma gramática LL(1).
- Pestaña **Árbol abstracto (AST)**: el **árbol de sintaxis abstracta**, la versión compacta que arma el analizador descendente recursivo: solo conserva lo que importa (`tempo = → entero 120`) y omite los no terminales auxiliares, las ε y los tokens que solo sirven para la gramática (`=`, llaves, paréntesis).

En las dos se puede elegir el programa completo o una sentencia, acercar y alejar (Ctrl + rueda o "Ajustar"), mover el dibujo arrastrando, ver el detalle de un nodo (la producción completa o el token) pasando el ratón encima, ir a la línea con doble clic, y cambiar a una vista de lista desplegable. El mismo dibujo está en **Herramientas → Analizar con la tabla LL(1)** (F11), junto a la traza de la pila y la derivación por la izquierda paso a paso.

### 5.4 Forma normal de Chomsky

Una GLC está en **forma normal de Chomsky (FNC)** si todas sus producciones son de la forma **A → BC** (dos no terminales) o **A → a** (un terminal), y opcionalmente S → ε. Se convierte la sub-gramática de expresiones aritméticas, que es la parte con más estructura:

**Gramática original** (E = suma, T = producto, F = primario):
```
E → E + T | E - T | T
T → T * F | T / F | F
F → ( E ) | ENTERO | ID
```

**Paso 1, eliminar producciones ε.** No hay.

**Paso 2, eliminar producciones unitarias** (A → B). E → T y T → F se sustituyen por los cuerpos de T y F:
```
E → E + T | E - T | T * F | T / F | ( E ) | ENTERO | ID
T → T * F | T / F | ( E ) | ENTERO | ID
F → ( E ) | ENTERO | ID
```

**Paso 3, eliminar símbolos inútiles.** Todos generan cadenas de terminales y son alcanzables desde E, así que no se elimina ninguno.

**Paso 4, terminales en cuerpos largos.** Se crea un no terminal para cada terminal que aparece junto a otros símbolos:
```
M → +     R → -     P → *     Q → /     A → (     C → )
```

**Paso 5, cuerpos de más de dos símbolos.** Se parten en pares:
```
X1 → M T      X2 → R T      X3 → P F      X4 → Q F      X5 → E C
```

**Gramática en FNC:**
```
E  → E X1 | E X2 | T X3 | T X4 | A X5 | ENTERO | ID
T  → T X3 | T X4 | A X5 | ENTERO | ID
F  → A X5 | ENTERO | ID
X1 → M T      X2 → R T      X3 → P F      X4 → Q F      X5 → E C
M → +   R → -   P → *   Q → /   A → (   C → )
```
Todas las producciones son de la forma A → BC o A → a. La FNC sirve, por ejemplo, para el algoritmo CYK, pero no para un analizador LL(1): este necesita lo contrario (sin recursión izquierda y factorizada), que es lo que se hizo en la sección 5.2.

**Conversión automática en el IDE.** `gramatica/FormaNormalChomsky.java` hace esta misma conversión para **cualquier** gramática que se escriba en la ventana **Herramientas → Gramáticas** (F10), pestaña *Forma normal de Chomsky*, y muestra la gramática después de cada paso:

| Paso | Qué hace |
|---|---|
| 1. Nuevo símbolo inicial | Si S aparece del lado derecho, agrega S0 → S. Así S0 puede tener S0 → ε sin afectar a las demás producciones |
| 2. Eliminar producciones ε | Calcula los anulables y reemplaza cada producción por sus versiones con y sin ellos |
| 3. Eliminar producciones unitarias | A → B se reemplaza por las producciones no unitarias de todo lo que A alcanza con producciones unitarias |
| 4. Eliminar símbolos inútiles | Quita los no generadores y los no alcanzables. Si S no genera nada, L(G) = ∅ |
| 5. Terminales en cuerpos largos | a ↦ T_a, con T_a → a |
| 6. Cuerpos de más de dos símbolos | A → X1 X2 X3 ↦ A → X1 A_1, A_1 → X2 X3. Si dos producciones terminan igual, comparten el no terminal nuevo |

Al final se verifica que todas las producciones cumplan la forma. Para la gramática de `.ritmo` (112 producciones) resultan **337 producciones en FNC**.

**Algoritmo CYK.** Con la gramática en FNC, `gramatica/CYK.java` decide si una cadena w = a1 … an pertenece a L(G) llenando una tabla triangular, de abajo hacia arriba:

- V[i, 1] = { A | A → ai }
- V[i, l] = { A | A → B C, con B ∈ V[i, k] y C ∈ V[i+k, l−k], para algún 1 ≤ k < l }
- w ∈ L(G) si el símbolo inicial está en V[1, n]. Tarda O(n³ · |P|).

Ejemplo con S → a S b | ε, cuya FNC (calculada por el IDE) es `S0 → ε | T_a S0_1 | T_a T_b`, `S → T_a S0_1 | T_a T_b`, `S0_1 → S T_b`, `T_a → a`, `T_b → b`. Para w = `a a b b`:

| l \ i | 1: a | 2: a | 3: b | 4: b |
|---|---|---|---|---|
| **4** | **S0**, S | | | |
| 3 | ∅ | S0_1 | | |
| 2 | ∅ | S0, S | ∅ | |
| 1 | T_a | T_a | T_b | T_b |

S0 ∈ V[1, 4], así que `a a b b` ∈ L(G). Por ejemplo, V[2, 3] = {S0_1} porque `a b b` = (`a b`)(`b`), con S ∈ V[2, 2], T_b ∈ V[4, 1] y S0_1 → S T_b. En el IDE, la pestaña *Probar cadena* muestra esta tabla para cualquier cadena, y el botón *Tokens del archivo abierto* la llena con los tokens del programa del editor. Por ejemplo, `bosque_encantado.ritmo` tiene 221 tokens y CYK lo acepta en unos 60 ms.

**Pruebas.** Se compararon CYK sobre la FNC y la gramática original con 16 979 cadenas (generadas al azar con las 8 gramáticas de ejemplo, la mitad con tokens alterados): aceptan exactamente las mismas.

### 5.5 Diagramas de sintaxis

En estos diagramas, los rectángulos son **no terminales** y las cápsulas son **terminales** (tokens). Cada camino de izquierda a derecha es una forma válida.

**programa y sentencia**
```mermaid
flowchart LR
    a((•)) --> s[sentencia] --> a
    a --> fin([FIN])
```
```mermaid
flowchart LR
    i((•)) --> t([KW_TITULO]) --> e1(["="]) --> x1[expresion] --> f((•))
    i --> tp([KW_TEMPO]) --> e2(["="]) --> x2[expresion] --> f
    i --> c([KW_COMPAS]) --> e3(["="]) --> cf([CIFRA_COMPAS]) --> f
    i --> es([KW_ESCALA]) --> e4(["="]) --> to{{"TONICA | si"}} --> mo([MODO]) --> f
    i --> td([TIPO_DATO]) --> id1([ID]) --> f
    id1 --> e5(["="]) --> x3[expresion] --> f
    i --> id2([ID]) --> e6(["="]) --> x4[expresion] --> f
    id2 --> ins([INSTRUMENTO]) --> bm[bloqueMusical] --> f
    i --> sg[siGlobal] --> f
```

**bloqueMusical y elemento**
```mermaid
flowchart LR
    i([LLAVE_IZQ]) --> a((•)) --> el[elemento] --> a
    a --> f([LLAVE_DER])
```
```mermaid
flowchart LR
    i((•)) --> ev[evento] --> f((•))
    i --> d([DINAMICA]) --> f
    i --> b(["| (BARRA_COMPAS)"]) --> f
    i --> l(["~ (LIGADURA)"]) --> f
    i --> r([KW_REPETIR]) --> rep([REPETICION]) --> bm1[bloqueMusical] --> f
    r --> ex1[expresion] --> bm1
    i --> tr([KW_TRANSPONER]) --> ex2[expresion] --> bm2[bloqueMusical] --> f
    i --> si[siMusical] --> f
    i --> id([ID]) --> f
    id --> pi(["("]) --> args[argumentos] --> pd([")"]) --> f
    pi --> pd
```

**evento y acorde**
```mermaid
flowchart LR
    i((•)) --> n([NOTA]) --> j((•))
    i --> s([SILENCIO]) --> j
    i --> ci(["["]) --> n2([NOTA]) --> k((•)) --> cd(["]"]) --> j
    k --> co([","]) --> n2
    j --> du([DURACION]) --> f((•))
    j --> f
```

**si (global y musical)**
```mermaid
flowchart LR
    si([KW_SI]) --> ex[expresion] --> b1["{ sentencias } / bloqueMusical"] --> f((•))
    b1 --> sino([KW_SINO]) --> si
    sino --> b2["{ sentencias } / bloqueMusical"] --> f
```

**expresión** (cada nivel tiene la misma forma: operando, y luego operador y operando cero o más veces)
```mermaid
flowchart LR
    i((•)) --> c1[conjuncion] --> j((•)) --> f((•))
    j --> o([OP_O]) --> c1
```
```mermaid
flowchart LR
    i((•)) --> p1[producto] --> j((•)) --> f((•))
    j --> op(["+ | -"]) --> p1
```

**primario**
```mermaid
flowchart LR
    i((•)) --> e([ENTERO]) --> f((•))
    i --> n([NOTA]) --> f
    i --> s([SILENCIO]) --> f
    i --> c([CADENA]) --> f
    i --> b([BOOLEANO]) --> f
    i --> id([ID]) --> f
    id --> pi(["("]) --> args[argumentos] --> pd([")"]) --> f
    pi --> pd
    i --> pa(["("]) --> ex[expresion] --> pc([")"]) --> f
    i --> bm[bloqueMusical] --> f
```

### 5.6 Eliminación de la ambigüedad

Una gramática es **ambigua** si alguna cadena tiene **dos árboles de derivación distintos**. Por ejemplo, esta gramática de expresiones es ambigua:
```
E → E + E | E * E | ( E ) | ENTERO
```
`1 + 2 * 3` tiene dos árboles, y cada uno da un resultado distinto:

```mermaid
flowchart TD
    subgraph A ["Árbol 1: 1 + (2 * 3) = 7 ✔"]
        a1[E] --> a2[E] & a3(["+"]) & a4[E]
        a2 --> a5([1])
        a4 --> a6[E] & a7(["*"]) & a8[E]
        a6 --> a9([2])
        a8 --> a10([3])
    end
    subgraph B ["Árbol 2: (1 + 2) * 3 = 9 ✘"]
        b1[E] --> b2[E] & b3(["*"]) & b4[E]
        b2 --> b5[E] & b6(["+"]) & b7[E]
        b5 --> b8([1])
        b7 --> b9([2])
        b4 --> b10([3])
    end
```

**Cómo se eliminó** en `.ritmo`:

1. **Precedencia por niveles.** Hay un no terminal por nivel de precedencia, de menor a mayor: `disyuncion` (o), `conjuncion` (y), `negacion` (no), `comparacion`, `suma` (+ −), `producto` (\* /), `unario` y `primario`. Un nivel solo puede contener operadores del nivel siguiente, así que `*` siempre queda más abajo en el árbol que `+`, y solo existe el árbol 1.
2. **Asociatividad por la izquierda.** `suma → producto restoSuma`, con `restoSuma → opSuma producto restoSuma | ε`. El analizador construye el árbol hacia la izquierda: `8 - 2 - 1` = `(8 - 2) - 1`.
3. **Comparaciones no asociativas.** `restoComparacion → opComparacion suma | ε` permite **una** sola comparación: `a < b < c` es un error.
4. **"Else colgante".** En `si a si b X sino Y`, ¿el `sino` es del primer `si` o del segundo? En `.ritmo` los bloques llevan llaves `{ }` obligatorias, así que no hay ambigüedad: `si a { si b { X } sino { Y } }` es distinto de `si a { si b { X } } sino { Y }`.
5. **Ambigüedades léxicas** (resueltas con las reglas de desempate de la especificación): `si` es palabra reservada y también nota; un dígito solo es NOTA, y dentro de una expresión el sintáctico lo toma como número (`primario → NOTA`).
6. **`f`: forte o la nota F.** `f` sola es la dinámica *forte* (palabra reservada, gana a NOTA_LETRA por aparecer antes en la especificación). En una lista de notas, la gramática acepta `notaLetra → NOTA_LETRA | DINAMICA`, así que `piano = {f, g, a}` funciona. (Revisar que esa dinámica sea justo `f` y no `mf` le tocaba al analizador semántico, que se retiró.) `F`, `f#` y `fb` siempre son NOTA_LETRA.

**Cómo saber si una gramática es ambigua.** No existe un algoritmo que lo decida para cualquier GLC: es un problema **indecidible**. Pero hay herramientas que sirven en la práctica, y la ventana **Herramientas → Gramáticas** (F10) las aplica a cualquier gramática que se escriba en ella (`gramatica/Ambiguedad.java`):

| Herramienta | Qué dice | Pestaña |
|---|---|---|
| **Prueba LL(1)** | Si la matriz predictiva no tiene conflictos, la gramática **no es ambigua** (toda gramática LL(1) es no ambigua). Si los tiene, muestra las causas: recursión por la izquierda o falta de factorizar. Ojo: no ser LL(1) **no** implica ser ambigua | Ambigüedad, Matriz predictiva |
| **Búsqueda de una cadena ambigua** | Recorre las derivaciones por la izquierda de las cadenas cortas (hasta 8 símbolos). Si llega a la misma forma sentencial por dos caminos, encontró una cadena con dos derivaciones: la gramática **es ambigua**, y muestra las dos derivaciones. Si no encuentra ninguna, no demuestra nada | Ambigüedad |
| **Contar árboles** | Para una cadena concreta, cuenta sus árboles de derivación con la gramática original y dibuja dos de ellos. Si hay un ciclo A ⇒+ A (por ejemplo S → S S con S → ε), reporta **infinitos** árboles | Probar cadena |

La ventana trae ejemplos para comparar:

| Ejemplo | ¿LL(1)? | ¿Ambigua? | Cadena ambigua |
|---|---|---|---|
| E → E + E \| E * E \| ( E ) \| id | No | **Sí** | `id + id * id`: 2 árboles. La búsqueda encuentra `id + id + id` |
| Expresiones con precedencia (E → E + T \| T, …) | No (recursión izquierda) | No | — (1 árbol) |
| Expresiones factorizadas (E → T E', …) | Sí | No | — |
| si-sino colgante (S → si c S \| si c S sino S \| a) | No | **Sí** | `si c si c a sino a`: 2 árboles |
| si-sino con llaves (como `.ritmo`) | Sí | No | — |
| S → S S \| ( S ) \| ε | No | **Sí** | ε y `( ) ( )`: infinitos árboles |
| Lenguaje `.ritmo` | **Sí** | **No** | — |

La segunda y la tercera fila muestran que **no ser LL(1) y ser ambigua son cosas distintas**: las dos gramáticas de expresiones con precedencia generan el mismo lenguaje sin ambigüedad, pero solo la factorizada es LL(1).

En las pruebas, ninguna de las 5 183 cadenas generadas al azar con las gramáticas no ambiguas tuvo más de un árbol.

### 5.7 Tipos de analizadores sintácticos

| Tipo | Cómo construye el árbol | Ejemplos |
|---|---|---|
| **Descendente** (top-down) | Desde la raíz hacia las hojas, con derivación por la izquierda | Descendente recursivo, LL(1) por tabla, LL(k), LL(\*) (ANTLR) |
| **Ascendente** (bottom-up) | Desde las hojas hacia la raíz, con derivación por la derecha en reversa (desplazar y reducir) | LR(0), SLR(1), LALR(1) (Yacc, Bison, CUP), LR(1) |

**CompilaPapu usa un analizador descendente recursivo predictivo LL(1)**: lee de izquierda a derecha (L), construye una derivación por la izquierda (L) y decide con 1 token de anticipación. Cada no terminal es un método, y la pila del autómata de pila es la pila de llamadas de Java.

### 5.8 Matriz predictiva: cálculo de FIRST y FOLLOW

**FIRST(α)** es el conjunto de terminales con los que puede empezar algo derivado de α, e incluye ε si α ⇒\* ε:
1. Si a es terminal, FIRST(a) = {a}.
2. Si X → Y₁Y₂…Yₖ, se agrega FIRST(Y₁) − {ε}. Si Y₁ ⇒\* ε, también FIRST(Y₂) − {ε}, y así sucesivamente. Si todos los Yᵢ ⇒\* ε, se agrega ε.

**FOLLOW(A)** es el conjunto de terminales que pueden aparecer justo después de A:
1. $ ∈ FOLLOW(S).
2. Si B → αAβ, entonces FIRST(β) − {ε} ⊆ FOLLOW(A).
3. Si B → αA, o B → αAβ con β ⇒\* ε, entonces FOLLOW(B) ⊆ FOLLOW(A).

Ambos se calculan repitiendo las reglas hasta que ningún conjunto cambie (`gramatica/AnalisisLL1.java`):

| No terminal | FIRST | FOLLOW |
|---|---|---|
| `programa` | FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO | $ |
| `sentencias` | ε, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO | FIN, LLAVE_DER |
| `sentencia` | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `inicializacion` | OP_ASIG, ε | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `restoId` | OP_ASIG, INSTRUMENTO | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `tonica` | TONICA, KW_SI | MODO |
| `siGlobal` | KW_SI | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `sinoGlobal` | KW_SINO, ε | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `restoSinoGlobal` | KW_SI, LLAVE_IZQ | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `bloqueMusical` | LLAVE_IZQ | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER, KW_SINO, OP_MULT, OP_DIV, OP_SUMA, OP_RESTA, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, LLAVE_IZQ, COMA, PAR_DER |
| `elementos` | ε, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ | LLAVE_DER |
| `elemento` | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `veces` | REPETICION, OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | LLAVE_IZQ |
| `siMusical` | KW_SI | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `sinoMusical` | KW_SINO, ε | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `restoSinoMusical` | KW_SI, LLAVE_IZQ | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `evento` | NOTA, SILENCIO, CORCHETE_IZQ | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `sonido` | NOTA, SILENCIO, CORCHETE_IZQ | DURACION, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `duracionOpcional` | DURACION, ε | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER, COMA |
| `acorde` | CORCHETE_IZQ | DURACION, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER |
| `masNotas` | COMA, ε | CORCHETE_DER |
| `llamadaOpcional` | PAR_IZQ, ε | DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, ID, KW_SI, NOTA, SILENCIO, CORCHETE_IZQ, LLAVE_DER, OP_MULT, OP_DIV, OP_SUMA, OP_RESTA, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, KW_REPETICION, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER |
| `argumentosOpcional` | ε, OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | PAR_DER |
| `argumentos` | OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | PAR_DER |
| `masArgumentos` | COMA, ε | PAR_DER |
| `expresion` | OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `disyuncion` | OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `restoDisyuncion` | OP_O, ε | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `conjuncion` | OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `restoConjuncion` | OP_Y, ε | OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `negacion` | OP_NO, OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `comparacion` | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `restoComparacion` | ε, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL | OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `opComparacion` | OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ |
| `suma` | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `restoSuma` | ε, OP_SUMA, OP_RESTA | OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `opSuma` | OP_SUMA, OP_RESTA | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ |
| `producto` | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_SUMA, OP_RESTA, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `restoProducto` | ε, OP_MULT, OP_DIV | OP_SUMA, OP_RESTA, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `opProducto` | OP_MULT, OP_DIV | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ |
| `unario` | OP_SUMA, OP_RESTA, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_MULT, OP_DIV, OP_SUMA, OP_RESTA, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `primario` | ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO, ID, PAR_IZQ, LLAVE_IZQ | OP_MULT, OP_DIV, OP_SUMA, OP_RESTA, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_Y, OP_O, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_IZQ, COMA, PAR_DER, LLAVE_DER |
| `vecesBucle` | REPETICION, ε | LLAVE_IZQ |
| `secuenciasBucle` | ε, INSTRUMENTO | LLAVE_DER |
| `secuencia` | INSTRUMENTO | KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_REPETICION, KW_SI, INSTRUMENTO, FIN, LLAVE_DER |
| `listaNotas` | ε, SILENCIO, CORCHETE_IZQ, NOTA_LETRA, DINAMICA | LLAVE_DER |
| `masNotasLista` | COMA, ε | LLAVE_DER |
| `notaDeLista` | SILENCIO, CORCHETE_IZQ, NOTA_LETRA, DINAMICA | COMA, LLAVE_DER |
| `sonidoLetra` | SILENCIO, CORCHETE_IZQ, NOTA_LETRA, DINAMICA | DURACION, COMA, LLAVE_DER |
| `notaLetra` | NOTA_LETRA, DINAMICA | DURACION, COMA, LLAVE_DER, CORCHETE_DER |
| `masNotasLetra` | COMA, ε | CORCHETE_DER |

**Construcción de la matriz M[A, a].** Para cada producción A → α:
- para cada terminal a ∈ FIRST(α): M[A, a] = A → α
- si ε ∈ FIRST(α): para cada b ∈ FOLLOW(A), M[A, b] = A → α

Una celda vacía es un error sintáctico. **La gramática es LL(1) si ninguna celda tiene dos producciones.** Resultado: **421 celdas ocupadas y 0 conflictos, así que la gramática es LL(1).**

La matriz completa (51 filas × 49 columnas) está en el IDE (F10). Aquí va en forma compacta: para cada no terminal, qué producción se usa con cada token de entrada.

| No terminal | Entradas de la matriz M[A, a] = producción |
|---|---|
| `programa` | **1** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, KW_REPETICION |
| `sentencias` | **3** ← FIN, LLAVE_DER<br>**2** ← KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, KW_REPETICION |
| `sentencia` | **4** ← KW_TITULO<br>**5** ← KW_TEMPO<br>**6** ← KW_COMPAS<br>**7** ← KW_ESCALA<br>**8** ← TIPO_DATO<br>**9** ← ID<br>**95** ← INSTRUMENTO<br>**10** ← KW_SI<br>**94** ← KW_REPETICION |
| `inicializacion` | **12** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_DER, KW_REPETICION<br>**11** ← OP_ASIG |
| `restoId` | **13** ← OP_ASIG<br>**14** ← INSTRUMENTO |
| `tonica` | **15** ← TONICA<br>**16** ← KW_SI |
| `siGlobal` | **17** ← KW_SI |
| `sinoGlobal` | **19** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_DER, KW_REPETICION<br>**18** ← KW_SINO |
| `restoSinoGlobal` | **20** ← KW_SI<br>**21** ← LLAVE_IZQ |
| `bloqueMusical` | **22** ← LLAVE_IZQ |
| `elementos` | **23** ← ID, KW_SI, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, NOTA, SILENCIO, CORCHETE_IZQ<br>**24** ← LLAVE_DER |
| `elemento` | **32** ← ID<br>**31** ← KW_SI<br>**26** ← DINAMICA<br>**27** ← BARRA_COMPAS<br>**28** ← LIGADURA<br>**29** ← KW_REPETIR<br>**30** ← KW_TRANSPONER<br>**25** ← NOTA, SILENCIO, CORCHETE_IZQ |
| `veces` | **34** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO<br>**33** ← REPETICION |
| `siMusical` | **35** ← KW_SI |
| `sinoMusical` | **37** ← ID, KW_SI, LLAVE_DER, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, NOTA, SILENCIO, CORCHETE_IZQ<br>**36** ← KW_SINO |
| `restoSinoMusical` | **38** ← KW_SI<br>**39** ← LLAVE_IZQ |
| `evento` | **40** ← NOTA, SILENCIO, CORCHETE_IZQ |
| `sonido` | **41** ← NOTA<br>**42** ← SILENCIO<br>**43** ← CORCHETE_IZQ |
| `duracionOpcional` | **45** ← ID, KW_SI, LLAVE_DER, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, NOTA, SILENCIO, CORCHETE_IZQ, COMA<br>**44** ← DURACION |
| `acorde` | **46** ← CORCHETE_IZQ |
| `masNotas` | **48** ← CORCHETE_DER<br>**47** ← COMA |
| `llamadaOpcional` | **50** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_IZQ, LLAVE_DER, DINAMICA, BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, NOTA, SILENCIO, CORCHETE_IZQ, COMA, PAR_DER, OP_O, OP_Y, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_SUMA, OP_RESTA, OP_MULT, OP_DIV, KW_REPETICION<br>**49** ← PAR_IZQ |
| `argumentosOpcional` | **51** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO<br>**52** ← PAR_DER |
| `argumentos` | **53** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `masArgumentos` | **54** ← COMA<br>**55** ← PAR_DER |
| `expresion` | **56** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `disyuncion` | **57** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `restoDisyuncion` | **59** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_IZQ, LLAVE_DER, COMA, PAR_DER, KW_REPETICION<br>**58** ← OP_O |
| `conjuncion` | **60** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `restoConjuncion` | **62** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_IZQ, LLAVE_DER, COMA, PAR_DER, OP_O, KW_REPETICION<br>**61** ← OP_Y |
| `negacion` | **64** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO<br>**63** ← OP_NO |
| `comparacion` | **65** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `restoComparacion` | **67** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_IZQ, LLAVE_DER, COMA, PAR_DER, OP_O, OP_Y, KW_REPETICION<br>**66** ← OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL |
| `opComparacion` | **68** ← OP_IGUAL<br>**69** ← OP_DIFERENTE<br>**70** ← OP_MENOR<br>**71** ← OP_MAYOR<br>**72** ← OP_MENOR_IGUAL<br>**73** ← OP_MAYOR_IGUAL |
| `suma` | **74** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `restoSuma` | **76** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_IZQ, LLAVE_DER, COMA, PAR_DER, OP_O, OP_Y, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, KW_REPETICION<br>**75** ← OP_SUMA, OP_RESTA |
| `opSuma` | **77** ← OP_SUMA<br>**78** ← OP_RESTA |
| `producto` | **79** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, OP_SUMA, OP_RESTA, ENTERO, CADENA, BOOLEANO |
| `restoProducto` | **81** ← FIN, KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, INSTRUMENTO, KW_SI, LLAVE_IZQ, LLAVE_DER, COMA, PAR_DER, OP_O, OP_Y, OP_IGUAL, OP_DIFERENTE, OP_MENOR, OP_MAYOR, OP_MENOR_IGUAL, OP_MAYOR_IGUAL, OP_SUMA, OP_RESTA, KW_REPETICION<br>**80** ← OP_MULT, OP_DIV |
| `opProducto` | **82** ← OP_MULT<br>**83** ← OP_DIV |
| `unario` | **85** ← ID, LLAVE_IZQ, NOTA, SILENCIO, PAR_IZQ, ENTERO, CADENA, BOOLEANO<br>**84** ← OP_SUMA, OP_RESTA |
| `primario` | **91** ← ID<br>**93** ← LLAVE_IZQ<br>**87** ← NOTA<br>**88** ← SILENCIO<br>**92** ← PAR_IZQ<br>**86** ← ENTERO<br>**89** ← CADENA<br>**90** ← BOOLEANO |
| `vecesBucle` | **97** ← LLAVE_IZQ<br>**96** ← REPETICION |
| `secuenciasBucle` | **98** ← INSTRUMENTO<br>**99** ← LLAVE_DER |
| `secuencia` | **100** ← INSTRUMENTO |
| `listaNotas` | **102** ← LLAVE_DER<br>**101** ← DINAMICA, SILENCIO, CORCHETE_IZQ, NOTA_LETRA |
| `masNotasLista` | **104** ← LLAVE_DER<br>**103** ← COMA |
| `notaDeLista` | **105** ← DINAMICA, SILENCIO, CORCHETE_IZQ, NOTA_LETRA |
| `sonidoLetra` | **106** ← DINAMICA, NOTA_LETRA<br>**107** ← SILENCIO<br>**108** ← CORCHETE_IZQ |
| `notaLetra` | **110** ← DINAMICA<br>**109** ← NOTA_LETRA |
| `masNotasLetra` | **112** ← CORCHETE_DER<br>**111** ← COMA |

**Ejemplo de análisis con la matriz** (la pila se escribe con el tope a la izquierda) para `tempo = 120`:

| Pila | Entrada | Acción |
|---|---|---|
| programa $ | KW_TEMPO OP_ASIG ENTERO FIN $ | M[programa, KW_TEMPO] = 1 |
| sentencias FIN $ | KW_TEMPO … | M[sentencias, KW_TEMPO] = 2 |
| sentencia sentencias FIN $ | KW_TEMPO … | M[sentencia, KW_TEMPO] = 5 |
| KW_TEMPO OP_ASIG expresion sentencias FIN $ | KW_TEMPO … | coincide, avanzar |
| OP_ASIG expresion … | OP_ASIG ENTERO FIN $ | coincide, avanzar |
| expresion sentencias FIN $ | ENTERO FIN $ | 56, luego 57, 60, 64, 65, 74, 79, 85 y 86 |
| ENTERO restoProducto restoSuma restoComparacion restoConjuncion restoDisyuncion sentencias FIN $ | ENTERO FIN $ | coincide, avanzar |
| restoProducto … sentencias FIN $ | FIN $ | M[restoProducto, FIN] = 81 (ε), luego 76, 67, 62 y 59 |
| sentencias FIN $ | FIN $ | M[sentencias, FIN] = 3 (ε) |
| FIN $ | FIN $ | coincide, avanzar |
| $ | $ | **aceptar** |

**Analizador predictivo por tabla en el IDE.** `gramatica/AnalizadorPredictivo.java` hace exactamente este algoritmo con una pila explícita y la matriz que calcula `AnalisisLL1`: si el tope es un terminal, lo compara con la entrada; si es un no terminal X, consulta M[X, a] y reemplaza X por el lado derecho de la producción. La ventana **Herramientas → Analizar con la tabla LL(1)** (F11) muestra la traza completa *pila | entrada | acción* del archivo abierto (23 pasos para `tempo = 120`, iguales a la tabla de arriba), el árbol de derivación y la derivación por la izquierda.

Si M[X, a] está vacía, se recupera en **modo pánico con FOLLOW como conjunto de sincronización**: si a ∈ FOLLOW(X) se saca X de la pila (se supone que X derivaba algo vacío); si no, se descarta el token a. Si el terminal del tope no coincide, se saca de la pila como "faltante". Los pasos de error se marcan en rojo en la traza.

El compilador sigue usando el analizador **descendente recursivo** (botón Compilar, F5), porque da mensajes más claros (*"falta '}'"* en lugar de *"M[elementos, ID] está vacía"*). La ventana F11 compara ambos: en los ejemplos del proyecto, y en 20 000 programas con tokens borrados, duplicados o cambiados al azar, aceptan y rechazan los mismos programas. Solo difirieron 8 casos, en los que el recursivo además verifica algo que la gramática no expresa: que una nota se use solo dentro de una frase o una pista.

**Única excepción en el código.** Cuando dentro de una pista aparece `nombre INSTRUMENTO` o `nombre =`, el analizador mira un token más (`pareceSentenciaGlobal`) para avisar *"falta '}'"* en vez de dar un error confuso. Esto solo se usa para mejorar el mensaje de error, no para elegir la producción, así que el análisis sigue siendo LL(1).

### 5.9 Manejo de errores

| Estrategia | Descripción | ¿Se usa? |
|---|---|---|
| Modo pánico | Al encontrar un error, se descartan tokens hasta un **token de sincronización** y se continúa | ✔ |
| Nivel de frase | Se corrige localmente (insertar o borrar un token) y se continúa | ✔ (casos puntuales) |
| Producciones de error | Se agregan a la gramática producciones que reconocen errores comunes | ✔ (casos puntuales) |
| Corrección global | Se busca el programa válido más parecido | ✘ (muy costoso) |

En CompilaPapu:
- **Modo pánico** con dos conjuntos de sincronización: el inicio de una sentencia (`titulo`, `tempo`, `compas`, `escala`, tipo de dato, ID, `si`) y el inicio de un elemento musical. Así se reportan **varios errores** en una sola compilación.
- **Nivel de frase:** dentro de un acorde, un silencio `[1, 0, 5]`, una coma que falta o que sobra se reportan y se corrigen sin abandonar el acorde; un token de más antes de `{` (`piano piano {`) se reporta y se borra; una `{` que falta se reporta y se inserta; si después de una sentencia sobra algo en la misma línea, se reporta una vez y se salta el resto de la línea.
- **Producciones de error:** `repetir { … }`, `transponer { … }` y `si { … }` sin valor se reconocen, se reporta *"falta el número de repeticiones"* (o la cantidad, o la condición) y se sigue analizando el bloque. Igual con los errores más comunes al escribir una pista o una lista: el instrumento mal escrito o que falta (`melodia cuadrad { … }`, `ruid = {C, D}`), la pista sin nombre (`cuadrada { … }`), `repeticion` mal escrita, y la música que quedó fuera de una pista porque sobra una `}`. Cada uno da **un solo** error y se sigue analizando lo de adentro.
- **Bloques completos:** al recuperarse, un bloque `{ … }` o un `( … )` suelto se salta entero, para que su `}` no cierre la pista antes de tiempo.
- **Posición del error:** si falta un token al final de una línea, el error se marca justo después del token anterior, que es donde iba lo que falta, y no en la línea siguiente.
- **Sin errores en cascada:** si el analizador léxico ya reportó un error entre el token anterior y el actual, el error sintáctico que provoca no se reporta.
- Los mensajes dicen **qué se esperaba y qué se encontró**, y en el editor el error se subraya en rojo.

### 5.10 Generadores de analizadores sintácticos

| Generador | Tipo | Entrada | Lenguaje de salida |
|---|---|---|---|
| Yacc / Bison | LALR(1) ascendente | Gramática BNF + acciones | C / C++ |
| CUP | LALR(1) ascendente | Gramática BNF + acciones | Java (se usa con JFlex) |
| JavaCC | LL(k) descendente | Gramática EBNF + acciones | Java |
| ANTLR | LL(\*) descendente | Gramática EBNF | Java, C#, Python, … |

El analizador sintáctico de CompilaPapu está **escrito a mano**, que es lo recomendable cuando se quieren mensajes de error muy claros. Pero la parte de **análisis** que haría un generador LL(1) (calcular FIRST, FOLLOW y la matriz, y detectar conflictos) la hace `gramatica/AnalisisLL1.java` de forma automática a partir de `GramaticaRitmo.TEXTO`. Si alguien modifica la gramática y la vuelve ambigua o no LL(1), la ventana F10 muestra el conflicto.

---

## 6. Máquinas de Turing

> **En el IDE:** *Herramientas → Simulador de Máquinas de Turing (F8)*. Ahí se elige o se escribe una máquina, se pone la entrada en la cinta y se ejecuta paso a paso o de corrido. Muestra la cinta, el cabezal, la transición aplicada y las descripciones instantáneas. Implementación: paquete `turing/`.

### 6.1 Definición formal

Una **Máquina de Turing (MT)** determinista de una cinta es una séptupla **M = (Q, Σ, Γ, δ, q₀, □, F)**:

| Componente | Significado |
|---|---|
| Q | Conjunto finito de estados |
| Σ | Alfabeto de entrada (□ ∉ Σ) |
| Γ | Alfabeto de la cinta, con Σ ⊂ Γ y □ ∈ Γ |
| δ : Q × Γ → Q × Γ × {L, R, S} | Función de transición (parcial). δ(q, a) = (p, b, D): en el estado q leyendo a, escribe b, mueve el cabezal (L izquierda, R derecha, S no se mueve) y pasa al estado p |
| q₀ ∈ Q | Estado inicial |
| □ ∈ Γ | Símbolo blanco: lo que hay en todas las celdas que no tienen la entrada |
| F ⊆ Q | Estados de aceptación |

La cinta es infinita en ambas direcciones. Al inicio contiene la entrada w, con el cabezal sobre su primer símbolo y la máquina en q₀.

**Descripción instantánea (configuración):** se escribe **α q β**. La cinta contiene αβ, la máquina está en el estado q y el cabezal lee el primer símbolo de β. Un paso de cómputo se escribe **α q β ⊢ α′ q′ β′**.

**Aceptación:** M acepta w si, partiendo de q₀ w, llega a un estado de F. Si se detiene en un estado que no es final (porque δ no está definida para el estado y el símbolo actuales), rechaza. También puede **no detenerse nunca**. El simulador corta a los 100 000 pasos para no colgarse.

**Ejemplo: L = {aⁿbⁿ | n ≥ 1}**

| δ | a | b | X | Y | □ |
|---|---|---|---|---|---|
| **q0** | (q1, X, R) | | | (q3, Y, R) | |
| **q1** | (q1, a, R) | (q2, Y, L) | | (q1, Y, R) | |
| **q2** | (q2, a, L) | | (q0, X, R) | (q2, Y, L) | |
| **q3** | | | | (q3, Y, R) | (qa, □, S) |

Q = {q0, q1, q2, q3, qa}, Σ = {a, b}, Γ = {a, b, X, Y, □}, F = {qa}. En cada vuelta la máquina marca una `a` con X y la `b` que le corresponde con Y.

Cómputo con `ab` (tal como lo muestra el simulador):
```
    [q0] a b
 ⊢  X [q1] b        δ(q0, a) = (q1, X, R)
 ⊢  [q2] X Y        δ(q1, b) = (q2, Y, L)
 ⊢  X [q0] Y        δ(q2, X) = (q0, X, R)
 ⊢  X Y [q3] □      δ(q0, Y) = (q3, Y, R)
 ⊢  X Y [qa] □      δ(q3, □) = (qa, □, S)      → ACEPTADA
```

### 6.2 Construcción modular de una MT

Las MT complejas se construyen uniendo **módulos** pequeños, como subrutinas: cada módulo hace una tarea simple y, al terminar, pasa el control al siguiente módulo a través de un estado. Por ejemplo, la máquina que verifica que las **llaves `{ }` de un programa `.ritmo` estén balanceadas** se forma con cuatro módulos:

```mermaid
flowchart LR
    ini([inicio]) --> q0
    q0(("q0<br>buscar la primera }")) -->|"} → X, L"| q1(("q1<br>buscar su {"))
    q0 -->|"{ → {, R<br>X → X, R"| q0
    q1 -->|"X → X, L"| q1
    q1 -->|"{ → X, L"| q3(("q3<br>regresar al inicio"))
    q3 -->|"{ → {, L<br>X → X, L"| q3
    q3 -->|"□ → □, R"| q0
    q0 -->|"□ → □, L"| q2(("q2<br>¿sobró alguna {?"))
    q2 -->|"X → X, L"| q2
    q2 -->|"□ → □, S"| qa((("qa")))
```

| Módulo | Tarea | Termina en |
|---|---|---|
| q0, *buscar* | Avanza a la derecha hasta la primera `}` sin marcar y la marca con X | q1, o q2 si llegó al final |
| q1, *emparejar* | Regresa a la izquierda hasta la `{` más cercana sin marcar y la marca | q3. Si no hay `{`, rechaza: una `}` sin pareja |
| q3, *rebobinar* | Regresa al inicio de la cinta | q0 |
| q2, *verificar* | Revisa que no quede ninguna `{` sin marcar | qa (acepta). Si queda una `{`, rechaza |

Los mismos módulos (buscar, marcar, rebobinar, verificar) aparecen en aⁿbⁿ y aⁿbⁿcⁿ. La máquina *sumar 1 en binario* se forma con dos: *ir al final* (q0) y *sumar con acarreo* (q1).

**Relación con el compilador:** el botón *Llaves del archivo abierto* toma las `{` y `}` del programa del editor, usando los tokens LLAVE_IZQ y LLAVE_DER del analizador léxico (así no cuentan las llaves dentro de cadenas o comentarios), y las pone en la cinta. Es la misma verificación que hace el analizador sintáctico con su pila, hecha con una MT.

### 6.3 Lenguajes aceptados por la MT

- El conjunto de cadenas que acepta M es L(M). Los lenguajes que acepta alguna MT son los **recursivamente enumerables** (tipo 0 de Chomsky).
- Si M **siempre se detiene** (acepta o rechaza, para cualquier entrada), L(M) es **recursivo** o *decidible*. Las cuatro máquinas de ejemplo son de este tipo.
- Hay lenguajes recursivamente enumerables que no son recursivos (el *problema de la parada*), y lenguajes que ninguna MT acepta.
- La MT es más poderosa que los autómatas anteriores:

| Lenguaje | ¿AF? | ¿Autómata de pila? | ¿MT? | Ejemplo en el simulador |
|---|---|---|---|---|
| Llaves balanceadas | ✘ | ✔ | ✔ | *Llaves { } balanceadas* |
| aⁿbⁿ | ✘ | ✔ | ✔ | *aⁿbⁿ* |
| aⁿbⁿcⁿ | ✘ | ✘ | ✔ | *aⁿbⁿcⁿ* |

- Además de **reconocer** (aceptar o rechazar), una MT puede **calcular**: el ejemplo *sumar 1 a un número binario* deja el resultado en la cinta (`1011` → `1100`).

**Verificación:** las cuatro máquinas de ejemplo se probaron con todas las cadenas de su alfabeto de hasta 12 símbolos (hasta 9 en aⁿbⁿcⁿ), 54 097 cadenas en total, comparando con la respuesta correcta. No hubo ninguna falla.

**Formato para escribir una máquina en el simulador:**
```
# comentario
inicial: q0
finales: qa
entrada: a b                  # Σ (opcional; si se pone, la entrada se valida)
q0, a -> q1, X, R             # δ(q0, a) = (q1, X, R)
q3, blanco -> qa, blanco, S   # el blanco se escribe "blanco" o □
```
La máquina debe ser **determinista**: el simulador marca un error si hay dos transiciones para el mismo (estado, símbolo).

---

## 7. Dónde está cada tema

| Tema del temario | Dónde está |
|---|---|
| 1.1–1.3 Alfabeto, cadenas, lenguajes | §1 de este documento |
| 1.4–1.5 Traductor y fases | §1.4–1.5, paquetes `lexico`, `sintactico`, `semantico` |
| 2 Expresiones regulares | `especificacion.md` §3, §2 de este documento, IDE F9 |
| 3.1 AF, definición | §3.1 |
| 3.2 AFND → AFD | `generador/AFD.porSubconjuntos`, §3.2, IDE F9 pestaña 3 |
| 3.3 ER → AFND | `generador/AFND` (Thompson), §3.3, IDE F9 pestaña 2 |
| 3.4 Minimización | `generador/AFD.minimizar`, §3.4, IDE F9 pestaña 4 |
| 3.5 Aplicaciones | §3.5, AFD de todos los tokens |
| 4.1–4.4 Análisis léxico, tabla de tokens, errores | `lexico/*`, pestañas Tokens (con códigos de token) y Errores del IDE |
| 4.5 Generadores léxicos | `generador/*`, [generador_lexico.md](generador_lexico.md) |
| 5.1–5.2 Gramáticas, GLC | §5.1–5.2, `gramatica/GramaticaRitmo` |
| 5.3 Árboles de derivación | §5.3; pestañas Árbol de derivación y Árbol abstracto (AST); IDE F11 (traza, árbol de derivación y derivación por la izquierda) |
| 5.4 Forma normal de Chomsky | §5.4, `gramatica/FormaNormalChomsky` y `gramatica/CYK`, IDE F10 (pestañas Forma normal de Chomsky y Probar cadena) |
| 5.5 Diagramas de sintaxis | §5.5 |
| 5.6 Ambigüedad | §5.6, `gramatica/Ambiguedad`, IDE F10 (pestañas Ambigüedad y Probar cadena) |
| 5.7 Tipos de analizadores | §5.7 |
| 5.8 FIRST, FOLLOW, matriz predictiva | `gramatica/AnalisisLL1`, `gramatica/AnalizadorPredictivo`, §5.8, IDE F10 (matriz de cualquier gramática) y F11 (traza pila/entrada/acción) |
| 5.9 Manejo de errores | `sintactico/AnalizadorSintactico`, §5.9 |
| 5.10 Generadores sintácticos | §5.10 |
| 6.1 Definición formal de una MT | `turing/MaquinaTuring`, §6.1, IDE F8 |
| 6.2 Construcción modular | §6.2 (máquina de llaves balanceadas) |
| 6.3 Lenguajes aceptados | §6.3, `turing/Simulador`, ejemplos aⁿbⁿ, aⁿbⁿcⁿ y sumar 1 en binario |
