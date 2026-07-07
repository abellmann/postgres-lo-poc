CREATE TABLE document (
    id         BIGSERIAL    PRIMARY KEY,
    filename   TEXT         NOT NULL,
    mime_type  TEXT         NOT NULL,
    lo_oid     OID          NOT NULL,
    created_at TIMESTAMPTZ  DEFAULT now()
);
