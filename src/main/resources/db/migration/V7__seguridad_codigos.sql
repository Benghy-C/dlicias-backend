-- Intentos fallidos por código de recuperación: tras 5 errores el código deja de servir.
ALTER TABLE otp_token ADD COLUMN IF NOT EXISTS intentos int NOT NULL DEFAULT 0;
