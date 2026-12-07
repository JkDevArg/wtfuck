-- ============================================================
--  V62: opiniones (buzon de sugerencias de la app)
-- ============================================================
--
-- Tercera excepcion DECLARADA al buzon tonto, despues de los canales publicos
-- (V10) y la evidencia de una denuncia (V12): el texto de una opinion se guarda
-- en claro porque su destinatario es el equipo, que la lee en la consola. La
-- app y la web lo dicen arriba del formulario, antes de enviar.
--
-- Va atada a la persona (para contestarle y para el cupo diario) y se borra con
-- su cuenta: ON DELETE CASCADE, igual que las denuncias que hizo.

CREATE TABLE opinion (
    id              uuid PRIMARY KEY DEFAULT uuidv7(),
    usuario_id      uuid NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    tipo            text NOT NULL CHECK (tipo IN ('sugerencia', 'error', 'otro')),
    texto           text NOT NULL CHECK (char_length(texto) BETWEEN 1 AND 2000),
    plataforma      text NOT NULL DEFAULT '',
    version         text NOT NULL DEFAULT '',
    estado          text NOT NULL DEFAULT 'nueva'
                    CHECK (estado IN ('nueva', 'leida', 'planificada', 'hecha', 'descartada')),
    respuesta       text CHECK (respuesta IS NULL OR char_length(respuesta) <= 1000),
    revisor_id      uuid REFERENCES usuario(id) ON DELETE SET NULL,
    creado_en       timestamptz NOT NULL DEFAULT now(),
    actualizado_en  timestamptz
);

-- La consola lista por estado, de la mas nueva a la mas vieja.
CREATE INDEX opinion_por_estado ON opinion (estado, creado_en DESC);
-- "Mis opiniones".
CREATE INDEX opinion_por_usuario ON opinion (usuario_id, creado_en DESC);
