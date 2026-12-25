const express = require("express");
const dataCache = require("./dataCache");
const router = express.Router();

module.exports = (db, io) => {
  const ensureReady = async () => {
    if (typeof db.ensureSoftDeleteColumns === "function") {
      await db.ensureSoftDeleteColumns();
    }
  };

  const resetSeen = async (source, docId) => {
    await db.query("DELETE FROM document_seen WHERE source = $1 AND doc_id = $2", [source, docId]);
  };

  const emitDocUpdate = (payload) => {
    if (io) {
      io.emit("documents_updated", payload);
    }
  };

  // Legacy route kept for compatibility
  router.post("/uploadimportant", async (req, res) => {
    const { doc_id, fileUrl, uploaded_by_role, uploaded_by_auth_id } = req.body;

    if (!doc_id || !fileUrl) {
      return res.status(400).json({ success: false, message: "Missing required fields" });
    }

    try {
      await ensureReady();
      const { rows } = await db.query("SELECT * FROM important_documents WHERE doc_id = $1", [doc_id]);
      if (rows.length === 0) {
        return res.status(404).json({ success: false, message: "Document not found" });
      }

      const roleVal = uploaded_by_role || "employee";
      await db.query(
        "UPDATE important_documents SET doc_data = $1, uploaded_by_role = $2, uploaded_by_auth_id = $3, created_at = CURRENT_TIMESTAMP WHERE doc_id = $4",
        [fileUrl, roleVal, uploaded_by_auth_id || null, doc_id]
      );
      await resetSeen("important", doc_id);
      emitDocUpdate({ client_id: rows[0].client_id, doc_id, source: "important", uploaded_by_role: roleVal });
      dataCache.refresh().catch(() => {});
      res.json({ success: true, message: "Updated successfully" });
    } catch (err) {
      console.error("Database error:", err);
      res.status(500).json({ success: false, message: "Database error" });
    }
  });

  // Unseen uploaded documents summary for bottom nav, client directory badges & client portal
  router.get("/documents/unseen-summary", async (req, res) => {
    const authId = parseInt(req.query.auth_id, 10) || 0;
    const role = (req.query.role || "").toLowerCase().trim();
    const clientId = parseInt(req.query.client_id, 10) || 0;

    if (!authId || !role) {
      return res.status(200).json({ total_unseen: 0, clients: [], important_doc_ids: [], other_doc_ids: [] });
    }

    try {
      await ensureReady();

      if (role === "client") {
        if (!clientId) {
          return res.status(200).json({ total_unseen: 0, clients: [], important_doc_ids: [], other_doc_ids: [] });
        }

        const impRes = await db.query(
          `SELECT doc_id FROM important_documents d
           WHERE d.client_id = $1
             AND d.uploaded_by_role IN ('admin', 'employee')
             AND d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0
             AND NOT EXISTS (
               SELECT 1 FROM document_seen ds
               WHERE ds.auth_id = $2 AND ds.source = 'important' AND ds.doc_id = d.doc_id
             )`,
          [clientId, authId]
        );

        const otherRes = await db.query(
          `SELECT doc_id FROM other_documents d
           WHERE d.client_id = $1
             AND d.uploaded_by_role IN ('admin', 'employee')
             AND d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0
             AND NOT EXISTS (
               SELECT 1 FROM document_seen ds
               WHERE ds.auth_id = $2 AND ds.source = 'other' AND ds.doc_id = d.doc_id
             )`,
          [clientId, authId]
        );

        const impIds = impRes.rows.map((r) => r.doc_id);
        const otherIds = otherRes.rows.map((r) => r.doc_id);
        const total = impIds.length + otherIds.length;

        return res.status(200).json({
          total_unseen: total,
          clients: total > 0 ? [{ client_id: clientId, unseen_count: total, important_doc_ids: impIds, other_doc_ids: otherIds }] : [],
          important_doc_ids: impIds,
          other_doc_ids: otherIds
        });
      }

      if (role === "admin" || role === "employee") {
        const impRes = await db.query(
          `SELECT d.doc_id, d.client_id
           FROM important_documents d
           JOIN clients c ON c.client_id = d.client_id
           WHERE COALESCE(c.is_deleted, FALSE) = FALSE
             AND d.uploaded_by_role = 'client'
             AND d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0
             AND NOT EXISTS (
               SELECT 1 FROM document_seen ds
               WHERE ds.auth_id = $1 AND ds.source = 'important' AND ds.doc_id = d.doc_id
             )`,
          [authId]
        );

        const otherRes = await db.query(
          `SELECT d.doc_id, d.client_id
           FROM other_documents d
           JOIN clients c ON c.client_id = d.client_id
           WHERE COALESCE(c.is_deleted, FALSE) = FALSE
             AND d.uploaded_by_role = 'client'
             AND d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0
             AND NOT EXISTS (
               SELECT 1 FROM document_seen ds
               WHERE ds.auth_id = $1 AND ds.source = 'other' AND ds.doc_id = d.doc_id
             )`,
          [authId]
        );

        const clientMap = new Map();
        const impIds = [];
        const otherIds = [];

        const getEntry = (cid) => {
          if (!clientMap.has(cid)) {
            clientMap.set(cid, { client_id: cid, unseen_count: 0, important_doc_ids: [], other_doc_ids: [] });
          }
          return clientMap.get(cid);
        };

        for (const r of impRes.rows) {
          impIds.push(r.doc_id);
          const entry = getEntry(r.client_id);
          entry.important_doc_ids.push(r.doc_id);
          entry.unseen_count++;
        }

        for (const r of otherRes.rows) {
          otherIds.push(r.doc_id);
          const entry = getEntry(r.client_id);
          entry.other_doc_ids.push(r.doc_id);
          entry.unseen_count++;
        }

        return res.status(200).json({
          total_unseen: impIds.length + otherIds.length,
          clients: Array.from(clientMap.values()),
          important_doc_ids: impIds,
          other_doc_ids: otherIds
        });
      }

      return res.status(200).json({ total_unseen: 0, clients: [], important_doc_ids: [], other_doc_ids: [] });
    } catch (err) {
      console.error("Error fetching unseen document summary:", err);
      res.status(500).json({ error: "Failed to fetch unseen documents summary" });
    }
  });

  // Mark one or more documents as seen for the current user (auth_id)
  router.post("/documents/mark-seen", async (req, res) => {
    const authId = parseInt(req.body.auth_id, 10) || 0;
    const documents = Array.isArray(req.body.documents) ? req.body.documents : [];

    if (!authId || documents.length === 0) {
      return res.status(200).json({ success: true, marked: 0 });
    }

    try {
      await ensureReady();
      let marked = 0;
      for (const item of documents) {
        const source = item && item.source === "other" ? "other" : "important";
        const docId = parseInt(item && item.doc_id, 10);
        if (!docId) continue;
        await db.query(
          `INSERT INTO document_seen (auth_id, source, doc_id, seen_at)
           VALUES ($1, $2, $3, CURRENT_TIMESTAMP)
           ON CONFLICT (auth_id, source, doc_id)
           DO UPDATE SET seen_at = CURRENT_TIMESTAMP`,
          [authId, source, docId]
        );
        marked++;
      }
      res.status(200).json({ success: true, marked });
    } catch (err) {
      console.error("Error marking documents seen:", err);
      res.status(500).json({ success: false, message: "Failed to mark documents seen" });
    }
  });

  // Live GET all documents for a specific client (Financial Sheets + KYC Docs)
  router.get("/documents/client/:clientId", async (req, res) => {
    const clientId = parseInt(req.params.clientId, 10);
    const authId = parseInt(req.query.auth_id, 10) || 0;
    const role = (req.query.role || "").toLowerCase().trim();

    if (!clientId) {
      return res.status(400).json({ error: "Invalid client ID" });
    }

    try {
      await ensureReady();
      const targetRoles = role === "client" ? ["admin", "employee"] : ["client"];

      const impRes = await db.query(
        `SELECT d.doc_id, d.doc_type, d.client_id, d.folder_id, d.created_at, d.uploaded_by_role,
                (d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0) AS has_file,
                CASE
                  WHEN $2 > 0
                   AND d.uploaded_by_role = ANY($3::text[])
                   AND d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0
                   AND NOT EXISTS (
                     SELECT 1 FROM document_seen ds
                     WHERE ds.auth_id = $2 AND ds.source = 'important' AND ds.doc_id = d.doc_id
                   )
                  THEN TRUE ELSE FALSE
                END AS is_unseen,
                CASE
                  WHEN d.doc_data LIKE 'data:image/png%' THEN 'image/png'
                  WHEN d.doc_data LIKE 'data:image/jpeg%' OR d.doc_data LIKE 'data:image/jpg%' THEN 'image/jpeg'
                  WHEN d.doc_data LIKE 'data:application/pdf%' THEN 'application/pdf'
                  ELSE 'text/plain'
                END AS mime_type
         FROM important_documents d
         WHERE d.client_id = $1
         ORDER BY d.created_at DESC`,
        [clientId, authId, targetRoles]
      );

      const otherRes = await db.query(
        `SELECT d.doc_id, d.doc_name, d.client_id, d.folder_id, d.created_at, d.uploaded_by_role,
                (d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0) AS has_file,
                CASE
                  WHEN $2 > 0
                   AND d.uploaded_by_role = ANY($3::text[])
                   AND d.doc_data IS NOT NULL AND LENGTH(TRIM(d.doc_data)) > 0
                   AND NOT EXISTS (
                     SELECT 1 FROM document_seen ds
                     WHERE ds.auth_id = $2 AND ds.source = 'other' AND ds.doc_id = d.doc_id
                   )
                  THEN TRUE ELSE FALSE
                END AS is_unseen,
                CASE
                  WHEN d.doc_data LIKE 'data:image/png%' THEN 'image/png'
                  WHEN d.doc_data LIKE 'data:image/jpeg%' OR d.doc_data LIKE 'data:image/jpg%' THEN 'image/jpeg'
                  WHEN d.doc_data LIKE 'data:application/pdf%' THEN 'application/pdf'
                  ELSE 'text/plain'
                END AS mime_type
         FROM other_documents d
         WHERE d.client_id = $1
         ORDER BY d.created_at DESC`,
        [clientId, authId, targetRoles]
      );

      res.status(200).json({
        client_id: clientId,
        important_documents: impRes.rows,
        other_documents: otherRes.rows
      });
    } catch (err) {
      console.error("Error fetching client documents:", err);
      res.status(500).json({ error: "Failed to fetch client documents" });
    }
  });

  // Client KYC Upload (Strictly PAN Card & Aadhar Card in PNG or JPEG format)
  router.post("/documents/kyc/upload", async (req, res) => {
    const { client_id, doc_type, file_data, mime_type, uploaded_by_auth_id } = req.body;

    if (!client_id || !doc_type || !file_data) {
      return res.status(400).json({ success: false, message: "client_id, doc_type, and file_data are required" });
    }

    // Only PAN Card and Aadhar Card allowed for client upload
    const allowedTypes = ["PAN Card", "Aadhar Card"];
    if (!allowedTypes.includes(doc_type)) {
      return res.status(403).json({ success: false, message: "Clients can only upload PAN Card or Aadhar Card" });
    }

    // Only PNG or JPEG allowed
    const allowedMimes = ["image/png", "image/jpeg", "image/jpg"];
    const normalizedMime = (mime_type || "").toLowerCase();
    if (!allowedMimes.includes(normalizedMime) && !file_data.startsWith("data:image/png") && !file_data.startsWith("data:image/jpeg") && !file_data.startsWith("data:image/jpg")) {
      return res.status(400).json({ success: false, message: "Only PNG or JPEG images are allowed" });
    }

    const storedData = file_data.startsWith("data:")
      ? file_data
      : `data:${normalizedMime || "image/jpeg"};base64,${file_data}`;

    try {
      await ensureReady();
      const existing = await db.query(
        "SELECT doc_id FROM important_documents WHERE client_id = $1 AND doc_type = $2",
        [client_id, doc_type]
      );

      let docId;
      if (existing.rows.length > 0) {
        docId = existing.rows[0].doc_id;
        await db.query(
          "UPDATE important_documents SET doc_data = $1, uploaded_by_role = 'client', uploaded_by_auth_id = $2, created_at = CURRENT_TIMESTAMP WHERE doc_id = $3",
          [storedData, uploaded_by_auth_id || null, docId]
        );
      } else {
        const inserted = await db.query(
          "INSERT INTO important_documents (doc_type, client_id, doc_data, uploaded_by_role, uploaded_by_auth_id) VALUES ($1, $2, $3, 'client', $4) RETURNING doc_id",
          [doc_type, client_id, storedData, uploaded_by_auth_id || null]
        );
        docId = inserted.rows[0].doc_id;
      }

      await resetSeen("important", docId);
      emitDocUpdate({ client_id, doc_id: docId, source: "important", uploaded_by_role: "client" });
      dataCache.refresh().catch(() => {});
      res.status(200).json({
        success: true,
        message: `${doc_type} uploaded successfully`,
        doc_id: docId,
        doc_type
      });
    } catch (err) {
      console.error("Error uploading KYC document:", err);
      res.status(500).json({ success: false, message: "Failed to upload document" });
    }
  });

  // Admin / Employee Upload Financial Sheet or Other Document (PDF / Images)
  router.post("/documents/sheet/upload", async (req, res) => {
    const { client_id, doc_type, doc_name, file_data, mime_type, uploaded_by_role, uploaded_by_auth_id } = req.body;

    if (!client_id || !file_data || (!doc_type && !doc_name)) {
      return res.status(400).json({ success: false, message: "client_id, sheet type/name, and file_data are required" });
    }

    const normalizedMime = (mime_type || "").toLowerCase();
    const importantSheetTypes = ["Balance Sheet", "Profit and Loss", "Capital Account"];
    const isImportant = doc_type && importantSheetTypes.includes(doc_type);

    if (isImportant) {
      if (normalizedMime !== "application/pdf" && !file_data.startsWith("data:application/pdf")) {
        return res.status(400).json({ success: false, message: "Only PDF files are allowed for financial sheets" });
      }
    } else {
      const allowed = ["application/pdf", "image/png", "image/jpeg", "image/jpg"];
      const isAllowed = allowed.includes(normalizedMime) || file_data.startsWith("data:application/pdf") || file_data.startsWith("data:image/");
      if (!isAllowed) {
        return res.status(400).json({ success: false, message: "Only PDF or image files (PNG/JPEG) are allowed" });
      }
    }

    let storedData = file_data;
    if (!file_data.startsWith("data:")) {
      const defaultMime = normalizedMime || "application/pdf";
      storedData = `data:${defaultMime};base64,${file_data}`;
    }

    try {
      await ensureReady();
      const uploaderRole = (uploaded_by_role || "employee").toLowerCase().trim() === "admin" ? "admin" : "employee";

      if (doc_type && importantSheetTypes.includes(doc_type)) {
        const existing = await db.query(
          "SELECT doc_id FROM important_documents WHERE client_id = $1 AND doc_type = $2",
          [client_id, doc_type]
        );
        let docId;
        if (existing.rows.length > 0) {
          docId = existing.rows[0].doc_id;
          await db.query(
            "UPDATE important_documents SET doc_data = $1, uploaded_by_role = $2, uploaded_by_auth_id = $3, created_at = CURRENT_TIMESTAMP WHERE doc_id = $4",
            [storedData, uploaderRole, uploaded_by_auth_id || null, docId]
          );
        } else {
          const inserted = await db.query(
            "INSERT INTO important_documents (doc_type, client_id, doc_data, uploaded_by_role, uploaded_by_auth_id) VALUES ($1, $2, $3, $4, $5) RETURNING doc_id",
            [doc_type, client_id, storedData, uploaderRole, uploaded_by_auth_id || null]
          );
          docId = inserted.rows[0].doc_id;
        }
        await resetSeen("important", docId);
        emitDocUpdate({ client_id, doc_id: docId, source: "important", uploaded_by_role: uploaderRole });
        dataCache.refresh().catch(() => {});
        return res.status(200).json({
          success: true,
          message: `${doc_type} PDF uploaded successfully`,
          doc_id: docId
        });
      } else {
        const name = (doc_name || doc_type || "Financial Sheet").trim();
        const inserted = await db.query(
          "INSERT INTO other_documents (doc_name, client_id, doc_data, uploaded_by_role, uploaded_by_auth_id) VALUES ($1, $2, $3, $4, $5) RETURNING doc_id",
          [name, client_id, storedData, uploaderRole, uploaded_by_auth_id || null]
        );
        const docId = inserted.rows[0].doc_id;
        await resetSeen("other", docId);
        emitDocUpdate({ client_id, doc_id: docId, source: "other", uploaded_by_role: uploaderRole });
        dataCache.refresh().catch(() => {});
        return res.status(201).json({
          success: true,
          message: `${name} PDF uploaded successfully`,
          doc_id: docId
        });
      }
    } catch (err) {
      console.error("Error uploading PDF sheet:", err);
      res.status(500).json({ success: false, message: "Failed to upload PDF sheet" });
    }
  });

  // View / Download a document directly from PostgreSQL
  router.get("/documents/download/:source/:docId", async (req, res) => {
    const { source, docId } = req.params;
    const id = parseInt(docId, 10);
    if (!id) {
      return res.status(400).json({ error: "Invalid document ID" });
    }

    try {
      let row = null;
      let title = "document";

      if (source === "important") {
        const { rows } = await db.query(
          "SELECT doc_id, doc_type, doc_data, created_at FROM important_documents WHERE doc_id = $1",
          [id]
        );
        if (rows.length > 0) {
          row = rows[0];
          title = row.doc_type;
        }
      } else {
        const { rows } = await db.query(
          "SELECT doc_id, doc_name, doc_data, created_at FROM other_documents WHERE doc_id = $1",
          [id]
        );
        if (rows.length > 0) {
          row = rows[0];
          title = row.doc_name;
        }
      }

      if (!row || !row.doc_data) {
        return res.status(404).json({ error: "Document not found" });
      }

      // Return JSON payload with title, mime_type, and data so Android can both View and Download cleanly
      let mimeType = "text/plain";
      let isBase64 = false;
      let content = row.doc_data;

      const dataUriMatch = row.doc_data.match(/^data:([^;]+);base64,(.+)$/s);
      if (dataUriMatch) {
        mimeType = dataUriMatch[1];
        content = dataUriMatch[2];
        isBase64 = true;
      }

      res.status(200).json({
        doc_id: row.doc_id,
        title,
        mime_type: mimeType,
        is_base64: isBase64,
        content,
        created_at: row.created_at
      });
    } catch (err) {
      console.error("Error downloading document:", err);
      res.status(500).json({ error: "Failed to fetch document content" });
    }
  });

  // Delete an important document (removes record so it returns to not uploaded)
  router.delete("/documents/important/:docId", async (req, res) => {
    const id = parseInt(req.params.docId, 10);
    if (!id) return res.status(400).json({ error: "Invalid doc ID" });
    try {
      await db.query("DELETE FROM important_documents WHERE doc_id = $1", [id]);
      dataCache.refresh().catch(() => {});
      res.json({ success: true, message: "Important document deleted successfully" });
    } catch (err) {
      console.error("Error deleting important document:", err);
      res.status(500).json({ error: "Failed to delete important document" });
    }
  });

  // Delete an other document
  router.delete("/documents/other/:docId", async (req, res) => {
    const id = parseInt(req.params.docId, 10);
    if (!id) return res.status(400).json({ error: "Invalid doc ID" });
    try {
      await db.query("DELETE FROM other_documents WHERE doc_id = $1", [id]);
      dataCache.refresh().catch(() => {});
      res.json({ success: true, message: "Document deleted successfully" });
    } catch (err) {
      console.error("Error deleting document:", err);
      res.status(500).json({ error: "Failed to delete document" });
    }
  });

  // Unified delete endpoint (source = 'important' or 'other')
  router.delete("/documents/:source/:docId", async (req, res) => {
    const { source, docId } = req.params;
    const id = parseInt(docId, 10);
    if (!id) return res.status(400).json({ error: "Invalid doc ID" });

    try {
      if (source === "important") {
        await db.query("DELETE FROM important_documents WHERE doc_id = $1", [id]);
      } else {
        await db.query("DELETE FROM other_documents WHERE doc_id = $1", [id]);
      }
      dataCache.refresh().catch(() => {});
      res.json({ success: true, message: "Document deleted successfully" });
    } catch (err) {
      console.error("Error deleting document:", err);
      res.status(500).json({ error: "Failed to delete document" });
    }
  });

  return router;
};
