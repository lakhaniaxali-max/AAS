const { Pool } = require("pg");
const fs = require("fs");
const path = require("path");
require("dotenv").config({ path: path.join(__dirname, ".env") });
require("dotenv").config(); // fallback

// SSL Configuration for Aiven / Neon / Supabase / Production
const caPath = "/etc/secrets/ca.pem";
let sslConfig = false;

if (process.env.DB_SSL === "true" || process.env.DB_SSL === true) {
    sslConfig = {
        rejectUnauthorized: false
    };

    try {
        if (fs.existsSync(caPath)) {
            sslConfig.ca = fs.readFileSync(caPath);
            sslConfig.rejectUnauthorized = true;
            console.log("✅ PostgreSQL CA certificate loaded successfully.");
        }
    } catch (error) {
        console.error("❌ Error reading CA certificate:", error);
    }
}

const pool = new Pool({
    host: process.env.DB_HOST || "localhost",
    port: parseInt(process.env.DB_PORT || "5432", 10),
    user: process.env.DB_USER || "postgres",
    password: process.env.DB_PASSWORD || "",
    database: process.env.DB_NAME || "accurate_accounts",
    ssl: sslConfig,
    max: 15,
    idleTimeoutMillis: 30000,
    connectionTimeoutMillis: 5000
});

// Cached one-time soft-delete schema migration so queries never race with startup
let schemaReadyPromise = null;

function ensureSoftDeleteColumns() {
    if (!schemaReadyPromise) {
        schemaReadyPromise = (async () => {
            const client = await pool.connect();
            try {
                const { rows } = await client.query(`
                    SELECT table_name, column_name
                    FROM information_schema.columns
                    WHERE table_schema = 'public'
                      AND table_name IN ('auth', 'users', 'clients')
                      AND column_name = 'is_deleted'
                `);
                if (rows.length < 3) {
                    await client.query(`
                        ALTER TABLE auth ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
                        ALTER TABLE auth ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
                        ALTER TABLE users ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
                        ALTER TABLE users ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
                        ALTER TABLE clients ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
                        ALTER TABLE clients ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
                    `);
                }
                await client.query(`
                    ALTER TABLE important_documents ADD COLUMN IF NOT EXISTS uploaded_by_role VARCHAR(20);
                    ALTER TABLE important_documents ADD COLUMN IF NOT EXISTS uploaded_by_auth_id INT;
                    ALTER TABLE other_documents ADD COLUMN IF NOT EXISTS uploaded_by_role VARCHAR(20);
                    ALTER TABLE other_documents ADD COLUMN IF NOT EXISTS uploaded_by_auth_id INT;
                    CREATE TABLE IF NOT EXISTS document_seen (
                        seen_id SERIAL PRIMARY KEY,
                        auth_id INT NOT NULL,
                        source VARCHAR(20) NOT NULL,
                        doc_id INT NOT NULL,
                        seen_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
                        UNIQUE (auth_id, source, doc_id)
                    );
                `);
                console.log("✅ PostgreSQL pool initialized and connection verified.");
            } finally {
                client.release();
            }
        })().catch((err) => {
            console.error("❌ PostgreSQL connection failed during pool initialization:", err.message);
            schemaReadyPromise = null;
        });
    }
    return schemaReadyPromise;
}

ensureSoftDeleteColumns();

pool.ensureSoftDeleteColumns = ensureSoftDeleteColumns;
module.exports = pool;
