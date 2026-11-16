-- Número de pedido del día: el mismo para el cliente y el personal (#001, #002…), se reinicia cada jornada.
-- La jornada va de 6:00 a. m. a 5:59 a. m. del día siguiente, así un pedido de las 12:30 a. m. cuenta en la noche anterior.
ALTER TABLE pedido
    ADD COLUMN IF NOT EXISTS fecha_operacion date,
    ADD COLUMN IF NOT EXISTS numero_dia int;

CREATE TABLE IF NOT EXISTS contador_diario (
    fecha date PRIMARY KEY,
    ultimo int NOT NULL
);

-- Numera los pedidos que ya existían, en orden de llegada dentro de su jornada.
UPDATE pedido p
SET fecha_operacion = t.fecha, numero_dia = t.numero
FROM (
    SELECT id_pedido,
           (fecha_pedido - interval '6 hours')::date AS fecha,
           row_number() OVER (PARTITION BY (fecha_pedido - interval '6 hours')::date ORDER BY fecha_pedido, id_pedido) AS numero
    FROM pedido
    WHERE numero_dia IS NULL
) t
WHERE p.id_pedido = t.id_pedido;

INSERT INTO contador_diario (fecha, ultimo)
SELECT fecha_operacion, max(numero_dia) FROM pedido WHERE fecha_operacion IS NOT NULL GROUP BY fecha_operacion
ON CONFLICT (fecha) DO UPDATE SET ultimo = GREATEST(contador_diario.ultimo, EXCLUDED.ultimo);

CREATE INDEX IF NOT EXISTS ix_pedido_fecha_numero_dia ON pedido (fecha_operacion, numero_dia);
