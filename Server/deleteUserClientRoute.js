const express = require("express");
const dataCache = require("./dataCache");

module.exports = (db, io) => {
    const router = express.Router();

    // Soft-delete route: deactivates user or client while preserving all database records
    router.delete("/:type/:id", async (req, res) => {
        const { type, id } = req.params;

        if (!["user", "client"].includes(type)) {
            return res.status(400).json({ message: "Invalid type." });
        }

        const client = await db.connect();
        try {
            await client.query("BEGIN");

            if (type === "user") {
                const userRes = await client.query(
                    `SELECT auth_id FROM users WHERE user_id = $1 AND COALESCE(is_deleted, FALSE) = FALSE`,
                    [id]
                );
                if (userRes.rows.length === 0) {
                    await client.query("ROLLBACK");
                    return res.status(404).json({ message: "User not found" });
                }

                const authId = userRes.rows[0].auth_id;

                await client.query(
                    `UPDATE users SET is_deleted = TRUE, deleted_at = NOW(), updated_at = NOW() WHERE user_id = $1`,
                    [id]
                );
                await client.query(
                    `UPDATE auth SET is_deleted = TRUE, deleted_at = NOW(), updated_at = NOW() WHERE auth_id = $1`,
                    [authId]
                );
            } else {
                const clientRes = await client.query(
                    `SELECT auth_id FROM clients WHERE client_id = $1 AND COALESCE(is_deleted, FALSE) = FALSE`,
                    [id]
                );
                if (clientRes.rows.length === 0) {
                    await client.query("ROLLBACK");
                    return res.status(404).json({ message: "Client not found" });
                }

                const authId = clientRes.rows[0].auth_id;

                await client.query(
                    `UPDATE clients SET is_deleted = TRUE, deleted_at = NOW(), updated_at = NOW() WHERE client_id = $1`,
                    [id]
                );
                await client.query(
                    `UPDATE auth SET is_deleted = TRUE, deleted_at = NOW(), updated_at = NOW() WHERE auth_id = $1`,
                    [authId]
                );
            }

            await client.query("COMMIT");
            if (dataCache && typeof dataCache.refresh === "function") {
                await dataCache.refresh();
            }
            if (io) {
                io.emit("user_deleted", { id, type, soft_deleted: true });
            }
            res.status(200).json({
                status: "success",
                soft_deleted: true,
                message: `${type} deactivated successfully (soft deleted).`
            });
        } catch (err) {
            await client.query("ROLLBACK");
            console.error(`Soft-deletion error for ${type}:`, err.message);
            res.status(500).json({ status: "error", message: "Soft deletion failed.", details: err.message });
        } finally {
            client.release();
        }
    });

    return router;
};
