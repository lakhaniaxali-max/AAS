# 📂 Accurate Account Services - Project Folder Structure & Architecture

A reference map for the **Accurate Account Services (AAS)** codebase.  
The project is built as a **Native Android Mobile App (Java + XML)** powered by a **Node.js / Express Backend API** and **PostgreSQL Database**.

---

## 🏛️ High-Level Directory Overview

```
AccurateAccountServices/
├── 📱 AndroidApp/           # Native Android Mobile App (Java, XML, Material Design 3, Retrofit 2)
├── 🖥️ Server/               # Backend API Server (Node.js, Express, PostgreSQL, Socket.io)
├── 📚 docs/                 # Project documentation, database schema notes, and UI screenshots
├── 📦 release/              # Compiled standalone Android APK (AccurateAccounts.apk)
├── 🛠️ tools/                # Automation verification scripts and emulator driver setup
├── index.js                 # Root entry forwarder (`node index.js` -> `Server/index.js`)
├── render.yaml              # Render cloud deployment blueprint for 24/7 backend hosting
└── run_mobile_server.bat    # Windows dual-launcher for local backend + Cloudflare tunnel
```

---

## 1. 📱 Android Native Mobile App (`AndroidApp/`)
Built using **Java** (application logic & networking) and **XML** (responsive layouts, vector icons, and multi-screen dimensions).

```
AndroidApp/
├── build.gradle                 # Project-level Gradle build script
├── settings.gradle              # Gradle module configuration
├── gradlew / gradlew.bat        # Gradle wrapper binaries
│
└── app/
    ├── build.gradle             # Dependencies (Material 3, Retrofit, OkHttp, Gson, Glide, Socket.IO)
    └── src/main/
        ├── AndroidManifest.xml  # App permissions, activities, and network security config
        │
        ├── ☕ Java Source Code (`java/com/accurateaccounts/app/`)
        │   ├── 📡 api/
        │   │   ├── ApiClient.java          # Retrofit singleton with dynamic server URL support
        │   │   ├── ApiService.java         # REST API endpoint definitions
        │   │   └── SocketManager.java      # Socket.IO real-time connection manager
        │   │
        │   ├── 📦 models/
        │   │   ├── User.java, AuthRequest.java, AuthResponse.java
        │   │   ├── RegisterRequest.java, UpdateUserRequest.java, UpdateClientRequest.java
        │   │   ├── Task.java, CreateTaskRequest.java
        │   │   ├── Announcement.java, CreateAnnouncementRequest.java
        │   │   ├── ClientDocumentData.java, ClientDocumentsResponse.java, DocumentDownloadResponse.java
        │   │   ├── KycUploadRequest.java, SheetUploadRequest.java
        │   │   ├── Feedback.java, FeedbackSubmitRequest.java
        │   │   ├── GuestMessage.java, GuestMessageRequest.java
        │   │   ├── ChatMessage.java, CountResponse.java
        │   │
        │   ├── 📱 ui/
        │   │   ├── landing/                # LandingActivity, HomeLandingFragment, AboutFragment, ContactFragment, FaqFragment
        │   │   ├── auth/                   # LoginActivity (with dynamic Server URL switcher)
        │   │   ├── main/                   # MainActivity (role-based BottomNavigation & task badge counts)
        │   │   ├── admin/                  # AdminDashboardFragment, ManageUsersFragment (Create/Edit/Soft-Delete), AdminDocumentsFragment, UserAdapter, AnnouncementAdapter, ClientDocAdapter
        │   │   ├── employee/               # EmployeeDashboardFragment (Assigned & New Task counters)
        │   │   ├── client/                 # ClientDashboardFragment, ClientDocumentsFragment, ClientBannerAdapter
        │   │   ├── tasks/                  # TasksFragment, TaskAdapter (status bottom sheet & unread badges)
        │   │   ├── chat/                   # ChatActivity, ChatAdapter
        │   │   ├── profile/                # ProfileFragment (account details & logout confirmation sheet)
        │   │   └── common/                 # DocumentViewerHelper (PDF/Image viewer), FeedbackDialogHelper, adapters
        │   │
        │   └── 🛠️ utils/
        │       ├── Constants.java          # Host presets & persisted server base URL
        │       ├── ResponsiveHelper.java   # Adaptive dialogs, bottom sheets, and grid spans
        │       ├── SessionManager.java     # User session storage via SharedPreferences
        │       ├── TaskPreferenceManager.java # Seen/new task ID tracker
        │       └── SmoothScrollView / SmoothNestedScrollView / SmoothRecyclerView
        │
        └── 🎨 XML Resources (`res/`)
            ├── drawable/        # Vector icons (ic_edit, ic_delete, etc.), badges & rounded cards
            ├── layout/          # Screen, item card, bottom sheet, and dialog XML layouts
            ├── menu/            # Role-specific navigation menus
            ├── values/          # colors.xml, strings.xml, themes.xml, dimens.xml
            ├── values-sw360dp/  # Standard phone dimensions
            ├── values-land/     # Landscape dimensions & 2-column grid span
            ├── values-sw600dp/  # 7" tablet & foldable dimensions
            └── values-sw720dp/  # 10" tablet dimensions
```

---

## 2. 🖥️ Backend Server (`Server/`)
RESTful & WebSocket backend built with **Node.js**, **Express**, **Socket.IO**, and **PostgreSQL**.

```
Server/
├── index.js                     # Express + Socket.IO server entry point
├── db.js                        # PostgreSQL connection pool & soft-delete column migration
├── dataCache.js                 # Periodic in-memory cache synchronization
├── schema_postgres.sql          # Full PostgreSQL database schema
├── .env.example                 # Environment variable template
├── package.json                 # Backend dependencies & Node engine config
│
├── authRoutes.js                # POST /auth (excludes soft-deleted users)
├── registerRoutes.js            # POST /register (Admin, Staff, Client onboarding)
├── userRoutes.js                # GET /users, /users/:id, /users/auth/:auth_id
├── clientRoutes.js              # GET /clients, /clients/:id
├── updateRoutes.js              # PUT /update/update-user, /update/update-client
├── deleteUserClientRoute.js     # DELETE /delete/:type/:id (soft delete: is_deleted = TRUE)
├── taskRoutes.js                # Task CRUD & status updates
├── announcements.js             # Administrative announcements API
├── chatRoutes.js                # Group & personal chat endpoints
├── unseenMessagesRoutes.js      # Unseen message counters
├── uploadImportantRoutes.js     # Client sheets, KYC uploads, download & delete APIs
├── uploadOtherRoutes.js         # Additional document endpoints
├── clientDataRoutes.js          # Client document metadata
├── clientRelationRoutes.js      # Client-user favorites/recents
├── folderRoutes.js              # Document folder connections
├── feedbackRoutes.js            # Client feedback endpoints
├── guestMessageRoutes.js        # Public contact form inquiries
└── heartbeatRoutes.js           # GET /heartbeat database health check
```

---

## 3. 📚 Documentation, Tools & Release
* **`docs/`** — Project report DOCX, schema text, and verified UI screenshots.
* **`tools/`** — Emulator hypervisor installer (`tools/emulator/`) and verification scripts (`tools/test_scripts/`).
* **`release/AccurateAccounts.apk`** — Ready-to-install Android APK.
