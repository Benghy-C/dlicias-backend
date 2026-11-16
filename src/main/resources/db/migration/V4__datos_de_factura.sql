-- Datos del adquirente para emitir facturas con el RUC real del cliente.
ALTER TABLE pedido
    ADD COLUMN IF NOT EXISTS ruc_factura varchar(11),
    ADD COLUMN IF NOT EXISTS razon_social_factura varchar(200),
    ADD COLUMN IF NOT EXISTS direccion_factura varchar(300);
