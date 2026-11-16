-- Comprobante emitido por Nubefact, para que el cliente pueda verlo desde "Mis pedidos".
ALTER TABLE pedido
    ADD COLUMN IF NOT EXISTS comprobante_numero varchar(20),
    ADD COLUMN IF NOT EXISTS comprobante_url varchar(500);
