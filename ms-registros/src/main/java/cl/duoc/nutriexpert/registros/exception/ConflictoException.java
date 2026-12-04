package cl.duoc.nutriexpert.registros.exception;

// El registro cambio en el servidor despues de la version que conoce el telefono (409).
public class ConflictoException extends RuntimeException {
    public ConflictoException(String mensaje) {
        super(mensaje);
    }
}
