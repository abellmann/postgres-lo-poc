package de.lbv.poc.pglo;

public class DocumentNotFoundException extends RuntimeException {

    public DocumentNotFoundException(long id) {
        super("Dokument nicht gefunden: " + id);
    }
}
