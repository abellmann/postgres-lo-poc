package de.lbv.poc.pglo;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.Optional;

public interface DocumentRepository {

    DocumentMetadata store(String filename, String mimeType, InputStream data);

    Optional<DocumentMetadata> findById(long id);

    void load(long id, OutputStream target);

    void delete(long id);
}
