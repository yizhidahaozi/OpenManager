# OpenManager v3.8.44.1: Fork release — upstream 3.8.44 + self-update to this fork + China download accelerators

### 🔄 Self-update source switched to this fork
- Update checks (Releases API with ETag cache → Atom feed → list fallback) and APK downloads now point at **yizhidahaozi/OpenManager** instead of upstream uamo11/OpenManager.

### 🚀 China-friendly download acceleration
- The direct GitHub download is tried first; every retry automatically rotates through accelerators: **ghfast.top → gh-proxy.com → gh.llkk.cc** (URLs passed through the gh-proxy scheme).
- Breakpoint resume and the foreground download service work unchanged across mirrors.

### 🛡️ Fork sync protection
- All fork customization lives in `UpdateSourceConfig.kt` (a file upstream does not have).
- A guard workflow (`protect-update-source.yml`) fails CI if an upstream sync ever overwrites the update source back to uamo11/OpenManager.

### 📦 Build info
- versionCode 284, versionName 3.8.44.1 (upstream Release 3.8.44 = code 283; fork stays above it so self-update always sees fork releases as newer).
- Includes everything from upstream 3.8.43 and 3.8.44 (LocalSend plugin, copy progress per file, 7z and clone fixes, etc.).
