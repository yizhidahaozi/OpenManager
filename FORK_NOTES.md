# OpenManager v3.8.42.1: Fork release — self-update switched to this fork + China download accelerators

### 🔄 Self-update source switched to this fork
- Update checks (Releases API with ETag cache → Atom feed → list fallback) and APK downloads now point at **yizhidahaozi/OpenManager** instead of upstream uamo11/OpenManager.

### 🚀 China-friendly download acceleration
- The direct GitHub download is tried first; every retry automatically rotates through accelerators: **ghfast.top → gh-proxy.com → gh.llkk.cc** (URLs passed through the gh-proxy scheme).
- Breakpoint resume and the foreground download service work unchanged across mirrors.

### 🛡️ Fork sync protection
- All fork customization lives in `UpdateSourceConfig.kt` (a file upstream does not have).
- A new guard workflow (`protect-update-source.yml`) fails CI if an upstream sync ever overwrites the update source back to uamo11/OpenManager.

### 📦 Build info
- versionCode 282, versionName 3.8.42.1.
- Based on upstream Release 3.8.42 (83dc39e).
