ALTER TABLE route
    ADD COLUMN published   BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN title       TEXT    NOT NULL DEFAULT '',
    ADD COLUMN description TEXT    NOT NULL DEFAULT '';

-- The public page. There is exactly one.
CREATE TABLE site (
    only_row         BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (only_row),
    title            TEXT  NOT NULL DEFAULT '',
    tagline          TEXT  NOT NULL DEFAULT '',
    about            TEXT  NOT NULL DEFAULT '',
    links            JSONB NOT NULL DEFAULT '[]',
    image            BYTEA,
    image_updated_at TIMESTAMPTZ
);

INSERT INTO site DEFAULT VALUES;
