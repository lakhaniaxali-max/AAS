# 🚀 Accurate Account Services (AAS)

> **Mobile-First Accounting, Client Vault & Task Management System**  
> Built with **Java** & **XML** (Native Android) | **Node.js** & **Express** | **PostgreSQL**

---

## 🏗️ System Architecture

A 3-tier mobile client-server architecture designed for accounting firms, staff, and corporate clients:

- **Frontend (Mobile App):** Native Android built with **Java**, **XML**, **Material Design 3**, **Retrofit 2**, and **Socket.IO Client**.
- **Backend (API & Real-Time):** **Node.js** + **Express.js 4.21** REST APIs and **Socket.IO 4.8.3** WebSocket events.
- **Database:** **PostgreSQL 16+ / Aiven Cloud** with parameterized SQL queries (`pg`) and soft-delete preservation.

---

## ✨ Key Features

### 🔐 Role-Based Access Control (RBAC)
- **Admin Portal:** Executive dashboard, client feedback & guest inquiry popups, announcement broadcasting, task assignment, user directory management (create, edit details, soft-delete), and client financial document management.
- **Staff / Employee Portal:** Assigned task counter with unread new-task badges, live task status updates (`Pending` → `In Progress` → `Completed`), announcements, and client document access.
- **Client Portal:** Corporate overview banner slider, KYC document uploads (PAN & Aadhar images), in-app PDF/image preview & download for Balance Sheets and Profit & Loss statements, and direct feedback submission.

### 📱 Responsive Android UI (Java + XML)
- Adaptive dimensions across compact phones (`<360dp`), standard phones (`sw360dp`), landscape orientation (`land`), foldables, and tablets (`sw600dp`, `sw720dp`).
- Dynamic multi-column `GridLayoutManager` on tablets/landscape and capped-width modal popups & bottom sheets.

### 🛡️ Data Integrity & Soft Deletion
- User and client deletions mark `is_deleted = TRUE` and `deleted_at` across `auth`, `users`, and `clients`, preventing login and hiding deactivated accounts while preserving all historical tasks, documents, chats, and audit records.

---

## 🛠️ Tech Stack

| Layer | Technology | Purpose |
| :--- | :--- | :--- |
| **Mobile Frontend** | **Java** & **XML** | Native Android Activities, Fragments, Adapters & Material 3 Layouts |
| **Mobile Networking** | **Retrofit 2**, **OkHttp**, **Gson**, **Socket.IO** | REST API integration & real-time messaging |
| **Backend Runtime** | **Node.js** & **Express.js** (`v4.21.2`) | REST endpoints, file handling, cache synchronization |
| **Database** | **PostgreSQL** (`pg v8.13.1`) | ACID relational storage on Aiven Cloud / local Postgres |
| **Cloud Hosting** | **Render** (`render.yaml`) | 24/7 cloud backend hosting for mobile data access |

---

## 🚀 Quick Start

### 1. Clone Repository
```bash
git clone https://github.com/lakhaniaxali-max/AAS.git
cd AAS
```

### 2. Configure Backend Environment
Create `Server/.env` (using `Server/.env.example` as template):
```env
PORT=3000
DB_HOST=your_postgres_host
DB_PORT=your_postgres_port
DB_USER=your_postgres_user
DB_PASSWORD=your_postgres_password
DB_NAME=accurate_accounts
DB_SSL=true
```

### 3. Run Backend Server
From the project root directory:
```bash
cd Server && npm install
cd ..
node index.js
```
Or start backend + mobile tunnel together on Windows:
```bat
run_mobile_server.bat
```

### 4. Run Android App
- Open `AndroidApp/` in **Android Studio** and click **Run (▶)**, **or**
- Install the pre-built APK directly from `release/AccurateAccounts.apk`.

---

## ☁️ Deployment (Render)
- Configured via `render.yaml` (`Root Directory: Server`, `Build Command: npm install`, `Start Command: node index.js`, `Health Check: /heartbeat`).
- Add your `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD`, and `DB_NAME` environment variables on [Render](https://render.com) for 24/7 mobile data access.
