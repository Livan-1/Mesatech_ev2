-- Ejecutar DESDE EC2 A, conectado como admin a rds-catalogo:
--   mysql -h <endpoint-rds-catalogo> -u admin -p < 01_rds_catalogo.sql
-- Cambia la contraseña antes de ejecutar y NO subas la versión con la contraseña real.

CREATE DATABASE IF NOT EXISTS catalogo_db;

CREATE USER IF NOT EXISTS 'app_catalogo'@'%' IDENTIFIED BY 'cambiar_password';
-- Permisos solo sobre su propia base (ms-catalogo crea su tabla con ddl-auto=update)
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON catalogo_db.* TO 'app_catalogo'@'%';
FLUSH PRIVILEGES;

USE catalogo_db;

CREATE TABLE IF NOT EXISTS catalogo (
  id     BIGINT AUTO_INCREMENT PRIMARY KEY,
  nombre VARCHAR(255) NOT NULL,
  tipo   VARCHAR(255) NOT NULL   -- CATEGORIA o PRIORIDAD
);

SHOW GRANTS FOR 'app_catalogo'@'%';
SHOW TABLES;

-- ===== EP3 · Resultado de la regla de renombre de prioridad (consumidor Kafka de ms-catalogo) =====
-- Hibernate tambien la crea con ddl-auto=update; se deja el script para documentar el modelo.
CREATE TABLE IF NOT EXISTS revision_prioridad (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id        VARCHAR(36) NOT NULL,
  prioridad_id    BIGINT      NOT NULL,
  nombre_anterior VARCHAR(50) NOT NULL,
  nombre_nuevo    VARCHAR(50) NOT NULL,
  resultado       VARCHAR(30) NOT NULL,   -- REQUIERE_REVISION | CORRECCION_FORMATO
  ocurrido_en     DATETIME(6) NOT NULL,
  procesado_en    DATETIME(6) NOT NULL,
  particion       INT         NOT NULL,
  offset_kafka    BIGINT      NOT NULL,
  CONSTRAINT uk_revision_prioridad_event UNIQUE (event_id)
);
