-- Productos propuestos para el entorno local. Precios en soles y stock de muestra.
INSERT INTO producto (nombre, precio, stock, id_categoriaproducto)
SELECT nuevo.nombre, nuevo.precio, nuevo.stock, nuevo.categoria
FROM (VALUES
    ('Combo Broaster', 18.00, 30, 1),
    ('Hamburguesa Broaster', 12.00, 30, 2),
    ('Salchipapa Especial', 10.00, 30, 4),
    ('Limonada Clásica', 5.00, 30, 5)
) AS nuevo(nombre, precio, stock, categoria)
WHERE NOT EXISTS (
    SELECT 1 FROM producto actual
    WHERE lower(trim(actual.nombre)) = lower(nuevo.nombre)
      AND actual.id_categoriaproducto = nuevo.categoria
);
