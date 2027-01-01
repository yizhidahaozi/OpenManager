# OpenManager v3.8.44.3: Fork release — fork branding, channel labels & upstream 3.8.44 features

### 🔄 Self-update source switched to this fork
- Update checks (Releases API with ETag cache → Atom feed → list fallback) and APK downloads now point at **yizhidahaozi/OpenManager** instead of upstream uamo11/OpenManager.

### 🚀 China-friendly download acceleration
- The direct GitHub download is tried first; every retry automatically rotates through accelerators: **ghfast.top → gh-proxy.com → gh.llkk.cc** (URLs passed through the gh-proxy scheme).
- Breakpoint resume and the foreground download service work unchanged across mirrors.

### 🛡️ Fork sync protection
- All fork customization lives in `UpdateSourceConfig.kt` (a file upstream does not have).
- A guard workflow (`protect-update-source.yml`) fails CI if an upstream sync ever overwrites the update source back to uamo11/OpenManager.

### 📦 Build info
- versionCode 286, versionName 3.8.44.3 (upstream Release 3.8.44 = code 283; fork stays above it so self-update always sees fork releases as newer).
- New in .2: About page project/privacy links now point at this fork (author attribution kept); release page gains a clear release-vs-debug download guide.
- Includes everything from upstream 3.8.43 and 3.8.44 (LocalSend plugin, copy progress per file, 7z and clone fixes, etc.).

### 📥 正式版 vs 调试版 / Release vs Debug
| 文件 | 渠道 | 适合谁 |
|---|---|---|
| `OpenManager-v*-release.apk` | **正式版（推荐）** | 日常使用：稳定、经过优化、体积更小 |
| `OpenManager-v*-debug.apk` | 调试版 | 开发者/测试：未优化、体积更大、包含调试功能 |

- App 内「检查更新」会自动匹配渠道：正式渠道 App 下载正式版，调试渠道 App 下载调试版，不需要手动挑。
- 两个版本签名相同，可互相覆盖安装；SHA-256 见下方校验文件。
