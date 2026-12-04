# Plume 🪶

Plume is a modern, lightweight, privacy-first offline-first Android notes application built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. It supports both simple text notes (`.txt`) and Markdown notes (`.md`), with robust multi-provider synchronization and a secure AES-256-GCM encrypted Private Vault.

---

## ✨ Key Features

- **Dual Format Notes**: Create fast plain text notes or rich Markdown documents.
- **MarkText & Local Workspace Integration**: Link any local folder (`Documents/MarkText`, etc.) to list, open, and edit `.md` and `.txt` files directly in place.
- **Multi-Provider Sync**: Synchronize seamlessly with Infomaniak kDrive (WebDAV), DAVx5 / Local Storage (SAF), CalDAV (`VJOURNAL`), or Google Drive.
- **Encrypted Private Vault**: Hide sensitive notes behind AES-256-GCM encryption with biometric authentication (Fingerprint / Face unlock) and customizable secret triggers (e.g. `/pv` or secret PIN in search).
- **Smart Paste & Auto-Coloring**: Automatically clean and convert HTML/rich clipboard content into clean Markdown or formatted spans, with smart note color suggestions.
- **Interactive Home Screen Widgets**: Full-screen note widgets and colorful sticky note (Post-it) widgets configured to display any note or external file directly on your home screen.
- **Version History & Trash**: Built-in revision history, soft delete, and trash recovery.

---

## 🚀 Building & CI/CD

Plume is fully configured with automated GitHub Actions workflows (`.github/workflows/build-apk.yml`) supporting custom offline signing keys (`OFFLINE_KEYSTORE_BASE64`, `OFFLINE_KEYSTORE_PASSWORD`, `OFFLINE_KEY_ALIAS`, `OFFLINE_KEY_PASSWORD`).

---

## 📄 License

Open-source and designed for personal productivity and data sovereignty.
