package com.compilapapu.semantico;

/**
 * Lo que se sabe en tiempo de compilación de un fragmento musical.
 * Las duraciones se miden en "unidades": 1 unidad = 1/32 de redonda
 * (negra = 8, corchea = 4, semicorchea con puntillo = 3).
 *
 * @param duracion    duración total, o null si no se puede saber
 * @param tieneBarras true si contiene al menos una barra de compás
 * @param resto       duración después de la última barra (o total si no hay barras); null si se desconoce
 */
public record InfoMusica(Integer duracion, boolean tieneBarras, Integer resto) {

    public static final InfoMusica DESCONOCIDA = new InfoMusica(null, false, null);
}
