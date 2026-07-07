package de.lbv.poc.pglo;

import lombok.RequiredArgsConstructor;
import org.postgresql.PGConnection;
import org.postgresql.largeobject.LargeObject;
import org.postgresql.largeobject.LargeObjectManager;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PostgresDocumentRepository implements DocumentRepository {

    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public DocumentMetadata store(String filename, String mimeType, InputStream data) {
        long oid = jdbc.execute((ConnectionCallback<Long>) conn -> {
            LargeObjectManager lobj = conn.unwrap(PGConnection.class).getLargeObjectAPI();
            long newOid = lobj.createLO(LargeObjectManager.WRITE);
            try (LargeObject lo = lobj.open(newOid, LargeObjectManager.WRITE)) {
                byte[] buf = new byte[8192];
                int read;
                while ((read = data.read(buf)) != -1) {
                    lo.write(buf, 0, read);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return newOid;
        });

        Long id = jdbc.queryForObject(
            "INSERT INTO document (filename, mime_type, lo_oid) VALUES (?,?,?) RETURNING id",
            Long.class, filename, mimeType, oid
        );
        return new DocumentMetadata(id, filename, mimeType);
    }

    @Override
    @Transactional
    public void load(long id, OutputStream target) {
        List<Long> oids = jdbc.query(
            "SELECT lo_oid FROM document WHERE id = ?", (rs, i) -> rs.getLong(1), id);
        if (oids.isEmpty()) throw new DocumentNotFoundException(id);

        jdbc.execute((ConnectionCallback<Void>) conn -> {
            LargeObjectManager lobj = conn.unwrap(PGConnection.class).getLargeObjectAPI();
            try (LargeObject lo = lobj.open(oids.get(0), LargeObjectManager.READ)) {
                byte[] chunk;
                while ((chunk = lo.read(8192)).length > 0) {
                    target.write(chunk);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return null;
        });
    }

    @Override
    @Transactional
    public Optional<DocumentMetadata> findById(long id) {
        return jdbc.query(
            "SELECT id, filename, mime_type FROM document WHERE id = ?",
            (rs, i) -> new DocumentMetadata(
                rs.getLong("id"), rs.getString("filename"), rs.getString("mime_type")),
            id
        ).stream().findFirst();
    }

    @Override
    @Transactional
    public void delete(long id) {
        List<Long> oids = jdbc.query(
            "SELECT lo_oid FROM document WHERE id = ?", (rs, i) -> rs.getLong(1), id);
        if (oids.isEmpty()) return;

        jdbc.execute((ConnectionCallback<Void>) conn -> {
            conn.unwrap(PGConnection.class).getLargeObjectAPI().unlink(oids.get(0));
            return null;
        });
        jdbc.update("DELETE FROM document WHERE id = ?", id);
    }
}
