-- Init script for PostgreSQL
-- Creates schemas for each service and enables extensions

-- Enable pgvector extension
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Create schemas for each service
CREATE SCHEMA IF NOT EXISTS user_service;
CREATE SCHEMA IF NOT EXISTS catalog_service;
CREATE SCHEMA IF NOT EXISTS search_service;
CREATE SCHEMA IF NOT EXISTS order_service;

-- Grant permissions
GRANT ALL ON SCHEMA user_service TO smartcommerce;
GRANT ALL ON SCHEMA catalog_service TO smartcommerce;
GRANT ALL ON SCHEMA search_service TO smartcommerce;
GRANT ALL ON SCHEMA order_service TO smartcommerce;

-- Set default privileges
ALTER DEFAULT PRIVILEGES IN SCHEMA user_service GRANT ALL ON TABLES TO smartcommerce;
ALTER DEFAULT PRIVILEGES IN SCHEMA catalog_service GRANT ALL ON TABLES TO smartcommerce;
ALTER DEFAULT PRIVILEGES IN SCHEMA search_service GRANT ALL ON TABLES TO smartcommerce;
ALTER DEFAULT PRIVILEGES IN SCHEMA order_service GRANT ALL ON TABLES TO smartcommerce;
