package com.nexbytes.wpfacturaciondemo.util;

/**
 * Por qué falló una lectura, para mostrar un mensaje que diga qué hacer. Puro: recibe el nombre del
 * código de Firestore (FirebaseFirestoreException.Code.name()) y no carga clases de Android ni de
 * Firestore, así se prueba en la JVM. {@link TextoFallo} saca el código de la excepción.
 */
public enum CausaFallo {
    /** Sin internet o el servidor no respondió a tiempo. */
    SIN_CONEXION,
    /** Firestore todavía está creando el índice de la consulta (pasa tras desplegar índices). */
    INDICE_CONSTRUYENDO,
    /** Las reglas no dejan leer: usuario sin el rol o reglas sin publicar. */
    SIN_PERMISO,
    /** Cualquier otra cosa: el mensaje genérico de la pantalla. */
    OTRA;

    /**
     * @param codigo  nombre del código de Firestore, o null si la excepción no es de Firestore
     * @param mensaje mensaje de la excepción; puede ser null
     * @param red     la excepción (o una de sus causas) es un error de red de Java (UnknownHost, timeout…)
     */
    public static CausaFallo de(String codigo, String mensaje, boolean red) {
        if (codigo == null) return red ? SIN_CONEXION : OTRA;
        switch (codigo) {
            case "UNAVAILABLE":
            case "DEADLINE_EXCEEDED":
                return SIN_CONEXION;
            case "PERMISSION_DENIED":
            case "UNAUTHENTICATED":
                return SIN_PERMISO;
            case "FAILED_PRECONDITION":
                // Un índice que falta del todo también es FAILED_PRECONDITION, pero no se arregla esperando
                return mensaje != null && mensaje.contains("currently building") ? INDICE_CONSTRUYENDO : OTRA;
            default:
                return OTRA;
        }
    }
}
