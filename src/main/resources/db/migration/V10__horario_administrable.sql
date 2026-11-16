-- Horario de atención que el administrador maneja desde el panel.

-- Horario de cada día de la semana (1 = lunes … 7 = domingo, como ISO-8601).
-- Si el cierre es igual o anterior a la apertura, el horario termina al día siguiente (ej. 18:00 a 02:00).
CREATE TABLE IF NOT EXISTS horario_semana (
    dia      smallint PRIMARY KEY CHECK (dia BETWEEN 1 AND 7),
    abierto  boolean  NOT NULL DEFAULT true,
    apertura time     NOT NULL DEFAULT '18:00',
    cierre   time     NOT NULL DEFAULT '00:00'
);

INSERT INTO horario_semana (dia, abierto, apertura, cierre)
SELECT d, true, '18:00', '00:00' FROM generate_series(1, 7) AS d
ON CONFLICT (dia) DO NOTHING;

-- Fechas puntuales (feriados, eventos): cerrado todo el día o con otro horario.
CREATE TABLE IF NOT EXISTS horario_especial (
    fecha    date PRIMARY KEY,
    cerrado  boolean NOT NULL,
    apertura time,
    cierre   time,
    motivo   varchar(120),
    CHECK (cerrado OR (apertura IS NOT NULL AND cierre IS NOT NULL))
);

-- Pausa de los pedidos web (una sola fila). activa sin "hasta" = pausa hasta reanudar a mano.
CREATE TABLE IF NOT EXISTS horario_pausa (
    id          smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    activa      boolean NOT NULL DEFAULT false,
    hasta       timestamptz,
    motivo      varchar(140),
    usuario     varchar(60),
    actualizado timestamptz NOT NULL DEFAULT now()
);

INSERT INTO horario_pausa (id) VALUES (1) ON CONFLICT (id) DO NOTHING;
