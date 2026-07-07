package de.lbv.poc.pglo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Random;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Testcontainers
class PostgresDocumentRepositoryIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres =
        new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    PostgresDocumentRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    // --- store ---

    @Test
    void store_gibtMetadataMitGenerierterIdZurueck() {
        var meta = repository.store("bericht.pdf", "application/pdf", streamOf("inhalt"));

        assertThat(meta.id()).isPositive();
        assertThat(meta.filename()).isEqualTo("bericht.pdf");
        assertThat(meta.mimeType()).isEqualTo("application/pdf");
    }

    @Test
    void store_legtLargeObjectInDatenbankAn() {
        var meta = repository.store("datei.txt", "text/plain", streamOf("x"));
        long oid = ladeOid(meta.id());

        int anzahl = jdbc.queryForObject(
            "SELECT COUNT(*) FROM pg_largeobject_metadata WHERE oid = ?",
            Integer.class, oid);

        assertThat(anzahl).isOne();
    }

    // --- load ---

    @Test
    void load_liefertOriginalinhaltZurueck() throws Exception {
        byte[] original = "Hallo Large Object".getBytes(UTF_8);
        var meta = repository.store("text.txt", "text/plain",
            new ByteArrayInputStream(original));

        var out = new ByteArrayOutputStream();
        repository.load(meta.id(), out);

        assertThat(out.toByteArray()).isEqualTo(original);
    }

    @Test
    void load_funktioniert_bei_grosser_Datei() {
        byte[] gross = new byte[5 * 1024 * 1024];
        new Random().nextBytes(gross);
        var meta = repository.store("gross.bin", "application/octet-stream",
            new ByteArrayInputStream(gross));

        var out = new ByteArrayOutputStream();
        repository.load(meta.id(), out);

        assertThat(out.toByteArray()).isEqualTo(gross);
    }

    @Test
    void load_wirftExceptionFuerUnbekannteId() {
        assertThatThrownBy(() -> repository.load(999L, new ByteArrayOutputStream()))
            .isInstanceOf(DocumentNotFoundException.class);
    }

    // --- findById ---

    @Test
    void findById_liefertMetadaten() {
        var meta = repository.store("doc.txt", "text/plain", streamOf("x"));

        assertThat(repository.findById(meta.id()))
            .isPresent()
            .hasValueSatisfying(m -> assertThat(m.filename()).isEqualTo("doc.txt"));
    }

    @Test
    void findById_liefertEmptyFuerUnbekannteId() {
        assertThat(repository.findById(999L)).isEmpty();
    }

    // --- delete ---

    @Test
    void delete_entferntDokumentzeile() {
        var meta = repository.store("weg.txt", "text/plain", streamOf("x"));

        repository.delete(meta.id());

        assertThat(repository.findById(meta.id())).isEmpty();
    }

    @Test
    void delete_entferntLargeObjectAusPgLargeobjectMetadata() {
        var meta = repository.store("weg.txt", "text/plain", streamOf("x"));
        long oid = ladeOid(meta.id());

        repository.delete(meta.id());

        int anzahl = jdbc.queryForObject(
            "SELECT COUNT(*) FROM pg_largeobject_metadata WHERE oid = ?",
            Integer.class, oid);
        assertThat(anzahl).isZero();
    }

    @Test
    void delete_istIdempotentFuerUnbekannteId() {
        assertThatNoException().isThrownBy(() -> repository.delete(999L));
    }

    // --- Hilfsmethoden ---

    private long ladeOid(long documentId) {
        return jdbc.queryForObject(
            "SELECT lo_oid FROM document WHERE id = ?", Long.class, documentId);
    }

    private static InputStream streamOf(String content) {
        return new ByteArrayInputStream(content.getBytes(UTF_8));
    }
}
