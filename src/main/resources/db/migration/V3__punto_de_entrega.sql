ALTER TABLE pedido
    ADD COLUMN IF NOT EXISTS latitud_entrega double precision,
    ADD COLUMN IF NOT EXISTS longitud_entrega double precision;
